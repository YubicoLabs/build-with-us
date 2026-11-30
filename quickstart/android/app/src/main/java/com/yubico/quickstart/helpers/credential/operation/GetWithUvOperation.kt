package com.yubico.quickstart.helpers.credential.operation

import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.ctap.CredentialManagement
import com.yubico.yubikit.fido.ctap.Ctap2Session
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocolV2

data class GetWithUvOperation(
    val token: ByteArray,
    val success: (credentials: List<CredentialManagement.CredentialData>) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure), Pinless {
    override operator fun invoke(device: YubiKeyDevice, pin: String?) {

        val connection = device.openConnection(SmartCardConnection::class.java)
        try {
            val session = Ctap2Session(connection)
            val management = CredentialManagement(
                session,
                PinUvAuthProtocolV2(),
                token
            )

            val credentials = management.enumerateRps().flatMap { rp ->
                management.enumerateCredentials(
                    rp.rpIdHash
                )
            }

            success(credentials)
        } catch (th: Throwable) {
            failure(th)
        } finally {
            connection.close()
        }
    }
}
