package com.yubico.quickstart.helpers.credential.operation

import com.yubico.yubikit.core.YubiKeyDevice

interface Pinless

sealed class Operation(
    open val failure: (Throwable) -> Unit,
) {
    abstract operator fun invoke(
        device: YubiKeyDevice,
        pin: String?,
    )
}
