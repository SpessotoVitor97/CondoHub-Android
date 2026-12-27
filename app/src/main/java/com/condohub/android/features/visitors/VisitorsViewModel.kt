package com.condohub.android.features.visitors

import androidx.lifecycle.ViewModel
import com.condohub.android.domain.AppError
import com.condohub.android.domain.Visitor
import com.condohub.android.domain.VisitorRepository
import com.condohub.android.domain.VisitorStatus
import com.condohub.android.domain.VisitorsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.Instant

enum class VisitorTab(val label: String) {
    UPCOMING("Próximos"), HISTORY("Histórico"),
}

data class VisitorsUiState(
    val isLoading: Boolean = true,
    val hasLoadedVisitors: Boolean = false,
    val visitors: List<Visitor> = emptyList(),
    val selectedTab: VisitorTab = VisitorTab.UPCOMING,
    val showingAddVisitor: Boolean = false,
    val createdVisitor: Visitor? = null,
    val selectedVisitor: Visitor? = null,
    val visitorToDelete: Visitor? = null,
    val error: AppError? = null,
) {
    val showingDeleteAlert: Boolean get() = visitorToDelete != null
}

class VisitorsViewModel(
    private val visitorRepository: VisitorRepository,
    private val visitorsUseCase: VisitorsUseCase,
    internal val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(VisitorsUiState())
    val state = mutableState.asStateFlow()

    fun filteredVisitors(state: VisitorsUiState = this.state.value): List<Visitor> =
        when (state.selectedTab) {
            VisitorTab.UPCOMING -> visitorsUseCase.getUpcomingVisitors(state.visitors)
            VisitorTab.HISTORY -> {
                val now = clock.instant()
                state.visitors.filter { it.arrivalDate < now || it.status == VisitorStatus.CANCELLED }
                    .sortedByDescending { it.arrivalDate }
            }
        }

    fun canAddNewVisitor() = visitorsUseCase.canAddNewVisitor(state.value.visitors)

    suspend fun loadVisitors() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        try {
            val visitors = visitorRepository.getVisitors()
            mutableState.update { it.copy(visitors = visitors, hasLoadedVisitors = true) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            mutableState.update { it.copy(error = AppError.Data("Não foi possível carregar os visitantes")) }
        } finally {
            mutableState.update { it.copy(isLoading = false) }
        }
    }

    suspend fun addVisitor(visitor: Visitor): Visitor? {
        clearError()
        val targetVisitors = visitor.apartmentId?.let { id -> state.value.visitors.filter { it.apartmentId == id } }
            ?: state.value.visitors
        if (!visitorsUseCase.canAddNewVisitor(targetVisitors)) {
            showVisitorLimit()
            return null
        }
        if (!canSaveVisitor(visitor.name, visitor.phone, visitor.arrivalDate, clock)) {
            mutableState.update { it.copy(error = AppError.Validation("Confira o nome, telefone e data de chegada")) }
            return null
        }
        return try {
            val created = visitorRepository.createVisitor(visitor)
            mutableState.update { state ->
                state.copy(
                    visitors = listOf(created) + state.visitors,
                    createdVisitor = created.takeIf { state.showingAddVisitor },
                )
            }
            created
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            mutableState.update { it.copy(error = error as? AppError.Validation ?: AppError.Data("Não foi possível criar o convite")) }
            null
        }
    }

    suspend fun cancelVisitor(visitor: Visitor) {
        val current = state.value.visitors.find { it.id == visitor.id } ?: return
        if (!current.canBeCancelled) return
        clearError()
        try {
            visitorRepository.cancelVisitor(visitor.id)
            mutableState.update { state ->
                state.copy(
                    visitors = state.visitors.map {
                        if (it.id == visitor.id) it.copy(status = VisitorStatus.CANCELLED) else it
                    },
                    selectedVisitor = state.selectedVisitor?.takeUnless { it.id == visitor.id },
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            mutableState.update { it.copy(error = error as? AppError.Validation ?: AppError.Data("Não foi possível cancelar o visitante")) }
        }
    }

    fun selectTab(tab: VisitorTab) = mutableState.update { it.copy(selectedTab = tab) }
    fun selectVisitor(visitor: Visitor) = mutableState.update { it.copy(selectedVisitor = visitor, error = null) }
    fun dismissVisitorDetail() = mutableState.update { it.copy(selectedVisitor = null) }
    fun openAddVisitor(requiresApartmentSelection: Boolean = false) {
        if (requiresApartmentSelection || canAddNewVisitor()) {
            mutableState.update { it.copy(showingAddVisitor = true, error = null) }
        } else {
            showVisitorLimit()
        }
    }

    fun dismissAddVisitor() = mutableState.update {
        it.copy(showingAddVisitor = false, createdVisitor = null, error = null)
    }
    fun requestCancelVisitor(visitor: Visitor) = mutableState.update { it.copy(visitorToDelete = visitor) }
    fun dismissCancelAlert() = mutableState.update { it.copy(visitorToDelete = null) }
    fun clearError() = mutableState.update { it.copy(error = null) }

    private fun showVisitorLimit() = mutableState.update {
        it.copy(error = AppError.Validation("Limite de 5 visitantes ativos atingido"))
    }
}

internal val Visitor.canBeCancelled
    get() = status == VisitorStatus.PENDING || status == VisitorStatus.ACTIVE

internal fun canSaveVisitor(name: String, phone: String, arrivalDate: Instant, clock: Clock) =
    name.isNotBlank() && phone.count(Char::isDigit) >= 10 && arrivalDate >= clock.instant()
