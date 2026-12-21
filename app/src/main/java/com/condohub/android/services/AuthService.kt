package com.condohub.android.services

import com.condohub.android.domain.AppError
import com.condohub.android.domain.User
import com.condohub.android.domain.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AuthState(
    val currentUser: User? = null,
    val isAuthenticated: Boolean = false,
    val isRestoring: Boolean = false,
)

class AuthService(
    private val userRepository: UserRepository,
    initialState: AuthState = AuthState(),
    private val restore: suspend () -> User? = { null },
) {
    private val mutableState = MutableStateFlow(initialState)
    val state = mutableState.asStateFlow()
    private var storedPin: String? = null

    suspend fun signIn(email: String, password: String): User =
        userRepository.signIn(email, password).also { mutableState.value = AuthState(it) }

    suspend fun signUp(name: String, email: String, phone: String, password: String): User =
        userRepository.signUp(name, email, phone, password).also { mutableState.value = AuthState(it) }

    fun completeAuthentication() {
        val current = state.value
        if (current.currentUser != null) mutableState.value = current.copy(isAuthenticated = true)
    }

    suspend fun signOut() {
        userRepository.signOut()
        clearAuthentication()
    }

    internal fun clearAuthentication() {
        mutableState.value = AuthState()
        storedPin = null
    }

    suspend fun restoreAuthentication() {
        if (!state.value.isRestoring) return
        val user = restore()
        if (state.value.isRestoring) mutableState.value = AuthState(user, isAuthenticated = user != null)
    }

    internal fun restoreDemoSession(user: User) {
        storedPin = null
        mutableState.value = AuthState(user, isAuthenticated = true)
    }

    suspend fun setPIN(pin: String) {
        if (pin.length != 4 || !pin.all(Char::isDigit)) throw AppError.Validation("PIN deve ter 4 dígitos")
        val current = state.value
        val updated = current.currentUser?.let { userRepository.setPIN(it, pin) }
        storedPin = pin
        mutableState.value = current.copy(currentUser = updated)
    }

    fun verifyPIN(pin: String) = pin == storedPin
}
