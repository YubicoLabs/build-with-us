package com.yubico.quickstart.track.info

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.yubico.quickstart.R
import com.yubico.quickstart.helpers.Operation
import com.yubico.quickstart.helpers.Operation.GetInfoOperation
import com.yubico.quickstart.track.InProgressView
import com.yubico.quickstart.track.ApplicationInformationView
import com.yubico.quickstart.track.UserInformationView

@Composable
fun InfoTrackView(
    vm: InfoTrackViewModel,
    onCopyToClipBoard: (String) -> Unit,
    onFinished: () -> Unit,
) {
    val state by remember(vm) { vm.state }

    when (val typedState = state) {
        is InfoTrackViewModel.State.InProgress -> InProgressView(
            stringResource(R.string.general_waiting_for_yubikey)
        )

        is InfoTrackViewModel.State.Error -> UserInformationView(
            title = typedState.title,
            message = typedState.message,
            informationItems = typedState.logs,
            onInformationSelected = { onCopyToClipBoard(typedState.logs[it]) },
            onCopyToClipBoard = onCopyToClipBoard,
            onFinished = onFinished,
        )

        is InfoTrackViewModel.State.InformationRequested -> ApplicationInformationView(
            typedState.information.toMap(),
            onFinished = onFinished,
            copy = onCopyToClipBoard,
        )
    }
}

private fun Operation.GetInfoOperation.Information.toMap(): Map<String, Map<String, Any?>> = mapOf(
    "Device" to device.mapOf(),
    "Session" to session.mapOf()
)

private fun GetInfoOperation.Information.DeviceInformation.mapOf(): Map<String, Any?> = mapOf(
    "enabledCapabilities" to enabledCapabilities,
    "autoEject" to autoEjectTimeout,
    "challengeTimeout" to challengeResponseTimeout,
    "deviceFlags" to deviceFlags,
    "nfcRestricted" to nfcRestricted,
    "serialNumber" to serialNumber,
    "deviceVersion" to deviceVersion,
    "deviceVersionQ" to deviceVersionQualifier,
    "formFactor" to formFactor,
    "supportedCapa" to supportedCapabilities,
    "isLocked" to isLocked,
    "isFips" to isFips,
    "isSky" to isSky,
    "partNumber" to partNumber,
    "fipsCapable" to fipsCapable,
    "fipsApproved" to fipsApproved,
    "pinComplexity" to pinComplexity,
    "resetBlocked" to resetBlocked,
    "fpsVersion" to fpsVersion,
    "stmVersion" to stmVersion,
)

private fun GetInfoOperation.Information.SessionInformation.mapOf(): Map<String, Any?> = mapOf(
    "versions" to versions,
    "extensions" to extensions,
    "aaguid" to aaguid,
    "maxMsgSize" to maxMsgSize,
    "options" to options,
    "pinUvAuthProts" to pinUvAuthProtocols,
    "maxCredentials" to maxCredentialCountInList,
    "maxCredentialId" to maxCredentialIdLength,
    "transports" to transports,
    "algorithms" to algorithms,
    "maxLargeBlobArray" to maxSerializedLargeBlobArray,
    "forcePinChange" to forcePinChange,
    "minPinLength" to minPinLength,
    "firmwareVersion" to firmwareVersion,
    "maxCredBlobLength" to maxCredBlobLength,
    "maxRpidsForSetMinPinLength" to maxRpidsForSetMinPinLength,
    "preferredPlatformUvAttempts" to preferredPlatformUvAttempts,
    "uvModality" to uvModality,
    "certifications" to certifications,
    "remainingCredentials" to remainingDiscoverableCredentials,
    "vendorPrototypeConfig" to vendorPrototypeConfigCommands,
    "attestation" to attestationFormats,
    "uvCountSince" to uvCountSinceLastPinEntry,
    "longTouchForReset" to longTouchForReset,
    "encIdentifier" to encIdentifier,
    "transportsForReset" to transportsForReset,
    "pinComplexityPolicy" to pinComplexityPolicy,
    "pinComplexityPolicyUrl" to pinComplexityPolicyUrl,
    "maxPinLength" to maxPinLength,
    "authenticatorConfig" to authenticatorConfigCommands,
)
