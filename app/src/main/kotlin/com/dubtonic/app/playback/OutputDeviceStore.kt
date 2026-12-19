package com.dubtonic.app.playback

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A saved output-device profile: the advertised identity plus the user's customisation. */
data class OutputDeviceProfile(
    val key: String,
    val name: String,
    val kind: OutputKind,
    val isBluetooth: Boolean,
    val lastSeenMs: Long,
    val favorite: Boolean,
    val alias: String?,
    val imagePath: String?,
    val batteryStyle: BatteryStyle,
    val manualBattery: Int?,
) {
    val displayName: String get() = alias ?: name
    val brand: DeviceBrand? get() = DeviceBrands.detect(name)
    val displayLabel: String get() = brand?.label ?: kind.label

    /** Same shape the Now Playing chip and the sheet already understand. */
    fun toDevice(batteryAuto: Int? = null): AudioOutputDevice = AudioOutputDevice(
        name = name,
        kind = kind,
        brand = brand,
        isBluetooth = isBluetooth,
        key = key,
        alias = alias,
        imagePath = imagePath,
        batteryPercent = manualBattery ?: batteryAuto,
        batteryAuto = batteryAuto,
        batteryStyle = batteryStyle,
    )
}

/** How the battery charge is drawn on the output chip. */
enum class BatteryStyle {
    OFF,
    BADGE,
    RING,
}

/**
 * Per-device customisation for the output chip: a friendly name, a photo and how the
 * battery is drawn. Keyed by the Bluetooth address when Android exposes one, otherwise by
 * the advertised name, so the same headset keeps its settings across sessions.
 */
@Singleton
class OutputDeviceStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("output_devices", Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(loadProfiles())

    /** Every device this phone has played through, favourites first, newest next. */
    val profiles: StateFlow<List<OutputDeviceProfile>> = _profiles.asStateFlow()

    /**
     * Records the visible identity of a device each time it becomes (or stays) active, so a
     * headset remembered here can still be listed after it disconnects.
     */
    fun rememberDevice(device: AudioOutputDevice) {
        // The phone itself is always the fallback output; saving it would only add noise to
        // the "previous devices" list.
        if (device.kind == OutputKind.PHONE) return
        val keys = knownKeys().toMutableSet()
        val added = keys.add(device.key)
        prefs.edit().apply {
            putString("${device.key}.name", device.name)
            putString("${device.key}.kind", device.kind.name)
            putBoolean("${device.key}.bt", device.isBluetooth)
            putLong("${device.key}.seen", System.currentTimeMillis())
            if (added) putStringSet(KEY_PROFILES, keys)
        }.apply()
        publish()
    }

    fun isFavorite(key: String): Boolean = prefs.getBoolean("$key.favorite", false)

    fun setFavorite(key: String, favorite: Boolean) {
        prefs.edit().putBoolean("$key.favorite", favorite).apply()
        publish()
    }

    /** Deletes the saved profile (including the copied photo); the live route is untouched. */
    fun forget(key: String) {
        val photo = imagePath(key)
        val known = knownKeys().toMutableSet()
        known.remove(key)
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith("$key.") }.forEach { remove(it) }
            putStringSet(KEY_PROFILES, known)
        }.apply()
        photo?.let { path -> runCatching { File(path).delete() } }
        publish()
    }

    fun publish() {
        _profiles.value = loadProfiles()
    }

    private fun knownKeys(): Set<String> =
        prefs.getStringSet(KEY_PROFILES, emptySet()).orEmpty().toSet()

    private fun loadProfiles(): List<OutputDeviceProfile> =
        knownKeys().mapNotNull { key ->
            val name = prefs.getString("$key.name", null)?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val kind = runCatching {
                OutputKind.valueOf(prefs.getString("$key.kind", null).orEmpty())
            }.getOrDefault(OutputKind.OTHER)
            OutputDeviceProfile(
                key = key,
                name = name,
                kind = kind,
                isBluetooth = prefs.getBoolean("$key.bt", !key.startsWith("name:")),
                lastSeenMs = prefs.getLong("$key.seen", 0L),
                favorite = prefs.getBoolean("$key.favorite", false),
                alias = alias(key),
                imagePath = imagePath(key),
                batteryStyle = batteryStyle(key),
                manualBattery = manualBattery(key),
            )
        }.sortedWith(
            compareByDescending<OutputDeviceProfile> { it.favorite }
                .thenByDescending { it.lastSeenMs },
        )

    fun alias(key: String): String? =
        prefs.getString("$key.alias", null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setAlias(key: String, alias: String?) {
        prefs.edit().apply {
            val value = alias?.trim()
            if (value.isNullOrEmpty()) remove("$key.alias") else putString("$key.alias", value)
        }.apply()
        publish()
    }

    fun imagePath(key: String): String? =
        prefs.getString("$key.image", null)?.takeIf { File(it).isFile }

    /** Copies the picked photo into app storage so the grant can expire safely. */
    fun setImage(key: String, uri: Uri?): String? {
        if (uri == null) {
            prefs.edit().remove("$key.image").apply()
            publish()
            return null
        }
        val directory = File(context.filesDir, "device-images").apply { mkdirs() }
        val target = File(directory, "${key.hashCode().toUInt().toString(16)}.img")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Image unreadable")
        }.isSuccess
        if (!copied) return null
        prefs.edit().putString("$key.image", target.absolutePath).apply()
        publish()
        return target.absolutePath
    }

    fun batteryStyle(key: String): BatteryStyle = runCatching {
        BatteryStyle.valueOf(
            prefs.getString("$key.batteryStyle", null) ?: BatteryStyle.BADGE.name
        )
    }.getOrDefault(BatteryStyle.BADGE)

    fun setBatteryStyle(key: String, style: BatteryStyle) {
        prefs.edit().putString("$key.batteryStyle", style.name).apply()
        publish()
    }

    /** A hand-entered percentage for devices whose charge Android does not expose. */
    fun manualBattery(key: String): Int? =
        prefs.getInt("$key.manualBattery", -1).takeIf { it in 0..100 }

    fun setManualBattery(key: String, percent: Int?) {
        prefs.edit().apply {
            if (percent == null) remove("$key.manualBattery")
            else putInt("$key.manualBattery", percent.coerceIn(0, 100))
        }.apply()
        publish()
    }

    private companion object {
        const val KEY_PROFILES = "profiles"
    }
}
