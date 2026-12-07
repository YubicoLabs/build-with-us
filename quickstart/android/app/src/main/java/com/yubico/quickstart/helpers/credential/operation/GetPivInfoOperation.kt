package com.yubico.quickstart.helpers.credential.operation

import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.yubikit.core.Version
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.application.SessionVersionOverride
import com.yubico.yubikit.core.smartcard.ApduException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.piv.KeyType
import com.yubico.yubikit.piv.ManagementKeyMetadata
import com.yubico.yubikit.piv.ManagementKeyType
import com.yubico.yubikit.piv.PinMetadata
import com.yubico.yubikit.piv.PinPolicy
import com.yubico.yubikit.piv.PivSession
import com.yubico.yubikit.piv.Slot
import com.yubico.yubikit.piv.SlotMetadata
import com.yubico.yubikit.piv.TouchPolicy
import com.yubico.quickstart.logging.YOLOLogger as Log

class GetPivInfoOperation(
    val success: (Information) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure), Pinless {

    data class Information(
        val version: String,
        val versionOverride: Boolean,
        val pqcSupported: Boolean,
        val pqcAlgorithms: Map<String, Boolean>,
        val serialNumber: String,
        val managementKeyMetadata: ManagementKeyMetadataInformation,
        val managementKeyType: ManagementKeyTypeInformation,
        val pinAttempts: Int,
        val pinMetadata: PinPukMetadata,
        val pukMetadata: PinPukMetadata,
        val slots: Map<String, SlotInformation?>,
    )

    data class ManagementKeyMetadataInformation(
        val keyType: String,
        val touchPolicy: String,
        val defaultValue: Boolean,
    )

    data class ManagementKeyTypeInformation(
        val value: String,
        val cipherName: String,
        val keyLength: Int,
        val challengeLength: Int,
    )

    data class PinPukMetadata(
        val defaultValue: Boolean,
        val totalAttempts: Int,
        val attemptsRemaining: Int,
    )

    data class SlotInformation(
        val slotName: String,
        val keyType: String,
        val pinPolicy: String,
        val touchPolicy: String,
        val generated: Boolean,
    )

    override fun invoke(device: YubiKeyDevice, pin: String?) {
        val connection = device.openConnection(SmartCardConnection::class.java)
        try {
            val piv = PivSession(connection)

            val originalVersion = piv.version
            var overwritten = false
            if (originalVersion.isLessThan(1, 0, 0)) {
                YOLOLogger.i("PIV", "Overriding debug versions")
                overwritten = true
                SessionVersionOverride.set(
                    Version(6, 6, 6)
                )
            }

            val pqcAlgorithms = listOf(
                KeyType.MLDSA44,
                KeyType.MLDSA65,
                KeyType.MLDSA87,
                KeyType.MLKEM512,
                KeyType.MLKEM768,
                KeyType.MLKEM1024,
            ).associate { keyType ->
                String.format(
                    "%s (0x%02X)",
                    keyType.name, keyType.value
                ) to try {
                    piv.checkKeySupport(
                        /*keyType = */keyType,
                        /*pinPolicy = */PinPolicy.NEVER,
                        /*touchPolicy = */TouchPolicy.NEVER,
                        /*generate =*/true,
                    )
                    true
                } catch (_: UnsupportedOperationException) {
                    false
                }
            }
            val pqcSupported = pqcAlgorithms.values.any()

            val info = piv.toInformation(
                overwritten = overwritten,
                pqcSupported = pqcSupported,
                pqcAlgorithms = pqcAlgorithms
            )

            if (overwritten) {
                SessionVersionOverride.set(originalVersion)
            }

            success(info)
        } catch (th: Throwable) {
            failure(th)
        } finally {
            connection.close()
        }
    }
}

private fun PivSession.toInformation(
    overwritten: Boolean,
    pqcSupported: Boolean,
    pqcAlgorithms: Map<String, Boolean>,
) = GetPivInfoOperation.Information(
    version = version.toString(),
    versionOverride = overwritten,
    pqcSupported = pqcSupported,
    pqcAlgorithms = pqcAlgorithms,
    serialNumber = serialNumber.toString(),
    managementKeyMetadata = managementKeyMetadata.toInformation(),
    managementKeyType = managementKeyType.toInformation(),
    pinAttempts = pinAttempts,
    pinMetadata = pinMetadata.toInformation(),
    pukMetadata = pukMetadata.toInformation(),
    slots = Slot.entries.associate { slot ->
        val key = String.format("%s @ 0x%02X", slot.name, slot.value)
        val value = try {
            getSlotMetadata(slot).toInformation(slot)
        } catch (apdu: ApduException) {
            if (apdu.sw.compareTo(0x6A88) == 0) {
                Log.e(tagForLog, "No slot for $slot")
            } else {
                throw IllegalStateException("Cannot get slot information for $slot.", apdu)
            }

            null
        } catch (th: Throwable) {
            null
        }

        key to value
    }
)

private fun ManagementKeyMetadata.toInformation() = GetPivInfoOperation.ManagementKeyMetadataInformation(
    keyType = keyType.name,
    touchPolicy = touchPolicy.name,
    defaultValue = isDefaultValue
)

private fun ManagementKeyType.toInformation() = GetPivInfoOperation.ManagementKeyTypeInformation(
    value = value.toHexString(),
    cipherName = cipherName,
    keyLength = keyLength,
    challengeLength = challengeLength,
)

private fun PinMetadata.toInformation() = GetPivInfoOperation.PinPukMetadata(
    defaultValue = isDefaultValue,
    totalAttempts = totalAttempts,
    attemptsRemaining = attemptsRemaining,
)

private fun SlotMetadata.toInformation(slot: Slot): GetPivInfoOperation.SlotInformation =
    GetPivInfoOperation.SlotInformation(
        slotName = String.format("%04x", slot.value),
        keyType = "${keyType.name} (${keyType.params.algorithm}@${keyType.params.bitLength}b)",
        pinPolicy = pinPolicy.name,
        touchPolicy = touchPolicy.name,
        generated = isGenerated,
    )
