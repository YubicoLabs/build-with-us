package com.yubico.quickstart.helpers.credential.operation

import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.ctap.Ctap2Session
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialParameters
import com.yubico.yubikit.management.DeviceInfo
import com.yubico.yubikit.management.ManagementSession

class GetInfoOperation(
    val success: (Information) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure), Pinless {
    data class Information(
        val device: DeviceInformation,
        val session: SessionInformation,
    ) {
        data class DeviceInformation(
            val enabledCapabilities: Int?,
            val autoEjectTimeout: Short?,
            val challengeResponseTimeout: Byte?,
            val deviceFlags: Int?,
            val nfcRestricted: Boolean?,
            val serialNumber: Int,
            val deviceVersion: String,
            val deviceVersionQualifier: String,
            val formFactor: String,
            val supportedCapabilities: Int,
            val isLocked: Boolean,
            val isFips: Boolean,
            val isSky: Boolean,
            val partNumber: String,
            val fipsCapable: Int,
            val fipsApproved: Int,
            val pinComplexity: Boolean,
            val resetBlocked: Int,
            val fpsVersion: String,
            val stmVersion: String,
        )

        data class SessionInformation(
            val versions: List<String>,
            val extensions: List<String>,
            val aaguid: ByteArray,
            val maxMsgSize: Int,
            val options: Map<String, Any?>,
            val pinUvAuthProtocols: List<Int>,
            val maxCredentialCountInList: Int?,
            val maxCredentialIdLength: Int?,
            val transports: List<String>,
            val algorithms: List<PublicKeyCredentialParameters>,
            val maxSerializedLargeBlobArray: Int,
            val forcePinChange: Boolean,
            val minPinLength: Int,
            val firmwareVersion: Int?,
            val maxCredBlobLength: Int,
            val maxRpidsForSetMinPinLength: Int,
            val preferredPlatformUvAttempts: Int?,
            val uvModality: Int,
            val certifications: Map<String, Any>,
            val remainingDiscoverableCredentials: Int?,
            val vendorPrototypeConfigCommands: List<Int>?,
            val attestationFormats: List<String>,
            val uvCountSinceLastPinEntry: Int?,
            val longTouchForReset: Boolean,
            val encIdentifier: ByteArray?,
            val transportsForReset: List<String>,
            val pinComplexityPolicy: Boolean?,
            val pinComplexityPolicyUrl: ByteArray?,
            val maxPinLength: Int,
            val authenticatorConfigCommands: List<Int>?,
        )
    }

    override operator fun invoke(device: YubiKeyDevice, pin: String?) {
        val connection = device.openConnection(SmartCardConnection::class.java)
        try {
            val session = Ctap2Session(connection)
            val sessionInfo = session.info

            val management = ManagementSession(connection)
            val deviceInfo = management.deviceInfo

            success(
                Information(
                    device = deviceInfo.toDeviceInformation(device),
                    session = sessionInfo.toSessionInformation(),
                )
            )
        } catch (th: Throwable) {
            failure(th)
        } finally {
            connection.close()
        }
    }
}


private fun DeviceInfo.toDeviceInformation(device: YubiKeyDevice): GetInfoOperation.Information.DeviceInformation =
    GetInfoOperation.Information.DeviceInformation(
        serialNumber = serialNumber ?: -1,
        deviceVersion = version.toString(),
        deviceVersionQualifier = versionQualifier.toString(),
        formFactor = formFactor.name,
        supportedCapabilities = getSupportedCapabilities(device.transport),
        isLocked = isLocked,
        isFips = isFips,
        isSky = isSky,
        partNumber = partNumber ?: "",
        fipsCapable = fipsCapable,
        fipsApproved = fipsApproved,
        pinComplexity = pinComplexity,
        resetBlocked = resetBlocked,
        fpsVersion = fpsVersion?.toString() ?: "-1",
        stmVersion = stmVersion?.toString() ?: "-1",
        enabledCapabilities = config.getEnabledCapabilities(device.transport),
        autoEjectTimeout = config.autoEjectTimeout,
        challengeResponseTimeout = config.challengeResponseTimeout,
        deviceFlags = config.deviceFlags,
        nfcRestricted = config.nfcRestricted,
    )

private fun Ctap2Session.InfoData.toSessionInformation(): GetInfoOperation.Information.SessionInformation =
    GetInfoOperation.Information.SessionInformation(
        versions = versions,
        extensions = extensions,
        aaguid = aaguid,
        maxMsgSize = maxMsgSize,
        options = options,
        pinUvAuthProtocols = pinUvAuthProtocols,
        maxCredentialCountInList = maxCredentialCountInList,
        maxCredentialIdLength = maxCredentialIdLength,
        transports = transports,
        algorithms = algorithms,
        maxSerializedLargeBlobArray = maxSerializedLargeBlobArray,
        forcePinChange = forcePinChange,
        minPinLength = minPinLength,
        firmwareVersion = firmwareVersion,
        maxCredBlobLength = maxCredBlobLength,
        maxRpidsForSetMinPinLength = maxRpidsForSetMinPinLength,
        preferredPlatformUvAttempts = preferredPlatformUvAttempts,
        uvModality = uvModality,
        certifications = certifications,
        remainingDiscoverableCredentials = remainingDiscoverableCredentials,
        vendorPrototypeConfigCommands = vendorPrototypeConfigCommands,
        attestationFormats = attestationFormats,
        uvCountSinceLastPinEntry = uvCountSinceLastPinEntry,
        longTouchForReset = longTouchForReset,
        encIdentifier = encIdentifier,
        transportsForReset = transportsForReset,
        pinComplexityPolicy = pinComplexityPolicy,
        pinComplexityPolicyUrl = pinComplexityPolicyUrl,
        maxPinLength = maxPinLength,
        authenticatorConfigCommands = authenticatorConfigCommands,
    )
