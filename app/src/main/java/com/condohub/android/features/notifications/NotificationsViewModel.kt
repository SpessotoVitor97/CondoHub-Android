package com.condohub.android.features.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.condohub.android.domain.AppError
import com.condohub.android.domain.AppNotification
import com.condohub.android.domain.NotificationRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val items: List<AppNotification> = emptyList(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val error: AppError? = null,
)

class NotificationsViewModel(private val repository: NotificationRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(NotificationsUiState())
    val state = mutableState.asStateFlow()

    fun refresh() = load("Não foi possível carregar as notificações") {
        repository.getNotifications()
    }

    fun markAsRead(id: UUID) {
        load("Não foi possível marcar a notificação como lida") {
            repository.markAsRead(id)
            repository.getNotifications()
        }
    }

    fun markAllAsRead() {
        load("Não foi possível marcar as notificações como lidas") {
            repository.markAllAsRead()
            repository.getNotifications()
        }
    }

    private fun load(message: String, block: suspend () -> List<AppNotification>): Job? {
        if (mutableState.value.isLoading) return null
        mutableState.update { it.copy(isLoading = true, error = null) }
        return viewModelScope.launch {
            try {
                val items = block().sortedByDescending { it.date }
                mutableState.update { it.copy(items = items, isLoading = false, hasLoaded = true) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.update { it.copy(error = AppError.Data(message), isLoading = false, hasLoaded = true) }
            }
        }
    }
}
