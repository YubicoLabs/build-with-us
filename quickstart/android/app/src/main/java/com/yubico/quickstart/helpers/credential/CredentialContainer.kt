package com.yubico.quickstart.helpers.credential

import android.R
import android.app.Activity
import android.app.AlertDialog
import android.security.keystore.UserNotAuthenticatedException
import android.text.InputType
import android.widget.EditText
import com.yubico.quickstart.helpers.credential.operation.CreateOperation
import com.yubico.quickstart.helpers.credential.operation.DeletePivKeyOperation
import com.yubico.quickstart.helpers.credential.operation.GeneratePivKeyOperation
import com.yubico.quickstart.helpers.credential.operation.GetInfoOperation
import com.yubico.quickstart.helpers.credential.operation.GetOperation
import com.yubico.quickstart.helpers.credential.operation.GetPivInfoOperation
import com.yubico.quickstart.helpers.credential.operation.GetUvTokenOperation
import com.yubico.quickstart.helpers.credential.operation.GetWithUvOperation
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
import com.yubico.yubikit.fido.ctap.CredentialManagement
import com.yubico.yubikit.fido.webauthn.PublicKeyCredential
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialCreationOptions
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialRequestOptions
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import com.yubico.quickstart.logging.YOLOLogger as Log


private data class LastPin(
    val pin: String,
    val timestamp: ValueTimeMark,
)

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
                NfcConfiguration().timeout(60_000),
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

    private var lastPinUsed: LastPin? = null

    fun create(
        options: PublicKeyCredentialCreationOptions,
        successCallback: (PublicKeyCredential) -> Unit,
        failureCallback: (Throwable) -> Unit,
    ) {
        Log.i(tagForLog, "yubico create implementation called.")

        startDiscoveries()

        lastOperation =
            CreateOperation(
                options = options,
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getInfo(
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (GetInfoOperation.Information) -> Unit,
    ) {
        Log.i(tagForLog, "yubico getinfo implementation called.")
        startDiscoveries()

        lastOperation =
            GetInfoOperation(
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getPivInformation(
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (GetPivInfoOperation.Information) -> Unit,
    ) {
        Log.i(tagForLog, "yubico getpiv called.")
        startDiscoveries()

        lastOperation =
            GetPivInfoOperation(
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun generatePivKey(
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (String) -> Unit,
    ) {
        Log.i(tagForLog, "yubico gen piv called.")
        startDiscoveries()

        lastOperation =
            GeneratePivKeyOperation(
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun deletePivKey(
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO KEY", it) },
        successCallback: () -> Unit,
    ) {
        Log.i(tagForLog, "yubico del piv called.")
        startDiscoveries()

        lastOperation =
            DeletePivKeyOperation(
                success = {
                    stopDiscoveries()
                    successCallback()
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                },
            )
    }

    fun getPpuatToken(
        rpId: String,
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (serialNumber: Int, token: ByteArray) -> Unit,
    ) {
        Log.i(tagForLog, "yubico ppuat creation called.")
        startDiscoveries()

        lastOperation =
            GetUvTokenOperation(
                rpId = rpId,
                success = { serialNumber, token ->
                    stopDiscoveries()
                    successCallback(serialNumber, token)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getCredentialsWithUvToken(
        token: ByteArray,
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (List<CredentialManagement.CredentialData>) -> Unit,
    ) {
        Log.i(tagForLog, "yubico credentials with uv called.")
        startDiscoveries()

        lastOperation =
            GetWithUvOperation(
                token = token,
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun get(
        options: PublicKeyCredentialRequestOptions,
        successCallback: (credential: PublicKeyCredential) -> Unit,
        failureCallback: (Throwable) -> Unit,
    ) {
        Log.i(tagForLog, "yubico get implementation called.")

        startDiscoveries()

        lastOperation =
            GetOperation(
                activity = activity,
                options = options,
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                },
            )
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
        }
    }

    private fun deviceConnected(device: YubiKeyDevice) {
        lastOperation?.let { operation ->
            if (operation is Pinless) {
                operation(device, null)
            } else {
                askForPin(operation, device)
            }
        }
    }

    private fun requestPin(callback: (String?) -> Unit) {
        if (lastPinUsed != null &&
            (lastPinUsed!!.timestamp + 60.seconds).hasNotPassedNow()
        ) {
            lastPinUsed = lastPinUsed!!.copy(timestamp = TimeSource.Monotonic.markNow())
            callback(lastPinUsed?.pin)
            return
        }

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
                    .setPositiveButton(R.string.ok) { dialog, which ->
                        Log.i(tagForLog, "PIN entered.")
                        dialog.dismiss()
                        lastPinUsed = LastPin(
                            pin = pinEdit.text.toString(),
                            timestamp = TimeSource.Monotonic.markNow()
                        )
                        callback(pinEdit.text.toString())
                    }
                    .setNegativeButton(R.string.cancel) { dialog, which ->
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
