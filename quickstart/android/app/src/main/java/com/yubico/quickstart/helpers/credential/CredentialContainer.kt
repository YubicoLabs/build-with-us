package com.yubico.quickstart.helpers.credential

import android.app.Activity
import android.app.AlertDialog
import android.security.keystore.UserNotAuthenticatedException
import android.text.InputType
import android.widget.EditText
import com.yubico.quickstart.helpers.credential.operation.Operation
import com.yubico.quickstart.helpers.credential.operation.Pinless
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.yubikit.android.YubiKitManager
import com.yubico.yubikit.android.transport.nfc.NfcConfiguration
import com.yubico.yubikit.android.transport.nfc.NfcNotAvailable
import com.yubico.yubikit.android.transport.nfc.NfcYubiKeyDevice
import com.yubico.yubikit.android.transport.usb.UsbConfiguration
import com.yubico.yubikit.android.transport.usb.UsbYubiKeyDevice
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.util.Callback
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.EmptyCoroutineContext
import com.yubico.quickstart.logging.YOLOLogger as Log


class CredentialContainer(
    val activity: Activity,
) {
    private val manager: YubiKitManager = YubiKitManager(activity)

    private val usbListener: Callback<UsbYubiKeyDevice> =
        Callback { device ->
            deviceConnected(device)
        }

    private val nfcListener: Callback<NfcYubiKeyDevice> =
        Callback { device ->
            deviceConnected(device)
        }

    private fun startDiscoveries() {
        manager.startUsbDiscovery(
            UsbConfiguration().handlePermissions(true),
            usbListener,
        )

        try {
            manager.startNfcDiscovery(
                NfcConfiguration().timeout(120_000),
                activity,
                nfcListener,
            )
        } catch (e: NfcNotAvailable) {
            Log.e(tagForLog, "No NFC, ignoring.", e)
        }
    }

    private fun stopDiscoveries() {
        manager.stopNfcDiscovery(activity)
        manager.stopUsbDiscovery()
    }

    private var lastOperation: Operation? = null

    fun findYubiKeyAndDo(
        operation: Operation
    ) {
        Log.i(tagForLog, "yubico '${operation.javaClass.canonicalName}' implementation called.")
        stopDiscoveries()

        startDiscoveries()

        lastOperation = operation
    }

    private fun askForPin(
        operation: Operation,
        device: YubiKeyDevice,
    ) {
        requestPin { providedPin ->
            if (providedPin != null) {
                operation(device, providedPin)
            } else {
                operation.failure(
                    UserNotAuthenticatedException(
                        "User did enter empty pin.",
                    ),
                )
            }

            stopDiscoveries()
        }
    }

    private fun deviceConnected(device: YubiKeyDevice) {
        lastOperation?.let { operation ->
            if (operation is Pinless) {
                operation(device, null)
                stopDiscoveries()
            } else {
                askForPin(operation, device)
            }
        }

        lastOperation = null
    }

    private fun requestPin(callback: (String?) -> Unit) {
        Dispatchers.Main.dispatch(EmptyCoroutineContext) {

            val pinEdit =
                EditText(activity).apply {
                    hint = "Enter your PIN"
                    maxLines = 1
                    minLines = 1
                    inputType =
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                }

            val dialog =
                AlertDialog.Builder(activity)
                    .setTitle("Please enter your PIN.")
                    .setView(pinEdit)
                    .setPositiveButton(android.R.string.ok) { dialog, which ->
                        Log.i(tagForLog, "PIN entered.")
                        dialog.dismiss()
                        callback(pinEdit.text.toString())
                    }
                    .setNegativeButton(android.R.string.cancel) { dialog, which ->
                        Log.i(tagForLog, "PIN entry cancelled.")
                        dialog.dismiss()
                        callback(null)
                    }.show()

            pinEdit.setOnEditorActionListener { v, actionId, event ->
                dialog.dismiss()
                callback(v.text.toString())
                true
            }
        }
    }
}

fun getClientOptions(
    type: String,
    challenge: String,
    origin: String,
) = "{\"type\":\"$type\",\"challenge\":\"$challenge\",\"origin\":\"https://$origin\"}"
    .toByteArray()
