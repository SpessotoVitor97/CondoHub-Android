package com.condohub.android.features.authentication

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockDataAssets
import com.condohub.android.data.MockUserRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.UserRepository
import com.condohub.android.services.AuthService
import com.condohub.android.services.AuthState
import com.condohub.android.services.DependencyContainer
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class AuthenticationFlowTest {
    private val repository = MockUserRepository(DemoSessionStore(Clock.systemUTC()))
    private val auth = AuthService(repository)
    private val flow = AuthenticationFlow(auth)

    @Test fun successfulSignInOnlyAuthenticatesAfterNotifications() = runTest {
        assertEquals(AuthStep.WELCOME, flow.state.value.step)
        flow.start()
        assertEquals(AuthStep.SIGN_IN, flow.state.value.step)
        flow.signIn("resident@condohub.app", "Demo1234")
        assertEquals(AuthStep.NOTIFICATION_PERMISSION, flow.state.value.step)
        assertFalse(auth.state.value.isAuthenticated)

        var requested = false
        flow.finish {
            assertTrue(flow.state.value.isLoading)
            assertFalse(auth.state.value.isAuthenticated)
            requested = true
            false
        }
        assertTrue(requested)
        assertTrue(auth.state.value.isAuthenticated)
        assertFalse(flow.state.value.isLoading)
    }

    @Test fun rejectedSignInStaysOnFormAndShowsError() = runTest {
        flow.start()
        flow.signIn("", "")
        assertEquals(AuthStep.SIGN_IN, flow.state.value.step)
        assertEquals("Credenciais inválidas. Tente novamente.", flow.state.value.error)
        assertFalse(flow.state.value.isLoading)
        assertEquals(AuthState(), auth.state.value)
    }

    @Test fun validatesSignUpAndShowsRepositoryFailureOnTheForm() = runTest {
        val failingAuth = AuthService(object : UserRepository by repository {
            override suspend fun signUp(name: String, email: String, phone: String, password: String) =
                throw AppError.Network("indisponível")
        })
        val flow = AuthenticationFlow(failingAuth)
        flow.start()
        flow.showSignUp()
        flow.signUp("", "", "", "", "")
        assertEquals("Por favor, digite seu nome.", flow.state.value.error)
        flow.signUp("Ana", "", "", "", "")
        assertEquals("Por favor, digite seu e-mail.", flow.state.value.error)
        flow.signUp("Ana", "ana@example.com", "", "", "")
        assertEquals("Por favor, digite seu telefone.", flow.state.value.error)
        flow.signUp("Ana", "ana@example.com", "11999999999", "demo", "demo")
        assertEquals("A senha deve ter pelo menos 6 caracteres.", flow.state.value.error)
        flow.signUp("Ana", "ana@example.com", "11999999999", "demo123", "demo321")
        assertEquals("As senhas não coincidem.", flow.state.value.error)
        flow.signUp("Ana", "ana@example.com", "11999999999", "demo123", "demo123")
        assertEquals(AuthStep.SIGN_UP, flow.state.value.step)
        assertEquals("Erro ao criar conta. Tente novamente.", flow.state.value.error)
        assertFalse(flow.state.value.isLoading)
        assertEquals(AuthState(), failingAuth.state.value)

        flow.showSignIn()
        assertEquals(AuthenticationState(AuthStep.SIGN_IN), flow.state.value)
    }

    @Test fun signUpRequiresApartmentCodeAndMatchingPinBeforeBiometrics() = runTest {
        reachPinEntry()
        flow.createPin("1234", "4321")
        assertEquals(AuthStep.CREATE_PIN, flow.state.value.step)
        assertEquals("Os PINs não coincidem", flow.state.value.error)
        assertFalse(auth.verifyPIN("1234"))

        flow.createPin("111", "111")
        assertEquals(AuthStep.CREATE_PIN, flow.state.value.step)
        assertEquals("Não foi possível criar o PIN. Tente novamente.", flow.state.value.error)
        assertFalse(auth.verifyPIN("111"))

        flow.createPin("1234", "1234")
        assertEquals(AuthenticationState(AuthStep.BIOMETRIC_SETUP), flow.state.value)
        assertTrue(auth.verifyPIN("1234"))
        assertFalse(auth.state.value.isAuthenticated)
        flow.configureBiometrics { false }
        assertEquals(AuthStep.BIOMETRIC_SETUP, flow.state.value.step)
        assertNotNull(flow.state.value.error)
        flow.skipBiometrics()
        assertEquals(AuthenticationState(AuthStep.NOTIFICATION_PERMISSION), flow.state.value)
        flow.finish()
        assertTrue(auth.state.value.isAuthenticated)

        auth.signOut()
        assertEquals(AuthState(), auth.state.value)
        assertFalse(auth.verifyPIN("1234"))
    }

    @Test fun acceptsBiometricsAndStillCompletesIfNotificationRequestFails() = runTest {
        reachPinEntry()
        flow.createPin("1234", "1234")
        flow.configureBiometrics { true }
        assertEquals(AuthenticationState(AuthStep.NOTIFICATION_PERMISSION), flow.state.value)
        flow.finish { throw AppError.Network("indisponível") }
        assertTrue(auth.state.value.isAuthenticated)
    }

    @Test fun resetRestoresDemoUserAndApartmentAndClearsPin() = runTest {
        val dependencies = DependencyContainer(MockDataAssets { error("Unexpected asset lookup: $it") })
        val auth = dependencies.authService
        val original = dependencies.demoSessionStore.state.value
        auth.signUp("Ana", "ana@example.com", "11999999999", "demo123")
        auth.setPIN("1234")
        dependencies.apartmentRepository.updateApartment(original.apartment.copy(number = "100"))

        dependencies.resetDemoSession()

        assertEquals(AuthState(original.currentUser, isAuthenticated = true), auth.state.value)
        val apartment = dependencies.apartmentRepository.getApartmentByUser(original.currentUser.id)
        assertEquals(dependencies.demoSessionStore.state.value.apartment, apartment)
        assertEquals(original.apartment.number, apartment.number)
        assertFalse(auth.verifyPIN("1234"))
    }

    private suspend fun reachPinEntry() {
        flow.start()
        flow.showSignUp()
        flow.signUp("Ana", "ana@example.com", "11999999999", "demo123", "demo123")
        assertEquals(AuthStep.APARTMENT_IDENTIFICATION, flow.state.value.step)
        assertFalse(auth.state.value.isAuthenticated)

        flow.identifyApartment("", "1204")
        assertEquals(AuthStep.APARTMENT_IDENTIFICATION, flow.state.value.step)
        flow.identifyApartment("Torre A", "1204")
        assertEquals(AuthStep.PHONE_VERIFICATION, flow.state.value.step)

        flow.verifyPhone("123")
        flow.verifyPhone("12345x")
        assertEquals(AuthStep.PHONE_VERIFICATION, flow.state.value.step)
        flow.verifyPhone("123456")
        assertEquals(AuthStep.CREATE_PIN, flow.state.value.step)
    }
}
