package com.app.mrds.core.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.mrds.core.error.AppError
import com.app.mrds.core.error.toAppError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Shared MVI ViewModel contract.
 * [onAction] is the only public mutation entry point; all async work runs via [launchGuarded]
 * or [runGuarded] with an explicit [onError] tier.
 */
internal abstract class BaseViewModel<Action : UiAction, State : UiState, Effect : UiEffect>(
    initialState: State,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<State> = _state.asStateFlow()

    protected val currentState: State get() = _state.value

    private val _effect = Channel<Effect>(Channel.BUFFERED)
    val effect: Flow<Effect> = _effect.receiveAsFlow()

    private val _errors = Channel<AppError>(Channel.BUFFERED)
    val errors: Flow<AppError> = _errors.receiveAsFlow()

    abstract fun onAction(action: Action)

    protected fun updateState(reduce: State.() -> State) {
        _state.update { it.reduce() }
    }

    protected fun sendEffect(effect: Effect): Boolean = _effect.trySend(effect).isSuccess

    protected fun emitError(error: AppError): Boolean = _errors.trySend(error).isSuccess

    protected open fun isOfflineForErrors(): Boolean = false

    protected fun launchGuarded(
        onError: (AppError) -> Unit,
        onStart: () -> Unit = {},
        onComplete: () -> Unit = {},
        block: suspend () -> Unit,
    ): Job = viewModelScope.launch {
        runGuarded(onError = onError, onStart = onStart, onComplete = onComplete, block = block)
    }

    protected suspend fun runGuarded(
        onError: (AppError) -> Unit,
        onStart: () -> Unit = {},
        onComplete: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        onStart()
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(e.toAppError(isDeviceOffline = isOfflineForErrors()))
        } finally {
            onComplete()
        }
    }
}
