package com.yubico.quickstart.track.info

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import com.yubico.quickstart.helpers.credential.CredentialContainer
import com.yubico.quickstart.helpers.credential.operation.GetInfoOperation
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.quickstart.track.TrackViewModel
import kotlinx.coroutines.launch
import com.yubico.quickstart.logging.YOLOLogger as Log

class InfoTrackViewModel(
    val container: CredentialContainer,
) : TrackViewModel() {

    sealed class State {
        data class InformationRequested(
            val information: GetInfoOperation.Information
        ) : State()

        data class Error(
            val title: String,
            val message: String,
            val logs: List<String>
        ) : State()

        object InProgress : State()
    }

    val state: MutableState<State> = mutableStateOf(State.InProgress)

    override suspend fun execute() {
        viewModelScope.launch {
            clearLogs()
            state.value = State.InProgress
            container.findYubiKeyAndDo(
                GetInfoOperation(
                    success = { info ->
                        state.value = State.InformationRequested(
                            information = info,
                        )
                    },
                    failure = {
                        Log.e(tagForLog, "NO INFO", it)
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
