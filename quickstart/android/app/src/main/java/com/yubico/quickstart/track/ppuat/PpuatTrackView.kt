package com.yubico.quickstart.track.ppuat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.yubico.quickstart.R
import com.yubico.quickstart.helpers.ellipsize
import com.yubico.quickstart.track.InProgressView
import com.yubico.quickstart.track.UserInformationView

@Composable
fun PpuatTrackView(
    vm: PpuatTrackViewModel,
    onCopyToClipBoard: (String) -> Unit,
    onFinished: () -> Unit,
) {
    val state by remember { vm.state }

    when (val typedState = state) {
        is PpuatTrackViewModel.State.WaitingForUser -> InProgressView(
            stringResource(R.string.general_waiting_for_yubikey)
        )

        is PpuatTrackViewModel.State.WaitingForApp -> InProgressView(
            stringResource(R.string.general_waiting_for_yubikey)
        )

        is PpuatTrackViewModel.State.NoTokenPresent -> UserInformationView(
            title = "No Token Found",
            message = "Please continue to create a token.",
            confirmationButtonTitle = "Create Token",
            onConfirm = vm::createToken,
            onFinished = onFinished,
        )

        is PpuatTrackViewModel.State.TokenBlobsPresent -> UserInformationView(
            title = "Stored token(s) found",
            message = "Select token to continue:",
            informationItems = typedState.blobs.map {
                "${it.name}(@${it.serial})\n${it.token.toHexString().ellipsize(16)}"
            },
            onInformationSelected = { vm.showCredentials(typedState.blobs[it]) },
            dismissButtonTitle = "Delete All Tokens",
            onDismissed = {
                typedState.blobs.forEach {
                    vm.deleteToken(it.serial)
                }
            },
            confirmationButtonTitle = "Create New Token",
            onConfirm = { vm.createToken() },
            onFinished = onFinished,
        )

        is PpuatTrackViewModel.State.ListCredentialsWithToken -> UserInformationView(
            title = "Credentials Found",
            message = "The following credentials were found for a token with length ${typedState.token.size}:",
            informationItems = typedState.credentials,
            confirmationButtonTitle = "Delete Token",
            onConfirm = { vm.deleteToken(typedState.serial) },
            onFinished = onFinished,
            onInformationSelected = {
                onCopyToClipBoard(
                    typedState.credentials[it]
                )
            }
        )

        is PpuatTrackViewModel.State.Error -> UserInformationView(
            title = typedState.title,
            message = typedState.message,
            informationItems = typedState.logs,
            onInformationSelected = { onCopyToClipBoard(typedState.logs[it]) },
            onDismissed = { onCopyToClipBoard(typedState.logs.joinToString("\n")) },
            confirmationButtonTitle = "Ok",
            onFinished = onFinished,
        )
    }
}
