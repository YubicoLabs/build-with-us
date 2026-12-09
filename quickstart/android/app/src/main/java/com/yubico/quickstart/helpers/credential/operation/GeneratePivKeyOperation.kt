package com.yubico.quickstart.helpers.credential.operation

import com.yubico.quickstart.helpers.ellipsize
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.helpers.times
import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.quickstart.logging.humanErrorMessage
import com.yubico.yubikit.core.Version
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.application.SessionVersionOverride
import com.yubico.yubikit.core.smartcard.ApduException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.piv.KeyType
import com.yubico.yubikit.piv.PinPolicy
import com.yubico.yubikit.piv.PivSession
import com.yubico.yubikit.piv.Slot
import com.yubico.yubikit.piv.TouchPolicy
import com.yubico.quickstart.logging.YOLOLogger as Log

class GeneratePivKeyOperation(
    val success: (String) -> Unit,
    override val failure: (Throwable) -> Unit,
    val managementKey: ByteArray = byteArrayOf(
        0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
        0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
        0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
    )
) : Operation(failure) {

    override fun invoke(device: YubiKeyDevice, pin: String?) {
        val connection = device.openConnection(SmartCardConnection::class.java)
        var overwritten = false
        var originalVersion = Version.parse("0.0.1")
        try {
            val piv = PivSession(connection)
            originalVersion = piv.version
            if (originalVersion.isLessThan(1, 0, 0)) {
                YOLOLogger.i("PIV", "Overriding debug versions")
                overwritten = true
                SessionVersionOverride.set(
                    Version(6, 6, 6)
                )
            }

            val mlSupported = try {
                piv.checkKeySupport(
                    /*keyType = */KeyType.MLDSA87,
                    /*pinPolicy = */PinPolicy.DEFAULT,
                    /*touchPolicy = */TouchPolicy.DEFAULT,
                    /*generate =*/true,
                )
                true
            } catch (_: UnsupportedOperationException) {
                false
            }

            Log.i(tagForLog, "Supports ML: $mlSupported")

            piv.authenticate(managementKey)

            val meta = try {
                piv.getSlotMetadata(Slot.SIGNATURE)
            } catch (_: ApduException) {
                null
            }
            Log.i(tagForLog, "Metadata for Signature: $meta")

            if (meta == null) {
                val pkv = piv.generateKey(Slot.SIGNATURE, KeyType.MLDSA87, PinPolicy.DEFAULT, TouchPolicy.DEFAULT)
                Log.i(tagForLog, "Created new public key in slot SIGNATURE: $pkv")
            }

            val charPin = pin?.toCharArray() ?: charArrayOf()
            Log.i(tagForLog, "PIN: ${"*" * charPin.size}")

            piv.verifyPin(charPin)

            val publicKeyValues = piv.getSlotMetadata(Slot.SIGNATURE).publicKeyValues.toPublicKey()
            val publicKeyValuesHexed = publicKeyValues.encoded.toHexString()
            Log.i(tagForLog, "PublicKeyValues $publicKeyValuesHexed")

            val payload = "hello world"
            val signature = piv.rawSignOrDecrypt(
                Slot.SIGNATURE,
                KeyType.MLDSA87,
                payload.toByteArray()
            )

            val hexedSign = signature.toHexString()
            Log.i(tagForLog, "signature: $hexedSign")

            success(
                """
                    PAYLOAD:    $payload
                    PUBLIC KEY: ${publicKeyValuesHexed}
                    SIGNATURE:  ${hexedSign}
                    VERIFIED:   🤷
                """.trimIndent()
            )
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

            if (overwritten) {
                SessionVersionOverride.set(originalVersion)
            }
        }
    }
}
