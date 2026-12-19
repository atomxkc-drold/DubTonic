package com.dubtonic.app.feature.player

import android.app.Activity
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.dubtonic.app.R

/**
 * Android only shares the active A2DP codec with an app that is associated with the
 * headphones through the Companion Device Manager. The association is per app package and
 * per headset, so this launches the system confirmation and then refreshes the link.
 */
@Composable
internal fun rememberCodecAssociation(
    onAssociated: () -> Unit,
): (String?) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onAssociated()
        } else {
            toast(context, context.getString(R.string.bluetooth_codec_association_cancelled))
        }
    }
    return { key ->
        val address = key?.takeIf { it.contains(":") }
        if (address == null) {
            toast(context, context.getString(R.string.bluetooth_codec_association_address))
        } else {
            val manager = context.getSystemService(CompanionDeviceManager::class.java)
            if (manager == null) {
                toast(context, context.getString(R.string.bluetooth_codec_association_unavailable))
            } else {
                runCatching {
                    val filter = BluetoothDeviceFilter.Builder()
                        .setAddress(address)
                        .build()
                    val request = AssociationRequest.Builder()
                        .addDeviceFilter(filter)
                        .setSingleDevice(true)
                        .build()
                    manager.associate(
                        request,
                        object : CompanionDeviceManager.Callback() {
                            override fun onAssociationPending(intentSender: IntentSender) {
                                launcher.launch(
                                    IntentSenderRequest.Builder(intentSender).build(),
                                )
                            }

                            override fun onFailure(error: CharSequence?) {
                                toast(
                                    context,
                                    error?.toString()
                                        ?: context.getString(
                                            R.string.bluetooth_codec_association_failed,
                                        ),
                                )
                            }
                        },
                        Handler(Looper.getMainLooper()),
                    )
                }.onFailure {
                    toast(context, context.getString(R.string.bluetooth_codec_association_failed))
                }
            }
        }
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
