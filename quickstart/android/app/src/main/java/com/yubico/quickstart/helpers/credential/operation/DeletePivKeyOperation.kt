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
        var overwritten = false
        var originalVersion = Version.parse("0.0.1")
        try {
            val piv = PivSession(connection)
            originalVersion = piv.version
            if (originalVersion.isLessThan(1, 0, 0)) {
                Log.i("PIV", "Overriding debug versions")
                overwritten = true
                SessionVersionOverride.set(
                    Version(6, 6, 6)
                )
            }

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
            if (overwritten) {
                SessionVersionOverride.set(
                    originalVersion
                )
            }
            connection.close()
        }
    }
}
