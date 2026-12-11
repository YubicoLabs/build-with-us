package com.yubico.quickstart.helpers.credential.operation

import android.util.Base64
import com.yubico.quickstart.helpers.credential.getClientOptions
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.fido.CtapException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.client.WebAuthnClient
import com.yubico.yubikit.fido.client.clientdata.ClientDataProvider
import com.yubico.yubikit.fido.webauthn.PublicKeyCredential
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialCreationOptions

data class CreateOperation(
    val options: PublicKeyCredentialCreationOptions,
    val success: (PublicKeyCredential) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure) {
    override operator fun invoke(device: YubiKeyDevice, pin: String?) {

        val connection = device.openConnection(SmartCardConnection::class.java)

        val client = WebAuthnClient.create(connection, listOf(), null)
        val domain = options.rp.id ?: ""

        val clientJson: ByteArray =
            getClientOptions(
                type = "webauthn.create",
                origin = domain,
                challenge =
                    Base64.encodeToString(
                        options.challenge,
                        Base64.NO_PADDING or Base64.NO_WRAP or Base64.URL_SAFE,
                    ),
            )

        val enterprise = null
        val state = null

        try {
            val result: PublicKeyCredential =
                client.makeCredential(
                    ClientDataProvider.fromClientDataJson(clientJson),
                    options,
                    domain,
                    pin?.toCharArray(),
                    enterprise,
                    state,
                )
            client.close()

            YOLOLogger.i(tagForLog, "Done, created $result.")
            success(result)
        } catch (ctap: CtapException) {
            YOLOLogger.e(tagForLog, "Protocol exception: '${ctap.ctapError.toHumanReadable()}'.", ctap)
            failure(ctap)
        } catch (th: Throwable) {
            YOLOLogger.e(tagForLog, "Unexpected error: '${th.message}'.", th)
            failure(th)
        } finally {
            connection.close()
        }
    }
}
