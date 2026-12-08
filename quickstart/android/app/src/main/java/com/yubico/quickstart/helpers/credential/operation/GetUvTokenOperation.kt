package com.yubico.quickstart.helpers.credential.operation

import android.security.keystore.UserNotAuthenticatedException
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.helpers.times
import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.ctap.ClientPin
import com.yubico.yubikit.fido.ctap.Ctap2Session
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocolV2
import com.yubico.yubikit.management.ManagementSession

class GetUvTokenOperation(
    val rpId: String,
    val success: (serialNumber: Int, name: String, token: ByteArray) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure) {
    override operator fun invoke(
        device: YubiKeyDevice,
        pin: String?,
    ) {
        if (pin.isNullOrEmpty()) {
            failure(
                UserNotAuthenticatedException("User did enter empty pin.")
            )

            return
        }

        val connection = device.openConnection(SmartCardConnection::class.java)
        try {
            val session = Ctap2Session(connection)
            val clientPin = ClientPin(session, PinUvAuthProtocolV2())
            val token = clientPin.getPinToken(
                pin.toCharArray(),
                ClientPin.PIN_PERMISSION_PCMR,
                null
            )

            val management = ManagementSession(connection)
            val serialNumber = management.deviceInfo.serialNumber ?: -1
            val name = management.deviceInfo.name ?: management.version.toString()

            // print blinded token as debug message. Remember: Never print tokens in production.
            YOLOLogger.d(tagForLog, "Token for device '$name'(@$serialNumber) created: ${token.size * "•"}.")
            success(
                serialNumber ,
                name,
                token
            )
        } catch (th: Throwable) {
            YOLOLogger.e(tagForLog, "Couldn't create a session.", th)
            failure(th)
        } finally {
            connection.close()
        }
    }
}
