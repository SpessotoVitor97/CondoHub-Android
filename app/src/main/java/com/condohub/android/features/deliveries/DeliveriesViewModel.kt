package com.condohub.android.features.deliveries

import androidx.lifecycle.ViewModel
import com.condohub.android.domain.AppError
import com.condohub.android.domain.DeliveriesUseCase
import com.condohub.android.domain.Delivery
import com.condohub.android.domain.DeliveryRepository
import com.condohub.android.domain.DeliveryStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DeliveryTab(val label: String) {
    ACTIVE("Ativas"), HISTORY("Histórico"),
}

data class DeliveriesUiState(
    val isLoading: Boolean = true,
    val deliveries: List<Delivery> = emptyList(),
    val selectedTab: DeliveryTab = DeliveryTab.ACTIVE,
    val selectedDelivery: Delivery? = null,
    val isMarkingPickedUp: Boolean = false,
    val error: AppError? = null,
)

class DeliveriesViewModel(
    private val deliveryRepository: DeliveryRepository,
    private val deliveriesUseCase: DeliveriesUseCase,
    private val canMarkPickup: Boolean,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DeliveriesUiState())
    val state = mutableState.asStateFlow()

    fun filteredDeliveries(state: DeliveriesUiState = this.state.value): List<Delivery> =
        when (state.selectedTab) {
            DeliveryTab.ACTIVE -> deliveriesUseCase.getPendingDeliveries(state.deliveries).sortedByDescending { it.receivedAt }
            DeliveryTab.HISTORY -> state.deliveries.filter { it.status == DeliveryStatus.PICKED_UP }
                .sortedByDescending { it.pickupAt ?: it.receivedAt }
        }

    suspend fun loadDeliveries() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        try {
            val deliveries = deliveryRepository.getDeliveries()
            mutableState.update { it.copy(deliveries = deliveries) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            mutableState.update { it.copy(error = error as? AppError ?: AppError.Data("Não foi possível carregar as encomendas")) }
        } finally {
            mutableState.update { it.copy(isLoading = false) }
        }
    }

    fun canMarkAsPickedUp(delivery: Delivery) = canMarkPickup && delivery.status == DeliveryStatus.READY_FOR_PICKUP

    suspend fun markAsPickedUp(delivery: Delivery) {
        val current = state.value
        if (current.isMarkingPickedUp ||
            current.deliveries.none { it.id == delivery.id && canMarkAsPickedUp(it) }
        ) return
        mutableState.update { it.copy(isMarkingPickedUp = true, error = null) }
        try {
            val pickedUp = deliveryRepository.markAsPickedUp(delivery.id)
            mutableState.update { state ->
                state.copy(
                    deliveries = state.deliveries.map { if (it.id == pickedUp.id) pickedUp else it },
                    selectedDelivery = state.selectedDelivery?.takeUnless { it.id == pickedUp.id },
                )
            }
            loadDeliveries()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            mutableState.update {
                it.copy(error = error as? AppError.Validation ?: AppError.Data("Não foi possível marcar como retirado"))
            }
        } finally {
            mutableState.update { it.copy(isMarkingPickedUp = false) }
        }
    }

    fun selectTab(tab: DeliveryTab) = mutableState.update { it.copy(selectedTab = tab) }
    fun statusMessage(delivery: Delivery) = deliveriesUseCase.getDeliveryStatusMessage(delivery)
    fun selectDelivery(delivery: Delivery) = mutableState.update { it.copy(selectedDelivery = delivery, error = null) }
    fun dismissDeliveryDetail() = mutableState.update { it.copy(selectedDelivery = null) }
    fun clearError() = mutableState.update { it.copy(error = null) }
}
