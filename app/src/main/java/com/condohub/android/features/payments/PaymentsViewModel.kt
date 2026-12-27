package com.condohub.android.features.payments

import com.condohub.android.domain.AppError
import com.condohub.android.domain.Payment
import com.condohub.android.domain.PaymentMethod
import com.condohub.android.domain.PaymentRepository
import com.condohub.android.domain.PaymentStatus
import com.condohub.android.domain.PaymentsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class PaymentFilter { PENDING, OVERDUE, HISTORY }

data class PaymentsUiState(
    val payments: List<Payment> = emptyList(),
    val visiblePayments: List<Payment> = emptyList(),
    val filter: PaymentFilter = PaymentFilter.PENDING,
    val outstandingBalance: Double = 0.0,
    val pendingCount: Int = 0,
    val overdueCount: Int = 0,
    val isLoading: Boolean = true,
    val isProcessing: Boolean = false,
    val loadError: AppError? = null,
    val paymentError: AppError? = null,
    val receipt: Payment? = null,
)

class PaymentsViewModel(
    private val repository: PaymentRepository,
    private val useCase: PaymentsUseCase,
    internal val isDemo: Boolean,
    private val isApiResident: Boolean = false,
) {
    internal val offersSimulatedCheckout = isDemo || isApiResident
    private val mutableState = MutableStateFlow(PaymentsUiState())
    val state = mutableState.asStateFlow()

    suspend fun loadPayments() {
        mutableState.update { it.copy(isLoading = true, loadError = null) }
        try {
            val payments = repository.getPayments()
            mutableState.update { summarize(it, payments) }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableState.update { it.copy(loadError = AppError.Data("Não foi possível carregar os pagamentos.")) }
        } finally {
            mutableState.update { it.copy(isLoading = false) }
        }
    }

    fun selectFilter(filter: PaymentFilter) {
        mutableState.update { summarize(it.copy(filter = filter), it.payments) }
    }

    internal fun canProcessPayment(payment: Payment) = offersSimulatedCheckout && useCase.canProcessPayment(payment)

    internal fun shouldShowPaymentMethods(checkoutRequested: Boolean, payment: Payment) =
        checkoutRequested && canProcessPayment(payment)

    suspend fun processPayment(id: UUID, method: PaymentMethod) {
        val current = state.value
        if (current.isProcessing || current.payments.none { it.id == id && canProcessPayment(it) }) return

        mutableState.update { it.copy(isProcessing = true, paymentError = null) }
        try {
            val payment = repository.processPayment(id, method)
            mutableState.update { state ->
                summarize(state.copy(receipt = payment), state.payments.map { if (it.id == id) payment else it })
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableState.update {
                it.copy(paymentError = error as? AppError.Validation ?: AppError.Data("Não foi possível simular o pagamento."))
            }
        } finally {
            mutableState.update { it.copy(isProcessing = false) }
        }
    }

    fun dismissCheckout() {
        mutableState.update { it.copy(paymentError = null, receipt = null) }
    }

    private fun summarize(state: PaymentsUiState, payments: List<Payment>): PaymentsUiState {
        val pending = useCase.getPendingPayments(payments)
        val overdue = useCase.getOverduePayments(payments)
        val visible = when (state.filter) {
            PaymentFilter.PENDING -> pending
            PaymentFilter.OVERDUE -> overdue
            PaymentFilter.HISTORY -> payments.filter {
                it.status == PaymentStatus.PAID || it.status == PaymentStatus.CANCELLED
            }.sortedByDescending { it.paidDate ?: it.dueDate }
        }
        return state.copy(
            payments = payments,
            visiblePayments = visible,
            outstandingBalance = useCase.getOutstandingBalance(payments),
            pendingCount = pending.size,
            overdueCount = overdue.size,
        )
    }
}
