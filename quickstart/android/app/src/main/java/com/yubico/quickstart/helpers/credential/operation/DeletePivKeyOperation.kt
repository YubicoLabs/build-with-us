package com.yubico.quickstart.helpers.credential.operation

import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.logging.humanErrorMessage
import com.yubico.yubikit.core.Version
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.application.SessionVersionOverride
import com.yubico.yubikit.core.smartcard.ApduException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.piv.PivSession
import com.yubico.yubikit.piv.Slot
import com.yubico.quickstart.logging.YOLOLogger as Log

class DeletePivKeyOperation(
    val success: () -> Unit,
    override val failure: (Throwable) -> Unit,
    val managementKey: ByteArray = byteArrayOf(
        0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
        0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
        0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
    ),
) : Operation(failure), Pinless {

    override fun invoke(device: YubiKeyDevice, pin: String?) {
        val connection = device.openConnection(SmartCardConnection::class.java)
        try {
            SessionVersionOverride.set(Version(6, 6, 6))

            val piv = PivSession(connection)
            piv.authenticate(managementKey)

            piv.deleteKey(Slot.SIGNATURE)

            success()
        } catch (apdu: ApduException) {
            val augmented = IllegalStateException(
                "Hardware Error: ${
                    String.format(
                        "0x%02x",
                        apdu.sw
                    )
                }: ${apdu.humanErrorMessage}", apdu
            )
            Log.e(tagForLog, "Could not generate key.", augmented)
            failure(augmented)
        } catch (th: Throwable) {
            Log.e(tagForLog, "Could not generate key.", th)
            failure(th)
        } finally {
            connection.close()
        }
    }
}
