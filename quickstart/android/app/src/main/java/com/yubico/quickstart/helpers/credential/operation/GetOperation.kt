package com.yubico.quickstart.helpers.credential.operation

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.util.Base64
import com.yubico.quickstart.helpers.credential.getClientOptions
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.fido.CtapException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.client.MultipleAssertionsAvailable
import com.yubico.yubikit.fido.client.WebAuthnClient
import com.yubico.yubikit.fido.client.clientdata.ClientDataProvider
import com.yubico.yubikit.fido.webauthn.PublicKeyCredential
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialDescriptor
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialRequestOptions
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.EmptyCoroutineContext

data class GetOperation(
    val activity: Activity,
    val options: PublicKeyCredentialRequestOptions,
    val success: (credential: PublicKeyCredential) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure) {
    override operator fun invoke(device: YubiKeyDevice, pin: String?) {
        val connection = device.openConnection(SmartCardConnection::class.java)
        val client = WebAuthnClient.create(connection, listOf(), null)

        val domain = options.rpId ?: ""
        val clientDataJson =
            getClientOptions(
                type = "webauthn.get",
                origin = domain,
                challenge =
                    Base64.encodeToString(
                        options.challenge,
                        Base64.NO_PADDING or Base64.NO_WRAP or Base64.URL_SAFE,
                    ),
            )
        val enterprise = null
        try {
            val result =
                client.getAssertion(
                    ClientDataProvider.fromClientDataJson(clientDataJson),
                    options,
                    domain,
                    pin?.toCharArray(),
                    enterprise,
                )

            client.close()

            YOLOLogger.i(tagForLog, "Done, got $result.")
            success(result)
        } catch (ctap: CtapException) {
            YOLOLogger.e(tagForLog, "Protocol exception: '${ctap.ctapError.toHumanReadable()}'.", ctap)
            failure(ctap)
        } catch (multiple: MultipleAssertionsAvailable) {
            YOLOLogger.i(tagForLog, "Found several assertions. User selection needed.")
            requestSelection(device, pin, multiple)
        } catch (th: Throwable) {
            YOLOLogger.e(tagForLog, "Unexpected error: '${th.message}'.", th)
            failure(th)
        }
    }

    private fun requestSelection(
        device: YubiKeyDevice,
        pin: String?,
        multiple: MultipleAssertionsAvailable,
    ) {
        askForCredentialSelection(
            multiple,
            success = { credential ->
                GetOperation(
                    activity = activity,
                    options = PublicKeyCredentialRequestOptions(
                        options.challenge,
                        options.timeout,
                        options.rpId,
                        mutableListOf(
                            PublicKeyCredentialDescriptor(
                                "public-key",
                                credential.rawId,
                                null,
                            ),
                        ),
                        options.userVerification,
                        options.extensions
                    ),
                    success,
                    failure,
                ).invoke(
                    device = device,
                    pin = pin
                )
            },
            failure = {
                failure(Throwable("Credential not selected."))
            },
        )
    }

    private fun askForCredentialSelection(
        available: MultipleAssertionsAvailable,
        success: (PublicKeyCredential) -> Unit,
        failure: () -> Unit,
    ) {
        Dispatchers.Main.dispatch(EmptyCoroutineContext) {
            val items = available.users.map { it.displayName }.toTypedArray()
            val listener =
                DialogInterface.OnClickListener { dialog, which ->
                    val credential = available.select(which)
                    YOLOLogger.i(tagForLog, "credential selected: $credential")
                    dialog?.dismiss()

                    success(credential)
                }

            AlertDialog.Builder(activity)
                .setTitle("Select Credential")
                .setItems(items, listener)
                .setNegativeButton(android.R.string.cancel) { dialog, which ->
                    YOLOLogger.i(tagForLog, "No user selected.")
                    dialog.dismiss()
                    failure()
                }
                .show()
        }
    }
}

fun Byte.toHumanReadable(): String =
    CtapException::class.java.declaredFields.filter {
        it.name.startsWith("ERR_")
    }.firstOrNull { constant ->
        (constant.get(null) as Byte) == this
    }?.name
        ?: "Unknown CTAP ERROR"
