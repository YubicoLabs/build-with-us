package com.yubico.quickstart.track.inspector

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.yubico.quickstart.helpers.credential.CredentialContainer
import com.yubico.quickstart.helpers.credential.operation.ListCredentialsOperation
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.track.TrackViewModel
import com.yubico.yubikit.fido.webauthn.AuthenticatorAssertionResponse
import com.yubico.yubikit.fido.webauthn.PublicKeyCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.yubico.quickstart.logging.YOLOLogger as Log

class InspectorTrackViewModel(
    val container: CredentialContainer,
) : TrackViewModel() {

    sealed class State {
        object InProgress : State()

        data class CredentialsFound(
            val credentials: List<ListCredentialsOperation.Credential>,
        ) : State()

        data class Error(
            val title: String,
            val message: String,
            val logs: List<String>
        ) : State()
    }

    val state: MutableState<State> = mutableStateOf(State.InProgress)

    override suspend fun execute() {
        viewModelScope.launch(Dispatchers.IO) {
            clearLogs()
            state.value = State.InProgress

            container.findYubiKeyAndDo(
                ListCredentialsOperation(
                    success = { credentials ->
                        state.value = State.CredentialsFound(
                            credentials = credentials
                        )
                    },
                    failure = { th ->
                        Log.e(tagForLog, "Error while getting credentials.", th)
                        state.value = State.Error(
                            "ERROR",
                            message = th.message ?: "$th",
                            logs = Log.logs,
                        )
                    },
                )
            )
        }
    }

    fun clearLogs() {
        Log.logs.clear()

        (state.value as? State.Error)?.let { typedState ->
            state.value = typedState.copy(logs = Log.logs)
        }
    }
}

private fun PublicKeyCredential.guessAlgorithm(): String = when (val typed = response) {
    is AuthenticatorAssertionResponse ->
        typed.signature.guessAlgorithm()

    else -> "0"
}

private fun ByteArray.guessAlgorithm() = when (size) {
    in 70..72 -> "ES256"
    104 -> "P-384"
    128 -> "RS1024"
    256 -> "RS2048"
    else -> "Unknown (signature length: ${size})"
}
