package com.yubico.quickstart.helpers.credential.operation

import com.yubico.quickstart.logging.YOLOLogger
import com.yubico.yubikit.core.Version
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.application.SessionVersionOverride
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.piv.PivSession

class GetPivInfoOperation(
    val success: (Information) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure), Pinless {

    data class Information(
        val version: String,
        val versionOverride: Boolean,
        val serialNumber: String,
        val managementKeyMetadataKeyType: String,
        val managementKeyMetadataTouchPolicy: String,
        val managementKeyMetadataIsDefaultValue: Boolean,
        val managementKeyTypeValue: String,
        val managementKeyTypeCipherName: String,
        val managementKeyTypeKeyLength: Int,
        val managementKeyTypeChallengeLength: Int,
        val pinAttempts: Int,
        val pinMetadataDefaultValue: Boolean,
        val pinMetadataTotalAttempts: Int,
        val pinMetadataAttemptsRemaining: Int,
        val pukMetadataDefaultValue: Boolean,
        val pukMetadataTotalAttempts: Int,
        val pukMetadataAttemptsRemaining: Int,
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

            val info = piv.toInformation(overwritten)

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

private fun PivSession.toInformation(overwritten: Boolean) = GetPivInfoOperation.Information(
    version = version.toString(),
    versionOverride = overwritten,
    serialNumber = serialNumber.toString(),
    managementKeyMetadataKeyType = managementKeyMetadata.keyType.name,
    managementKeyMetadataTouchPolicy = managementKeyMetadata.touchPolicy.name,
    managementKeyMetadataIsDefaultValue = managementKeyMetadata.isDefaultValue,
    managementKeyTypeValue = managementKeyType.name,
    managementKeyTypeCipherName = managementKeyType.cipherName,
    managementKeyTypeKeyLength = managementKeyType.keyLength,
    managementKeyTypeChallengeLength = managementKeyType.challengeLength,
    pinAttempts = pinAttempts,
    pinMetadataDefaultValue = pinMetadata.isDefaultValue,
    pinMetadataTotalAttempts = pinMetadata.totalAttempts,
    pinMetadataAttemptsRemaining = pinMetadata.attemptsRemaining,
    pukMetadataDefaultValue = pukMetadata.isDefaultValue,
    pukMetadataTotalAttempts = pukMetadata.totalAttempts,
    pukMetadataAttemptsRemaining = pukMetadata.attemptsRemaining,
)
