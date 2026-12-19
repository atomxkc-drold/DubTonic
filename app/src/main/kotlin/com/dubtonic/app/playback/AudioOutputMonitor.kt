package com.dubtonic.app.playback

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothCodecStatus
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.dubtonic.app.playback.audio.AudioDiagnostics
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** The output the phone is currently routed to, as far as the audio stack reports it. */
data class AudioOutputDevice(
    val name: String,
    val kind: OutputKind,
    val brand: DeviceBrand?,
    val isBluetooth: Boolean,
    val key: String,
    val alias: String? = null,
    val imagePath: String? = null,
    val batteryPercent: Int? = null,
    /** The OS-reported charge, kept separate so the sheet can explain a manual override. */
    val batteryAuto: Int? = null,
    val batteryStyle: BatteryStyle = BatteryStyle.BADGE,
) {
    /** Friendly name: the user's alias when set, otherwise what the device advertises. */
    val displayName: String get() = alias ?: name

    /** Short label for the sheet: the brand when known, otherwise the device kind. */
    val displayLabel: String get() = brand?.label ?: kind.label

    /** A USB DAC or USB headset: Android sends it PCM over USB Audio Class. */
    val isUsb: Boolean get() = kind == OutputKind.USB

    /**
     * Bluetooth or USB, the two links whose format is worth a pill on Home. The phone's own
     * speaker and a plain 3.5 mm cable have nothing to report.
     */
    val isExternal: Boolean get() = isBluetooth || isUsb
}

/** The codec stream feeding the output, as far as Android will tell us. */
data class AudioLinkFormat(
    val codec: String?,
    val sampleRateHz: Int?,
    val bitsPerSample: Int?,
    /** Nominal/estimated codec bitrate; Android does not expose a per-packet counter. */
    val bitrateKbps: Int? = null,
    val channelMode: String? = null,
    /** True when the bitrate is the codec's nominal rate, not a measured value. */
    val estimated: Boolean = false,
    /** True when read from the Bluetooth codec status, false when it is the source stream. */
    val fromBluetooth: Boolean,
    /** True when read from the USB DAC that is currently routed. */
    val fromUsb: Boolean = false,
    /**
     * True when the numbers are what the device supports rather than what is flowing right
     * now. A USB DAC advertises several rates and bit depths; Android negotiates one.
     */
    val capability: Boolean = false,
    /**
     * USB only: the source track's own format. Android's mixer resamples it to whatever it
     * negotiates with the DAC, and it does not publish that result, so the source is the one
     * real number the UI can show next to the DAC's ceiling.
     */
    val sourceCodec: String? = null,
    val sourceSampleRateHz: Int? = null,
    val sourceBitsPerSample: Int? = null,
    /**
     * USB only: the sample rates Android offers as *preferred mixer attributes* for this DAC
     * (AudioManager.getSupportedMixerAttributes). Asking for one makes the framework run the
     * dynamic USB port at that rate instead of its 48 kHz default.
     */
    val mixerRatesHz: List<Int> = emptyList(),
    /** USB only: the vendor shipped the AUDIO_OUTPUT_FLAG_BIT_PERFECT dynamic port. */
    val bitPerfect: Boolean = false,
)

/**
 * Tracks the active audio output (Bluetooth earbuds/headphones/speaker/car, USB or the
 * built-in speaker) through [AudioManager], so Now Playing can show what the user is
 * actually listening on instead of a static icon.
 *
 * Device names come from [AudioDeviceInfo.productName], which needs no Bluetooth
 * permission; battery and codec status are best-effort and may be unavailable on some
 * device/OS combinations.
 */
@Singleton
class AudioOutputMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: OutputDeviceStore,
) {

    private val audioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    /** Saved profiles (favourites first), for the device list and the Settings entry. */
    val profiles: StateFlow<List<OutputDeviceProfile>> = store.profiles

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val linkGate = Mutex()
    private var a2dp: BluetoothA2dp? = null

    private data class BatteryReading(val percent: Int, val atMs: Long)

    private val batteryCache = mutableMapOf<String, BatteryReading>()
    private val batteryMissUntil = mutableMapOf<String, Long>()
    private val batteryInFlight = mutableSetOf<String>()

    private val _device = MutableStateFlow(readDevice())
    val device: StateFlow<AudioOutputDevice> = _device.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    init {
        runCatching {
            audioManager?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }
        store.rememberDevice(_device.value)
    }

    fun refresh() {
        _device.value = readDevice()
        store.rememberDevice(_device.value)
    }

    /**
     * Re-reads the active device without waiting for a route change. Used by the output sheet
     * so a battery result from the device's GATT service lands in the UI.
     */
    fun refreshBattery() {
        val current = _device.value
        if (!current.isBluetooth) return
        val reading = batteryCache[current.key]
        val fresh = reading != null &&
            System.currentTimeMillis() - reading.atMs < BATTERY_FRESH_MS
        if (!fresh) _device.value = readDevice()
    }

    private fun readDevice(): AudioOutputDevice {
        val outputs = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull().orEmpty()

        val device = outputs
            .asSequence()
            .filter { it.isSink }
            .maxByOrNull { priority(it.type) }

        if (device == null) {
            return describe("This phone", OutputKind.PHONE, address = "", bluetooth = false)
        }

        val name = device.productName?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: fallbackName(device.type)
        val kind = classify(device.type, name)
        val address = runCatching { device.address }.getOrNull().orEmpty()

        return describe(
            name = name,
            kind = kind,
            address = address,
            bluetooth = device.type in BLUETOOTH_TYPES,
        )
    }

    /** Merges the detected device with the user's name/photo/battery choices. */
    private fun describe(
        name: String,
        kind: OutputKind,
        address: String,
        bluetooth: Boolean,
    ): AudioOutputDevice {
        val key = address.ifBlank { "name:${name.lowercase()}" }
        val manual = store.manualBattery(key)
        val auto = if (bluetooth) batteryLevel(address, name) else null
        return AudioOutputDevice(
            name = name,
            kind = kind,
            brand = DeviceBrands.detect(name),
            isBluetooth = bluetooth,
            key = key,
            alias = store.alias(key),
            imagePath = store.imagePath(key),
            batteryPercent = manual ?: auto,
            batteryAuto = auto,
            batteryStyle = store.batteryStyle(key),
        )
    }

    fun setAlias(alias: String?) = renameDevice(_device.value.key, alias)

    fun setImage(uri: Uri?) = setDeviceImage(_device.value.key, uri)

    fun setBatteryStyle(style: BatteryStyle) = setDeviceBatteryStyle(_device.value.key, style)

    fun setManualBattery(percent: Int?) = setDeviceBattery(_device.value.key, percent)

    /** Key-based variants used by the saved-profile editor. */
    fun renameDevice(key: String, alias: String?) {
        store.setAlias(key, alias)
        if (key == _device.value.key) _device.value = readDevice()
    }

    fun setDeviceImage(key: String, uri: Uri?) {
        store.setImage(key, uri)
        if (key == _device.value.key) _device.value = readDevice()
    }

    fun setDeviceBatteryStyle(key: String, style: BatteryStyle) {
        store.setBatteryStyle(key, style)
        if (key == _device.value.key) _device.value = readDevice()
    }

    fun setDeviceBattery(key: String, percent: Int?) {
        store.setManualBattery(key, percent)
        if (key == _device.value.key) _device.value = readDevice()
    }

    fun setDeviceFavorite(key: String, favorite: Boolean) = store.setFavorite(key, favorite)

    /**
     * Drops the saved profile. If it is the connected device, the live device stays in place
     * and simply loses its customisations.
     */
    fun deleteDevice(key: String) {
        store.forget(key)
        if (key == _device.value.key) _device.value = readDevice()
    }

    private fun hasBluetoothConnect(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED

    private fun findRemoteDevice(
        adapter: android.bluetooth.BluetoothAdapter,
        address: String,
        name: String,
    ): BluetoothDevice? {
        if (!hasBluetoothConnect()) return null
        return runCatching {
            if (address.isNotBlank()) {
                adapter.getRemoteDevice(address)
            } else {
                adapter.bondedDevices?.firstOrNull { candidate ->
                    runCatching { candidate.name }.getOrNull() == name
                }
            }
        }.getOrNull()
    }

    /**
     * Charge level, best-effort. The hidden `getBatteryLevel` call works on many builds; when
     * it is blocked or returns nothing, a short GATT read of the standard Battery Service
     * (0x180F / 0x2A19) supplies the same number. Results are cached so a failed read cannot
     * turn into a reconnect loop.
     */
    private fun batteryLevel(address: String, name: String): Int? {
        val key = address.ifBlank { "name:${name.lowercase()}" }
        val now = System.currentTimeMillis()
        batteryCache[key]?.let { reading ->
            if (now - reading.atMs < BATTERY_FRESH_MS) return reading.percent
        }
        if (now < (batteryMissUntil[key] ?: 0L)) return null
        if (!hasBluetoothConnect()) return null

        hiddenBatteryLevel(address, name)?.let { level ->
            batteryCache[key] = BatteryReading(level, now)
            return level
        }
        requestGattBattery(address, name, key)
        return null
    }

    private fun hiddenBatteryLevel(address: String, name: String): Int? {
        if (!hasBluetoothConnect()) return null
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return null
        val target = findRemoteDevice(adapter, address, name) ?: return null
        val level = runCatching {
            target.javaClass.getMethod("getBatteryLevel").invoke(target) as? Int
        }.getOrNull() ?: return null
        return level.takeIf { it in 0..100 }
    }

    private fun requestGattBattery(address: String, name: String, key: String) {
        synchronized(batteryInFlight) {
            if (!batteryInFlight.add(key)) return
        }
        ioScope.launch {
            val level = runCatching { readGattBattery(address, name) }.getOrNull()
            synchronized(batteryInFlight) { batteryInFlight.remove(key) }
            if (level != null) {
                batteryCache[key] = BatteryReading(level, System.currentTimeMillis())
                withContext(Dispatchers.Main) { _device.value = readDevice() }
            } else {
                batteryMissUntil[key] = System.currentTimeMillis() + BATTERY_MISS_MS
            }
        }
    }

    private suspend fun readGattBattery(address: String, name: String): Int? {
        if (!hasBluetoothConnect()) return null
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return null
        val target = findRemoteDevice(adapter, address, name) ?: return null
        return withTimeoutOrNull(GATT_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                var gatt: BluetoothGatt? = null
                var finished = false

                fun finish(result: Int?) {
                    if (finished) return
                    finished = true
                    runCatching { gatt?.disconnect() }
                    runCatching { gatt?.close() }
                    if (continuation.isActive) continuation.resume(result)
                }

                val callback = object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(
                        gatt: BluetoothGatt,
                        status: Int,
                        newState: Int,
                    ) {
                        if (newState == BluetoothProfile.STATE_CONNECTED) {
                            runCatching { gatt.discoverServices() }
                                .onFailure { finish(null) }
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                            finish(null)
                        }
                    }

                    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                        val characteristic = runCatching {
                            gatt.getService(BATTERY_SERVICE_UUID)
                                ?.getCharacteristic(BATTERY_LEVEL_UUID)
                        }.getOrNull()
                        val reading = characteristic != null &&
                            runCatching { gatt.readCharacteristic(characteristic) }
                                .getOrDefault(false)
                        if (!reading) finish(null)
                    }

                    override fun onCharacteristicRead(
                        gatt: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic,
                        value: ByteArray,
                        status: Int,
                    ) {
                        finish(parseBattery(status, value))
                    }

                    @Deprecated("Deprecated in API 33; the byte[] overload is used there.")
                    override fun onCharacteristicRead(
                        gatt: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic,
                        status: Int,
                    ) {
                        finish(parseBattery(status, characteristic.value))
                    }

                    private fun parseBattery(status: Int, value: ByteArray?): Int? {
                        if (status != BluetoothGatt.GATT_SUCCESS) return null
                        val byte = value?.firstOrNull()?.toInt()?.and(0xFF) ?: return null
                        return byte.takeIf { it in 0..100 }
                    }
                }

                gatt = runCatching {
                    target.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                }.getOrNull()
                if (gatt == null) finish(null)
                continuation.invokeOnCancellation {
                    runCatching { gatt?.close() }
                }
            }
        }
    }

    private data class CodecSnapshot(
        val codecType: Int,
        val extendedName: String?,
        val sampleRateMask: Int,
        val bitDepthMask: Int,
        val channelMask: Int,
        val specific1: Long,
    )

    /**
     * Reads the live A2DP codec. API 30+ uses the public codec-status call; older releases
     * fall back to reflection. The A2DP proxy is cached for the process so a live sheet can
     * poll without reconnecting a Bluetooth profile every few seconds.
     */
    suspend fun readBluetoothLink(): AudioLinkFormat? = withContext(Dispatchers.IO) {
        linkGate.withLock {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter ?: return@withLock null
            val proxy = a2dp
                ?: withTimeoutOrNull(1_200) { a2dpProxy(adapter) }
                ?: return@withLock null
            // Pick the device the phone is actually routed to, not whatever the profile lists
            // first: with an old headset still cached, the first entry can carry a stale codec.
            val targetKey = _device.value.key
            val connected = runCatching { proxy.connectedDevices }.getOrNull().orEmpty()
            val device = connected.firstOrNull { it.address.equals(targetKey, ignoreCase = true) }
                ?: connected.firstOrNull { it.name == _device.value.name }
                ?: connected.firstOrNull()
                ?: return@withLock null
            val snapshot = reflectionSnapshot(proxy, device) ?: return@withLock null

            val rate = sampleRate(snapshot.sampleRateMask)
            val bits = bitDepth(snapshot.bitDepthMask)
            val name = codecName(snapshot.codecType, snapshot.extendedName)
            val (bitrate, estimated) = estimateBitrate(
                codecType = snapshot.codecType,
                name = name,
                sampleRate = rate,
                bits = bits,
                specific1 = snapshot.specific1,
            )
            AudioLinkFormat(
                codec = name,
                sampleRateHz = rate,
                bitsPerSample = bits,
                bitrateKbps = bitrate,
                channelMode = channelMode(snapshot.channelMask),
                estimated = estimated,
                fromBluetooth = true,
            )
        }
    }

    /**
     * Reads the USB DAC the phone is routed to. USB Audio Class is plain PCM, so the useful
     * numbers are the DAC's own capabilities: the highest sample rate, bit depth and channel
     * count it accepts, and the uncompressed bitrate those add up to. Android resamples the
     * source to whatever it negotiates with the DAC, which it does not publish, so the result
     * is labelled as a capability rather than a live stream reading.
     */
    suspend fun readUsbLink(): AudioLinkFormat? = withContext(Dispatchers.Default) {
        val outputs = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull().orEmpty()
        val dac = outputs
            .asSequence()
            .filter { it.isSink && it.type in USB_TYPES }
            .maxByOrNull { priority(it.type) }
            ?: return@withContext null
        val rate = dac.sampleRates.filter { it > 0 }.maxOrNull()
        val bits = dac.encodings.toList().mapNotNull(::bitsForEncoding).maxOrNull()
        val channels = dac.channelCounts.filter { it > 0 }.maxOrNull()
        val bitrate = if (rate != null && bits != null && channels != null) {
            (rate.toLong() * bits.toLong() * channels.toLong() / 1_000L).toInt()
        } else {
            null
        }
        val mixer = usbMixerAttributes(dac)
        AudioLinkFormat(
            codec = "PCM",
            sampleRateHz = rate,
            bitsPerSample = bits,
            bitrateKbps = bitrate,
            channelMode = channels?.let(::channelCountLabel),
            estimated = false,
            fromBluetooth = false,
            fromUsb = true,
            capability = true,
            mixerRatesHz = mixer.first,
            bitPerfect = mixer.second,
        )
    }

    /**
     * What the framework will accept as a preferred mixer rate for [dac], and whether the
     * vendor enabled the bit-perfect dynamic port. Both are Android 14+ APIs; older releases
     * report nothing rather than guessing.
     */
    @Suppress("InlinedApi")
    private fun usbMixerAttributes(dac: AudioDeviceInfo): Pair<List<Int>, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return emptyList<Int>() to false
        }
        val manager = audioManager ?: return emptyList<Int>() to false
        val attributes = runCatching { manager.getSupportedMixerAttributes(dac) }
            .getOrNull()
            .orEmpty()
        if (attributes.isEmpty()) return emptyList<Int>() to false
        val rates = attributes
            .mapNotNull { runCatching { it.format.sampleRate }.getOrNull() }
            .filter { it > 0 }
            .distinct()
            .sorted()
        val bitPerfect = attributes.any {
            runCatching { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
                .getOrDefault(false)
        }
        AudioDiagnostics.record(
            "usb mixer: rates=${rates.joinToString(",")} bitPerfect=$bitPerfect " +
                "raw=" + attributes.joinToString(";") { it.toString() },
        )
        return rates to bitPerfect
    }

    @Suppress("DEPRECATION")
    private fun reflectionSnapshot(
        proxy: BluetoothA2dp,
        device: BluetoothDevice,
    ): CodecSnapshot? {
        val status = runCatching {
            BluetoothA2dp::class.java
                .getMethod("getCodecStatus", BluetoothDevice::class.java)
                .invoke(proxy, device)
        }.getOrNull() as? BluetoothCodecStatus ?: return null
        val config: BluetoothCodecConfig = status.codecConfig ?: return null
        val extended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { config.extendedCodecType?.codecName }.getOrNull()
        } else {
            null
        }
        return CodecSnapshot(
            codecType = config.codecType,
            extendedName = extended,
            sampleRateMask = config.sampleRate,
            bitDepthMask = config.bitsPerSample,
            channelMask = config.channelMode,
            specific1 = config.codecSpecific1,
        )
    }

    private suspend fun a2dpProxy(
        adapter: android.bluetooth.BluetoothAdapter,
    ): BluetoothA2dp? = suspendCancellableCoroutine { continuation ->
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val a2dpProxy = proxy as? BluetoothA2dp
                if (continuation.isActive) {
                    a2dp = a2dpProxy
                    continuation.resume(a2dpProxy)
                } else {
                    runCatching { adapter.closeProfileProxy(profile, proxy) }
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                a2dp = null
            }
        }
        val started = runCatching {
            adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP)
        }.getOrDefault(false)
        if (!started && continuation.isActive) continuation.resume(null)
    }

    private fun codecName(type: Int, extended: String?): String? =
        extended?.takeIf { it.isNotBlank() } ?: when (type) {
            0 -> "SBC"
            1 -> "AAC"
            2 -> "aptX"
            3 -> "aptX HD"
            4 -> "LDAC"
            5 -> "LC3"
            6 -> "Opus"
            7 -> "aptX Adaptive"
            else -> null
        }

    private fun estimateBitrate(
        codecType: Int,
        name: String?,
        sampleRate: Int?,
        bits: Int?,
        specific1: Long,
    ): Pair<Int?, Boolean> {
        val label = name?.lowercase().orEmpty()
        return when {
            label.contains("ldac") || codecType == 4 ->
                ldacBitrate(sampleRate, specific1) to false
            label.contains("aptx adaptive") ->
                420 to true
            label.contains("aptx hd") || codecType == 3 ->
                aptxBitrate(sampleRate, bits ?: 24) to false
            label.contains("aptx") || codecType == 2 ->
                aptxBitrate(sampleRate, bits ?: 16) to false
            label.contains("sbc") || codecType == 0 -> 328 to true
            label.contains("aac") || codecType == 1 -> 320 to true
            label.contains("lc3") || codecType == 5 -> 160 to true
            label.contains("opus") || codecType == 6 -> 160 to true
            else -> null to false
        }
    }

    /** aptX and aptX HD both pack 2 channels at bits/4 compression. */
    private fun aptxBitrate(sampleRate: Int?, bits: Int): Int? =
        sampleRate?.let { (it * bits * 2 / 4) / 1_000 }

    /** LDAC quality modes are exposed in codecSpecific1; 44.1/88.2 families run ~8% lower. */
    private fun ldacBitrate(sampleRate: Int?, specific1: Long): Int? {
        val lowFamily = sampleRate == 44_100 || sampleRate == 88_200
        return when ((specific1 % 10).toInt()) {
            0 -> if (lowFamily) 909 else 990
            1 -> if (lowFamily) 606 else 660
            2 -> if (lowFamily) 303 else 330
            else -> if (lowFamily) 909 else 990
        }
    }

    private fun channelMode(mask: Int): String? = when {
        mask and 2 != 0 -> "Stereo"
        mask and 1 != 0 -> "Mono"
        else -> null
    }

    private fun sampleRate(mask: Int): Int? = when {
        mask and 32 != 0 -> 192_000
        mask and 16 != 0 -> 176_400
        mask and 8 != 0 -> 96_000
        mask and 4 != 0 -> 88_200
        mask and 2 != 0 -> 48_000
        mask and 1 != 0 -> 44_100
        else -> null
    }

    private fun bitDepth(mask: Int): Int? = when {
        mask and 4 != 0 -> 32
        mask and 2 != 0 -> 24
        mask and 1 != 0 -> 16
        else -> null
    }

    /** Higher wins when several sinks are present; Bluetooth beats USB beats wired. */
    private fun priority(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_BLE_HEADSET -> 100
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 95
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 90
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> 85
        AudioDeviceInfo.TYPE_USB_HEADSET -> 80
        AudioDeviceInfo.TYPE_USB_DEVICE -> 78
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> 76
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> 70
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 68
        AudioDeviceInfo.TYPE_HEARING_AID -> 60
        AudioDeviceInfo.TYPE_HDMI -> 50
        AudioDeviceInfo.TYPE_HDMI_ARC -> 49
        AudioDeviceInfo.TYPE_LINE_ANALOG -> 45
        AudioDeviceInfo.TYPE_DOCK -> 40
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 20
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> 10
        else -> 5
    }

    private fun classify(type: Int, name: String): OutputKind {
        val lower = name.lowercase()
        return when (type) {
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            -> when {
                looksLikeCar(lower) -> OutputKind.CAR
                looksLikeEarbuds(lower) -> OutputKind.EARBUDS
                looksLikeSpeaker(lower) -> OutputKind.SPEAKER
                else -> OutputKind.HEADPHONES
            }

            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_DOCK,
            -> OutputKind.SPEAKER

            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            -> OutputKind.USB

            AudioDeviceInfo.TYPE_HEARING_AID -> OutputKind.EARBUDS
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            -> OutputKind.WIRED

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            -> OutputKind.PHONE

            else -> OutputKind.OTHER
        }
    }

    private fun looksLikeEarbuds(name: String): Boolean =
        EARBUD_TOKENS.any(name::contains)

    private fun looksLikeSpeaker(name: String): Boolean =
        SPEAKER_TOKENS.any(name::contains) && !name.contains("head")

    private fun looksLikeCar(name: String): Boolean =
        CAR_WORDS.any { word -> hasWord(name, word) } || CAR_PREFIXES.any(name::contains)

    /** Whole-word match so "kia" cannot fire inside "nokia", nor "audi" inside "audio". */
    private fun hasWord(haystack: String, word: String): Boolean {
        if (word.isBlank()) return false
        var index = haystack.indexOf(word)
        while (index >= 0) {
            val before = haystack.getOrNull(index - 1)
            val after = haystack.getOrNull(index + word.length)
            if ((before == null || !before.isLetterOrDigit()) &&
                (after == null || !after.isLetterOrDigit())
            ) {
                return true
            }
            index = haystack.indexOf(word, index + 1)
        }
        return false
    }

    private fun fallbackName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        -> "Bluetooth audio"

        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth speaker"
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> "USB audio"

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        -> "Wired headphones"

        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "This phone"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Phone earpiece"
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI audio"
        AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing aid"
        else -> "Audio device"
    }

    private companion object {
        val BATTERY_SERVICE_UUID: UUID =
            UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_UUID: UUID =
            UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

        const val BATTERY_FRESH_MS = 5 * 60_000L
        const val BATTERY_MISS_MS = 10 * 60_000L
        const val GATT_TIMEOUT_MS = 4_000L

        val BLUETOOTH_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )

        val USB_TYPES = setOf(
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
        )

        /** Bits per sample for a PCM encoding, or null for compressed ones a DAC never gets. */
        @Suppress("InlinedApi")
        fun bitsForEncoding(encoding: Int): Int? = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 8
            AudioFormat.ENCODING_PCM_16BIT -> 16
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
            AudioFormat.ENCODING_PCM_32BIT -> 32
            AudioFormat.ENCODING_PCM_FLOAT -> 32
            else -> null
        }

        fun channelCountLabel(count: Int): String = when (count) {
            1 -> "Mono"
            2 -> "Stereo"
            else -> "$count channels"
        }

        val EARBUD_TOKENS = listOf(
            "buds", "earbud", "airpod", "tws", "wf-", "freebuds", "liberty",
            "life dot", "life p", "go air", "go pop", "jbuddies", "enco", "bds",
            "buds air", "ear (", "nothing ear", "soundpeats", "qcy", "tozo",
            "earfun", "moondrop", "airdopes", "rockerz",
            "pixel buds", "oneplus buds", "redmi buds", "galaxy buds", "fit pro",
        )

        val SPEAKER_TOKENS = listOf(
            "speaker", "flip", "charge", "boom", "partybox", "xtreme", "soundlink",
            "homepod", "sonos", "emberton", "stanmore", "kilburn", "woburn",
            "megaboom", "ue boom", "stormbox", "roam", "era 1", "era 3", "move 2",
            "echo", "motion", "rave", "bar ", "soundbar", "stage", "go 3", "go 4",
        )

        val CAR_WORDS = listOf(
            "car", "uconnect", "mylink", "bmw", "mercedes", "benz", "audi", "toyota",
            "honda", "hyundai", "kia", "tesla", "ford", "chevrolet", "mazda", "nissan",
            "subaru", "volvo", "porsche", "lexus", "jeep", "dodge", "volkswagen", "vw",
            "sync",
        )

        val CAR_PREFIXES = listOf(
            "head unit", "android auto", "carplay", "deh-", "dmh-", "ddx-", "dmx-",
            "ilx-", "ine-", "xav-",
        )
    }
}
