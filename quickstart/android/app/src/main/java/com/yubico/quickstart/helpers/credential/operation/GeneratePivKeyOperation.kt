package com.yubico.quickstart.helpers.credential.operation

import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.helpers.times
import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.quickstart.logging.humanErrorMessage
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.smartcard.ApduException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.piv.KeyType
import com.yubico.yubikit.piv.PinPolicy
import com.yubico.yubikit.piv.PivSession
import com.yubico.yubikit.piv.Slot
import com.yubico.yubikit.piv.SlotMetadata
import com.yubico.yubikit.piv.TouchPolicy
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPublicKeyParameters
import org.bouncycastle.crypto.signers.MLDSASigner
import org.bouncycastle.pqc.crypto.util.PublicKeyFactory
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
        try {
            val piv = PivSession(connection)
            YOLOLogger.i("PIV", "Overriding debug versions")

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
            if (!mlSupported) {
                failure(IllegalStateException("Authenticator doesn't support MLDSA87 keytype."))
                return
            }

            piv.authenticate(managementKey)

            var meta = try {
                piv.getSlotMetadata(Slot.SIGNATURE)
            } catch (_: ApduException) {
                null
            }

            if (meta == null) {
                val pkv = piv.generateKey(Slot.SIGNATURE, KeyType.MLDSA87, PinPolicy.DEFAULT, TouchPolicy.DEFAULT)
                Log.i(tagForLog, "Created new public key in slot SIGNATURE: $pkv")
            }
            Log.i(tagForLog, "Metadata for Signature: $meta")

            meta = piv.getSlotMetadata(Slot.SIGNATURE)
            if (!meta.usesMLAlgorithm()) {
                failure(IllegalStateException("Slot is not using an ML algorithm."))
                return
            }

            val charPin = pin?.toCharArray() ?: charArrayOf()
            Log.i(tagForLog, "PIN: ${"*" * charPin.size}")

            piv.verifyPin(charPin)

            val publicKeyBytes = meta.publicKeyValues.encoded
            val publicKeyBytesHexed = publicKeyBytes.toHexString()
            Log.i(tagForLog, "PublicKeyValues $publicKeyBytesHexed")

            val payload = "hello world"
            val payloadBytes = payload.toByteArray()
            val signature = piv.rawSignOrDecrypt(
                Slot.SIGNATURE,
                KeyType.MLDSA87,
                payloadBytes
            )

            val hexedSign = signature.toHexString()
            Log.i(tagForLog, "signature: $hexedSign")

            val verified = if(verify(publicKeyBytes, payloadBytes, signature)) "👍" else "🚫"

            success(
                """
                    PAYLOAD:    $payload
                    PUBLIC KEY: $publicKeyBytesHexed
                    SIGNATURE:  $hexedSign
                    VERIFIED:   $verified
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
        }
    }

    private fun verify(
        publicKeyBytes: ByteArray,
        payloadBytes: ByteArray,
        signature: ByteArray
    ): Boolean {
        val spki = SubjectPublicKeyInfo.getInstance(publicKeyBytes)
        val rawPublicKeyBytes = spki.publicKeyData.octets

        val publicKey = MLDSAPublicKeyParameters(
            MLDSAParameters.ml_dsa_87,
            rawPublicKeyBytes
        )

        val verifier = MLDSASigner()
        verifier.init(false, publicKey)
        verifier.update(payloadBytes, 0, payloadBytes.size)

        val verified = verifier.verifySignature(signature)
        return verified
    }
}

private fun SlotMetadata.usesMLAlgorithm(): Boolean = when (keyType) {
    KeyType.MLDSA44 -> true
    KeyType.MLDSA65 -> true
    KeyType.MLDSA87 -> true
    KeyType.MLKEM512 -> true
    KeyType.MLKEM768 -> true
    KeyType.MLKEM1024 -> true
    else -> false
}
