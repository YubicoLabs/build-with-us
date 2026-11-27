package com.yubico.quickstart.track

import androidx.lifecycle.ViewModel

abstract class TrackViewModel : ViewModel() {
    abstract suspend fun execute()
}
