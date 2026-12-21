package com.condohub.android.features.authentication

import com.condohub.android.services.AuthService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class AuthStep {
    WELCOME, SIGN_IN, NOTIFICATION_PERMISSION,
}

internal data class AuthenticationState(
    val step: AuthStep = AuthStep.WELCOME,
    val isLoading: Boolean = false,
    val error: String? = null,
)

internal class AuthenticationFlow(private val authService: AuthService) {
    private val mutableState = MutableStateFlow(AuthenticationState())
    val state = mutableState.asStateFlow()

    fun start() = move(AuthStep.WELCOME, AuthStep.SIGN_IN)

    suspend fun signIn(email: String, password: String) = submit(
        AuthStep.SIGN_IN, AuthStep.NOTIFICATION_PERMISSION, "Credenciais inválidas. Tente novamente.",
    ) { authService.signIn(email, password) }

    suspend fun finish(requestPermission: (suspend () -> Boolean)? = null) {
        if (!canSubmit(AuthStep.NOTIFICATION_PERMISSION)) return
        mutableState.value = AuthenticationState(AuthStep.NOTIFICATION_PERMISSION, isLoading = true)
        try {
            requestPermission?.invoke()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Notification permission is optional.
        } finally {
            mutableState.value = AuthenticationState(AuthStep.NOTIFICATION_PERMISSION)
        }
        authService.completeAuthentication()
    }

    private fun canSubmit(step: AuthStep) = state.value.step == step && !state.value.isLoading

    private fun move(from: AuthStep, to: AuthStep) {
        if (canSubmit(from)) mutableState.value = AuthenticationState(to)
    }

    private suspend fun submit(from: AuthStep, to: AuthStep, error: String, action: suspend () -> Unit) {
        if (!canSubmit(from)) return
        mutableState.value = AuthenticationState(from, isLoading = true)
        try {
            action()
            mutableState.value = AuthenticationState(to)
        } catch (cancelled: CancellationException) {
            mutableState.value = AuthenticationState(from)
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = AuthenticationState(from, error = error)
        }
    }
}
