package com.condohub.android.features.authentication

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockDataAssets
import com.condohub.android.data.MockUserRepository
import com.condohub.android.domain.AppError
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

    @Test fun signInStillCompletesIfNotificationRequestFails() = runTest {
        flow.start()
        flow.signIn("resident@condohub.app", "Demo1234")
        assertEquals(AuthenticationState(AuthStep.NOTIFICATION_PERMISSION), flow.state.value)
        flow.finish { throw AppError.Network("indisponível") }
        assertTrue(auth.state.value.isAuthenticated)
    }

    @Test fun resetRestoresDemoUserAndApartmentAndClearsPin() = runTest {
        val dependencies = DependencyContainer(MockDataAssets { error("Unexpected asset lookup: $it") })
        val auth = dependencies.authService
        val original = dependencies.demoSessionStore.state.value
        auth.signIn("resident@condohub.app", "Demo1234")
        auth.setPIN("1234")
        dependencies.apartmentRepository.updateApartment(original.apartment.copy(number = "100"))

        dependencies.resetDemoSession()

        assertEquals(AuthState(original.currentUser, isAuthenticated = true), auth.state.value)
        val apartment = dependencies.apartmentRepository.getApartmentByUser(original.currentUser.id)
        assertEquals(dependencies.demoSessionStore.state.value.apartment, apartment)
        assertEquals(original.apartment.number, apartment.number)
        assertFalse(auth.verifyPIN("1234"))
    }
}
