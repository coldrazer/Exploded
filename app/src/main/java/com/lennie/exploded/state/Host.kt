package com.lennie.exploded.state

import android.util.Log
import com.lennie.exploded.data.AiResult
import com.lennie.exploded.data.FailKind
import com.lennie.exploded.data.LoadedModel
import com.lennie.exploded.domain.ColorToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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

/** Launches [block]. When storage fails inside it, [onFailure] takes down the progress state it would leave behind. */
internal fun CoroutineScope.launchOrRecover(onFailure: () -> Unit, block: suspend CoroutineScope.() -> Unit): Job =
    launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // SQLiteException and friends, for example a full disk or a damaged row.
            Log.e("EXPLODED/state", "storage failed", e)
            onFailure()
        }
    }

/** True when an AI call failed only because there's no network or no proxy, so an offline answer fits. */
internal fun AiResult.Failed.isOffline(): Boolean = kind == FailKind.OFFLINE || kind == FailKind.NOT_CONFIGURED
