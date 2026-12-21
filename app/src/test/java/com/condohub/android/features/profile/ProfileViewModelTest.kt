package com.condohub.android.features.profile

import com.condohub.android.domain.Apartment
import com.condohub.android.domain.ApartmentRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.User
import com.condohub.android.domain.UserRole
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ProfileViewModelTest {
    private val user = User(name = "Ana", email = "ana@example.com", phone = "11999999999", role = UserRole.RESIDENT)
    private val apartment = Apartment(number = "1204", building = "Torre A", floor = 12)

    @Test fun loadsApartmentByUserIdAndReportsLoading() = runTest {
        lateinit var model: ProfileViewModel
        model = ProfileViewModel(repository { userId ->
            assertEquals(user.id, userId)
            assertEquals(ProfileState(isLoading = true), model.state.value)
            apartment
        })

        model.loadApartment(user)

        assertEquals(ProfileState(apartment = apartment), model.state.value)
    }

    @Test fun nullUserClearsApartmentWithoutAnotherLookup() = runTest {
        var calls = 0
        val model = ProfileViewModel(repository { calls++; apartment })
        model.loadApartment(user)

        model.loadApartment(null)

        assertEquals(ProfileState(), model.state.value)
        assertEquals(1, calls)
    }

    @Test fun loadFailureClearsStaleApartmentAndSuccessfulRetryClearsError() = runTest {
        var shouldFail = false
        val model = ProfileViewModel(repository {
            if (shouldFail) throw AppError.Network("indisponível")
            apartment
        })
        model.loadApartment(user)
        shouldFail = true

        model.loadApartment(user)

        assertNull(model.state.value.apartment)
        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.error is AppError.Data)
        assertEquals("Erro de dados: Não foi possível carregar os dados do apartamento.", model.state.value.error?.message)

        shouldFail = false
        model.loadApartment(user)
        assertEquals(ProfileState(apartment = apartment), model.state.value)
    }

    private fun repository(load: suspend (UUID) -> Apartment): ApartmentRepository = object : ApartmentRepository {
        override suspend fun getApartment(id: UUID): Apartment = error("Unexpected apartment id lookup: $id")
        override suspend fun getApartmentByUser(userId: UUID): Apartment = load(userId)
        override suspend fun updateApartment(apartment: Apartment): Apartment = error("Unexpected apartment update")
    }
}
