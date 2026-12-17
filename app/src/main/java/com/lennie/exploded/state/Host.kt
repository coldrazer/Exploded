package com.lennie.exploded.state

import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.FailKind
import com.lennie.exploded.data.LoadedModel
import com.lennie.exploded.domain.ColorToken
import kotlinx.coroutines.CoroutineScope

/** What feature controllers may do to the store. Implemented by [ExplodedStore]; single-threaded (main). */
internal interface StoreHost {
    val scope: CoroutineScope
    val current: UiState
    fun update(f: (UiState) -> UiState)
    fun sound(kind: SoundKind, material: ColorToken? = null)
    fun now(): Long
    fun toast(message: String)

    /** Shows an already saved model, resetting per-model state. */
    fun open(model: LoadedModel)
}

/** True when an AI call failed only because there's no network or no proxy, so an offline answer fits. */
internal fun AiResult.Failed.isOffline(): Boolean = kind == FailKind.OFFLINE || kind == FailKind.NOT_CONFIGURED
