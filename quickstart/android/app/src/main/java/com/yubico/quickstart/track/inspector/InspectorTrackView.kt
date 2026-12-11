package com.yubico.quickstart.track.inspector

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.yubico.quickstart.R
import com.yubico.quickstart.helpers.ellipsize
import com.yubico.quickstart.track.InProgressView
import com.yubico.quickstart.track.UserInformationView

@Composable
fun InspectorTrackView(
    vm: InspectorTrackViewModel,
    onCopyToClipBoard: (String) -> Unit,
    onFinished: () -> Unit,
) {
    val state by remember(vm) { vm.state }

    when (val typedState = state) {
        is InspectorTrackViewModel.State.InProgress -> InProgressView(
            stringResource(R.string.general_waiting_for_yubikey)
        )

        is InspectorTrackViewModel.State.CredentialsFound -> {
            val credentials = typedState.credentials
            UserInformationView(
                title = stringResource(R.string.track_inspector_credentials_found_title),
                message = stringResource(R.string.track_inspector_credentials_found_description),
                informationItems = credentials.map { credential ->
                    val acceptable = "ml" in credential.algorithm.lowercase()

                    """
                        ${credential.user} @ ${credential.rp}
                        ${credential.id.ellipsize(32)}
                        ${credential.algorithm}
                    """.trimIndent().warn(!acceptable)
                },
                onInformationSelected = {
                    onCopyToClipBoard(
                        "${credentials.getOrElse(it) { "" }}"
                    )
                },
                onFinished = onFinished,
            )
        }

        is InspectorTrackViewModel.State.Error -> UserInformationView(
            title = typedState.title,
            message = typedState.message,
            informationItems = typedState.logs,
            onInformationSelected = { onCopyToClipBoard(typedState.logs[it]) },
            onDismissed = { onCopyToClipBoard(typedState.logs.joinToString("\n")) },
            onFinished = onFinished,
        )
    }
}

private fun String.warn(alert: Boolean): String = if (!alert) {
    this
} else {
    "$this\n⚠️⚠️ No PQC Algorithm ⚠️⚠️"
}
