package com.yubico.quickstart.track.piv

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.yubico.quickstart.helpers.credential.CredentialContainer
import com.yubico.quickstart.helpers.credential.operation.DeletePivKeyOperation
import com.yubico.quickstart.helpers.credential.operation.GeneratePivKeyOperation
import com.yubico.quickstart.helpers.credential.operation.GetPivInfoOperation
import com.yubico.quickstart.track.TrackViewModel
import com.yubico.yubikit.core.Version
import com.yubico.yubikit.core.application.SessionVersionOverride
import kotlinx.coroutines.launch
import com.yubico.quickstart.logging.YOLOLogger as Log

class PivTrackViewModel(
    val container: CredentialContainer,
) : TrackViewModel() {

    sealed class State {
        data class Error(
            val title: String,
            val message: String,
            val logs: List<String>
        ) : State()

        object Select : State()

        data class KeyGenerated(
            val data: String
        ) : State()

        object InProgress : State()

        data class InformationReceived(
            val information: GetPivInfoOperation.Information
        ) : State()
    }

    val state: MutableState<State> = mutableStateOf(State.Select)

    override suspend fun execute() {
        SessionVersionOverride.set(Version(20, 2, 6))

        viewModelScope.launch {
            clearLogs()
            goHome()
        }
    }

    fun goHome() {
        state.value = State.Select
    }

    fun getInformation() {
        viewModelScope.launch {
            state.value = State.InProgress

            container.findYubiKeyAndDo(
                GetPivInfoOperation(
                    success = { piv ->
                        Log.d("PIV", "piv: $piv")

                        state.value = State.InformationReceived(
                            piv
                        )
                    },
                    failure = { th ->
                        state.value = State.Error(
                            "No Piv", th.toString(), Log.logs
                        )
                    },
                )
            )
        }
    }

    fun generateKey() {
        viewModelScope.launch {
            state.value = State.InProgress

            container.findYubiKeyAndDo(
                GeneratePivKeyOperation(
                    success = { piv ->
                        Log.d("PIV", "piv: $piv")

                        state.value = State.KeyGenerated(
                            piv
                        )
                    },
                    failure = { th ->
                        state.value = State.Error(
                            "No Piv Key Generated", th.toString(), Log.logs
                        )
                    },
                )
            )
        }
    }

    fun deleteKey() {
        viewModelScope.launch {
            state.value = State.InProgress

            container.findYubiKeyAndDo(
                DeletePivKeyOperation(
                    success = {
                        state.value = State.Error("DONE", "", emptyList())
                    },
                    failure = {
                        state.value = State.Error("NO DEL", "${it.message}", Log.logs)
                    }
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
