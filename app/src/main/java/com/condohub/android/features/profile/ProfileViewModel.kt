package com.condohub.android.features.profile

import com.condohub.android.domain.Apartment
import com.condohub.android.domain.ApartmentRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ProfileState(
    val apartment: Apartment? = null,
    val isLoading: Boolean = false,
    val error: AppError? = null,
)

class ProfileViewModel(private val apartmentRepository: ApartmentRepository) {
    private val mutableState = MutableStateFlow(ProfileState())
    val state = mutableState.asStateFlow()

    suspend fun loadApartment(user: User?) {
        if (user == null) {
            mutableState.value = ProfileState()
            return
        }

        mutableState.value = ProfileState(isLoading = true)
        try {
            mutableState.value = ProfileState(apartment = apartmentRepository.getApartmentByUser(user.id))
        } catch (cancelled: CancellationException) {
            mutableState.value = ProfileState()
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = ProfileState(error = AppError.Data("Não foi possível carregar os dados do apartamento."))
        }
    }
}
