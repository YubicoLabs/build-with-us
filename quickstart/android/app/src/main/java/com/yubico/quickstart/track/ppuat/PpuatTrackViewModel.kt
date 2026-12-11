package com.yubico.quickstart.track.ppuat

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.yubico.quickstart.helpers.DOMAIN
import com.yubico.quickstart.helpers.SecureStorage
import com.yubico.quickstart.helpers.credential.CredentialContainer
import com.yubico.quickstart.helpers.credential.operation.GetUvTokenOperation
import com.yubico.quickstart.helpers.credential.operation.GetWithUvOperation
import com.yubico.quickstart.track.TrackViewModel
import kotlinx.coroutines.launch
import com.yubico.quickstart.logging.YOLOLogger as Log

class PpuatTrackViewModel(
    val context: Context,
    val container: CredentialContainer,
) : TrackViewModel() {

    sealed class State {
        data class Error(
            val title: String,
            val message: String,
            val logs: List<String>
        ) : State()

        object WaitingForApp : State()

        object WaitingForUser : State()

        object NoTokenPresent : State()

        data class TokenBlobsPresent(
            val blobs: List<SecureStorage.Blob>
        ) : State()

        class ListCredentialsWithToken(
            val serial: String,
            val token: ByteArray,
            val credentials: List<String>,
        ) : State()
    }

    val state: MutableState<State> = mutableStateOf(State.WaitingForApp)
    private val secureStorage: SecureStorage = SecureStorage()

    override suspend fun execute() {
        viewModelScope.launch {
            clearLogs()
            state.value = State.WaitingForApp

            reset()
        }
    }

    private fun reset() {
        val tokens = secureStorage.retrieveAll(context)
        state.value = if (tokens.isNotEmpty()) {
            State.TokenBlobsPresent(
                tokens
            )
        } else {
            State.NoTokenPresent
        }
    }

    fun createToken() {
        viewModelScope.launch {
            state.value = State.WaitingForUser

            container.findYubiKeyAndDo(
                GetUvTokenOperation(
                    rpId = DOMAIN,
                    failure = { th ->
                        state.value = State.Error(
                            "Error",
                            "Couldn't get session.\nReason: $th",
                            Log.logs
                        )
                    },
                    success = { serial, name, token ->
                        secureStorage.store(
                            context = context,
                            serial = serial.toHexString(),
                            name = name,
                            token = token
                        )

                        reset()
                    },
                )
            )
        }
    }

    fun showCredentials(
        blob: SecureStorage.Blob
    ) {
        viewModelScope.launch {
            state.value = State.WaitingForUser

            container.findYubiKeyAndDo(
                GetWithUvOperation(
                    blob.token,
                    success = { credentials ->
                        try {
                            state.value = State.ListCredentialsWithToken(
                                serial = blob.name,
                                token = blob.token,
                                credentials = credentials.map {
                                    """
                                ${it.user.getOrDefault("name", null) ?: "{No Name}"}
                                ${(it.credentialId["id"] as? ByteArray)?.toHexString() ?: "{No Id}"}
                            """.trimIndent()
                                }
                            )
                        } catch (th: Throwable) {
                            state.value = State.Error(
                                "Credential listing failed",
                                "Failed to list credentials using the token.\n\nReason: ${th.message ?: th}",
                                Log.logs
                            )
                        }
                    },
                    failure = {
                        state.value = State.Error(
                            "No UV token credentials",
                            "Caught this exception:\n\n$it",
                            Log.logs
                        )
                    }
                )
            )
        }
    }

    fun deleteToken(serial: String) {
        viewModelScope.launch {
            state.value = State.WaitingForApp

            try {
                secureStorage.delete(
                    context,
                    serial
                )

                state.value = State.Error(
                    "Deleted",
                    "",
                    emptyList()
                )
            } catch (th: Throwable) {
                Log.e("DELNO", "Couldn't delete secure file.", th)
                state.value = State.Error(
                    "Couldn't delete",
                    serial,
                    Log.logs,
                )
            }
        }
    }

    private fun clearLogs() {
        Log.logs.clear()

        (state.value as? State.Error)?.let { typedState ->
            state.value = typedState.copy(logs = Log.logs)
        }
    }
}
