package com.yubico.quickstart.track.piv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.yubico.quickstart.R
import com.yubico.quickstart.helpers.credential.operation.GetPivInfoOperation
import com.yubico.quickstart.helpers.ellipsize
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
                stringResource(R.string.track_piv_select_generate_option),
                stringResource(R.string.track_piv_select_delete_option),
            ),
            onInformationSelected = {
                when (it) {
                    0 -> vm.getInformation()
                    1 -> vm.generateKey()
                    2 -> vm.deleteKey()
                }
            },
            onFinished = onFinished,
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
            confirmationButtonTitle = stringResource(android.R.string.ok),
            informationItems = typedState.logs,
            onInformationSelected = { onCopyToClipBoard(typedState.logs[it]) },
            onDismissed = if (typedState.logs.isNotEmpty()) {
                { onCopyToClipBoard(typedState.logs.joinToString("\n")) }
            } else {
                null
            },
            onFinished = onFinished,
        )

        is PivTrackViewModel.State.KeyGenerated -> {
            val lineData = typedState.data.split("\n")
            UserInformationView(
                title = stringResource(R.string.track_piv_key_generated_title),
                message = "",
                informationItems = lineData.map { it.ellipsize(80) },
                onInformationSelected = { onCopyToClipBoard(lineData[it]) },
                confirmationButtonTitle = stringResource(android.R.string.ok),
                onFinished = { vm.goHome() },
            )
        }
    }
}

private fun GetPivInfoOperation.Information.toMap(): Map<String, Map<String, Any?>> = mapOf(
    "Post Quantum Cryptography (PQC)" to mapOf(
        "supported" to pqcSupported,
        "algorithms" to pqcAlgorithms.filter { it.value }.keys.toList().ifEmpty { "None" },
    ),
    "Personal Identity Verification (PIV)" to mapOf(
        "version" to version,
        "versionOverride" to versionOverride,
        "serialNumber" to serialNumber,
        "management" to mapOf(
            "type" to managementKeyMetadata.keyType,
            "touch" to managementKeyMetadata.touchPolicy,
            "default" to managementKeyMetadata.defaultValue,
        ),
        "managementKey" to mapOf(
            "value" to managementKeyType.value,
            "cipher" to managementKeyType.cipherName,
            "length" to managementKeyType.keyLength,
            "challenge" to managementKeyType.challengeLength,
        ),
        "pinAttempts" to pinAttempts,
        "pin" to mapOf(
            "default" to pinMetadata.defaultValue,
            "attempts" to pinMetadata.totalAttempts,
            "remaining" to pinMetadata.attemptsRemaining,
        ),
        "puk" to mapOf(
            "default" to pukMetadata.defaultValue,
            "attempts" to pukMetadata.totalAttempts,
            "remaining" to pukMetadata.attemptsRemaining,
        )
    ),
    "Slots" to slots.map { item ->
        val (k, v) = item

        k to v?.let {
            mapOf(
                "slot" to it.slotName,
                "keyType" to it.keyType,
                "pinPolicy" to it.pinPolicy,
                "touchPolicy" to it.touchPolicy,
                "generated" to it.generated,
            )
        }
    }.toMap()
)

