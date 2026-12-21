package com.condohub.android.features.authentication

import com.condohub.android.domain.AppError
import com.condohub.android.services.AuthService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class AuthStep {
    WELCOME, SIGN_IN, SIGN_UP, APARTMENT_IDENTIFICATION, PHONE_VERIFICATION, CREATE_PIN,
    BIOMETRIC_SETUP, NOTIFICATION_PERMISSION,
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
    fun showSignUp() = move(AuthStep.SIGN_IN, AuthStep.SIGN_UP)
    fun showSignIn() = move(AuthStep.SIGN_UP, AuthStep.SIGN_IN)

    suspend fun signIn(email: String, password: String) = submit(
        AuthStep.SIGN_IN, AuthStep.NOTIFICATION_PERMISSION, "Credenciais inválidas. Tente novamente.",
    ) { authService.signIn(email, password) }

    suspend fun signUp(name: String, email: String, phone: String, password: String, confirmation: String) {
        if (!canSubmit(AuthStep.SIGN_UP)) return
        val error = when {
            name.isBlank() -> "Por favor, digite seu nome."
            email.isBlank() -> "Por favor, digite seu e-mail."
            phone.isBlank() -> "Por favor, digite seu telefone."
            password.length < 6 -> "A senha deve ter pelo menos 6 caracteres."
            password != confirmation -> "As senhas não coincidem."
            else -> null
        }
        if (error != null) {
            mutableState.value = state.value.copy(error = error)
            return
        }
        submit(AuthStep.SIGN_UP, AuthStep.APARTMENT_IDENTIFICATION, "Erro ao criar conta. Tente novamente.") {
            authService.signUp(name, email, phone, password)
        }
    }

    suspend fun identifyApartment(building: String, number: String) {
        if (building.isBlank() || number.isBlank()) return
        submit(AuthStep.APARTMENT_IDENTIFICATION, AuthStep.PHONE_VERIFICATION, "Não foi possível identificar seu apartamento.") {
            delay(1_000)
        }
    }

    suspend fun verifyPhone(code: String) {
        if (code.length != 6 || !code.all(Char::isDigit)) return
        submit(AuthStep.PHONE_VERIFICATION, AuthStep.CREATE_PIN, "Não foi possível verificar seu telefone.") {
            delay(1_000)
        }
    }

    suspend fun createPin(pin: String, confirmation: String) {
        if (!canSubmit(AuthStep.CREATE_PIN)) return
        if (pin != confirmation) {
            mutableState.value = state.value.copy(error = "Os PINs não coincidem")
            return
        }
        submit(AuthStep.CREATE_PIN, AuthStep.BIOMETRIC_SETUP, "Não foi possível criar o PIN. Tente novamente.") {
            authService.setPIN(pin)
        }
    }

    fun clearPinError() {
        if (canSubmit(AuthStep.CREATE_PIN)) mutableState.value = state.value.copy(error = null)
    }

    suspend fun configureBiometrics(authenticate: suspend () -> Boolean) = submit(
        AuthStep.BIOMETRIC_SETUP, AuthStep.NOTIFICATION_PERMISSION,
        "Não foi possível configurar a biometria. Tente novamente nas configurações.",
    ) { check(authenticate()) }

    fun skipBiometrics() = move(AuthStep.BIOMETRIC_SETUP, AuthStep.NOTIFICATION_PERMISSION)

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
        } catch (unavailable: AppError.Unavailable) {
            mutableState.value = AuthenticationState(from, error = unavailable.message)
        } catch (_: Exception) {
            mutableState.value = AuthenticationState(from, error = error)
        }
    }
}
