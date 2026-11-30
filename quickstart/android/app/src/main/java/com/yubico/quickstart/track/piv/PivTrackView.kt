package com.yubico.quickstart.track.piv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.yubico.quickstart.R
import com.yubico.quickstart.helpers.credential.operation.GetPivInfoOperation
import com.yubico.quickstart.track.ApplicationInformationView
import com.yubico.quickstart.track.InProgressView
import com.yubico.quickstart.track.UserInformationView

@Composable
fun PivTrackView(
    vm: PivTrackViewModel,
    onCopyToClipBoard: (String) -> Unit,
    onFinished: () -> Unit,
) {
    val state by remember(vm) { vm.state }

    when (val typedState = state) {
        is PivTrackViewModel.State.Select -> UserInformationView(
            stringResource(R.string.track_piv_select_title),
            message = stringResource(R.string.track_piv_select_message),
            informationItems = listOf(
                stringResource(R.string.track_piv_select_information_option),
            ),
            onInformationSelected = {
                when (it) {
                    0 -> vm.getInformation()
                }
            },
            onFinished = onFinished,
            onConfirm = onFinished,
        )

        is PivTrackViewModel.State.InProgress -> InProgressView(
            stringResource(R.string.general_waiting_for_yubikey)
        )

        is PivTrackViewModel.State.InformationReceived -> ApplicationInformationView(
            information = typedState.information.toMap(),
            onFinished = { vm.goHome() },
            copy = onCopyToClipBoard,
        )

        is PivTrackViewModel.State.Error -> UserInformationView(
            title = typedState.title,
            message = typedState.message,
            informationItems = typedState.logs,
            onInformationSelected = { onCopyToClipBoard(typedState.logs[it]) },
            onCopyToClipBoard = onCopyToClipBoard,
            onFinished = onFinished,
        )
    }
}

private fun GetPivInfoOperation.Information.toMap(): Map<String, Map<String, Any?>> = mapOf(
    "PIV" to mapOf(
        "version" to version,
        "versionOverride" to versionOverride,
        "serialNumber" to serialNumber,
        "management" to mapOf(
            "type" to managementKeyMetadataKeyType,
            "touch" to managementKeyMetadataTouchPolicy,
            "default" to managementKeyMetadataIsDefaultValue,
        ),
        "managementKey" to mapOf(
            "value" to managementKeyTypeValue,
            "cipher" to managementKeyTypeCipherName,
            "length" to managementKeyTypeKeyLength,
            "challenge" to managementKeyTypeChallengeLength,
        ),
        "pinAttempts" to pinAttempts,
        "pin" to mapOf(
            "default" to pinMetadataDefaultValue,
            "attempts" to pinMetadataTotalAttempts,
            "remaining" to pinMetadataAttemptsRemaining,
        ),
        "puk" to mapOf(
            "default" to pukMetadataDefaultValue,
            "attempts" to pukMetadataTotalAttempts,
            "remaining" to pukMetadataAttemptsRemaining,
        )
    )
)

