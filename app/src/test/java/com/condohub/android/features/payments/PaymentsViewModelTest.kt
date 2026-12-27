package com.condohub.android.features.payments

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockPaymentRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.Payment
import com.condohub.android.domain.PaymentMethod
import com.condohub.android.domain.PaymentRepository
import com.condohub.android.domain.PaymentStatus
import com.condohub.android.domain.PaymentsUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentsViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-06-12T15:00:00Z"), ZoneOffset.UTC)
    private val repository = MockPaymentRepository(DemoSessionStore(clock))
    private fun viewModel(source: PaymentRepository = repository) = PaymentsViewModel(source, PaymentsUseCase(), isDemo = true)

    @Test fun loadsPaymentsAndFiltersByStatusWithOutstandingBalance() = runTest {
        val pastDue = Payment(referenceMonth = "Maio de 2026", amount = 500.0,
            dueDate = clock.instant().minusSeconds(86_400), status = PaymentStatus.OVERDUE)
        val cancelled = pastDue.copy(id = UUID.randomUUID(), status = PaymentStatus.CANCELLED)
        repository.createPayment(pastDue)
        repository.createPayment(cancelled)
        val gate = CompletableDeferred<Unit>()
        val viewModel = viewModel(object : PaymentRepository by repository {
            override suspend fun getPayments() = gate.await().let { repository.getPayments() }
        })
        launch { viewModel.loadPayments() }
        runCurrent()
        assertTrue(viewModel.state.value.isLoading)
        gate.complete(Unit)
        runCurrent()
        val initial = viewModel.state.value
        assertFalse(initial.isLoading)
        assertEquals(initial.payments.filter { it.status == PaymentStatus.PENDING }.sortedBy { it.dueDate }, initial.visiblePayments)
        assertEquals(initial.visiblePayments.size, initial.pendingCount)
        viewModel.selectFilter(PaymentFilter.OVERDUE)
        val overdue = viewModel.state.value.visiblePayments
        assertTrue(overdue.contains(pastDue))
        assertEquals(initial.payments.filter { it.status == PaymentStatus.OVERDUE }.sortedBy { it.dueDate }, overdue)
        assertEquals(overdue.size, initial.overdueCount)
        assertEquals((initial.visiblePayments + overdue).sumOf { it.amount }, initial.outstandingBalance, 0.001)
        viewModel.selectFilter(PaymentFilter.HISTORY)
        assertTrue(viewModel.state.value.visiblePayments.contains(cancelled))
        assertEquals(initial.payments.filter { it.status in listOf(PaymentStatus.PAID, PaymentStatus.CANCELLED) }
            .sortedByDescending { it.paidDate ?: it.dueDate }, viewModel.state.value.visiblePayments)
    }

    @Test fun livePaymentStaysPendingForNonResidents() = runTest {
        val viewModel = PaymentsViewModel(repository, PaymentsUseCase(), isDemo = false)
        viewModel.loadPayments()
        val payment = viewModel.state.value.visiblePayments.first()
        assertFalse(viewModel.canProcessPayment(payment))
        viewModel.processPayment(payment.id, PaymentMethod.PIX)
        assertEquals(payment, viewModel.state.value.visiblePayments.first())
        assertNull(viewModel.state.value.receipt)
    }

    @Test fun residentApiCheckoutCanRetryAfterDeclineAndShowsSimulatedReceipt() = runTest {
        val decline = AppError.Validation("Pagamento simulado recusado.")
        var shouldDecline = true
        val source = object : PaymentRepository by repository {
            override suspend fun processPayment(id: UUID, method: PaymentMethod): Payment {
                if (shouldDecline) throw decline
                return repository.processPayment(id, method)
            }
        }
        val viewModel = PaymentsViewModel(source, PaymentsUseCase(), isDemo = false, isApiResident = true)
        viewModel.loadPayments()
        val payment = viewModel.state.value.visiblePayments.first()
        assertTrue(viewModel.shouldShowPaymentMethods(checkoutRequested = true, payment = payment))
        viewModel.processPayment(payment.id, PaymentMethod.PIX)
        assertSame(decline, viewModel.state.value.paymentError)
        assertNull(viewModel.state.value.receipt)
        assertTrue(payment in viewModel.state.value.visiblePayments)

        shouldDecline = false
        viewModel.processPayment(payment.id, PaymentMethod.PIX)
        assertNull(viewModel.state.value.paymentError)
        assertEquals(PaymentStatus.PAID, viewModel.state.value.receipt?.status)
        assertTrue(payment !in viewModel.state.value.visiblePayments)
    }

    @Test fun acceptedPaymentMovesToHistoryAndProducesReceipt() = runTest {
        val viewModel = viewModel()
        viewModel.loadPayments()
        val before = viewModel.state.value
        val payment = before.visiblePayments.first()
        viewModel.processPayment(payment.id, PaymentMethod.PIX)
        val after = viewModel.state.value
        assertFalse(after.isProcessing)
        assertNull(after.paymentError)
        assertEquals(payment.id, after.receipt?.id)
        assertEquals(PaymentMethod.PIX, after.receipt?.paymentMethod)
        assertEquals(clock.instant(), after.receipt?.paidDate)
        assertEquals(before.outstandingBalance - payment.amount, after.outstandingBalance, 0.001)
        assertFalse(after.visiblePayments.any { it.id == payment.id })
        viewModel.selectFilter(PaymentFilter.HISTORY)
        assertTrue(viewModel.state.value.visiblePayments.any { it.id == payment.id && it.status == PaymentStatus.PAID })
        viewModel.dismissCheckout()
        assertNull(viewModel.state.value.receipt)
    }

    @Test fun restoredCheckoutShowsMethodsOnlyForAnUnpaidPayableInvoice() = runTest {
        val original = viewModel()
        original.loadPayments()
        val pending = original.state.value.visiblePayments.first()
        assertTrue(original.shouldShowPaymentMethods(checkoutRequested = true, payment = pending))
        assertFalse(original.shouldShowPaymentMethods(checkoutRequested = false, payment = pending))
        assertTrue(original.shouldShowPaymentMethods(checkoutRequested = true, payment = pending.copy(status = PaymentStatus.OVERDUE)))
        assertFalse(original.shouldShowPaymentMethods(checkoutRequested = true, payment = pending.copy(status = PaymentStatus.CANCELLED)))
        original.processPayment(pending.id, PaymentMethod.PIX)

        val restored = viewModel()
        restored.loadPayments()
        val paid = restored.state.value.payments.single { it.id == pending.id }
        assertEquals(PaymentStatus.PAID, paid.status)
        assertNull(restored.state.value.receipt)
        assertFalse(restored.shouldShowPaymentMethods(checkoutRequested = true, payment = paid))
    }

    @Test fun rejectedPaymentRemainsPendingAndCanBeRetried() = runTest {
        var reject = true
        val viewModel = viewModel(object : PaymentRepository by repository {
            override suspend fun processPayment(id: UUID, method: PaymentMethod) =
                if (reject) error("payment rejected") else repository.processPayment(id, method)
        })
        viewModel.loadPayments()
        val before = viewModel.state.value
        val payment = before.visiblePayments.first()
        viewModel.processPayment(payment.id, PaymentMethod.BANK_SLIP)
        val after = viewModel.state.value
        assertNotNull(after.paymentError)
        assertNull(after.receipt)
        assertFalse(after.isProcessing)
        assertEquals(before.visiblePayments, after.visiblePayments)
        assertEquals(before.outstandingBalance, after.outstandingBalance, 0.0)
        reject = false
        viewModel.processPayment(payment.id, PaymentMethod.BANK_SLIP)
        assertNull(viewModel.state.value.paymentError)
        assertEquals(PaymentMethod.BANK_SLIP, viewModel.state.value.receipt?.paymentMethod)
    }

    @Test fun loadErrorClearsOnRetryAndEmptyResultsHaveZeroBalance() = runTest {
        var reject = true
        val viewModel = viewModel(object : PaymentRepository by repository {
            override suspend fun getPayments(): List<Payment> = if (reject) error("unavailable") else emptyList()
        })
        viewModel.loadPayments()
        assertNotNull(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        reject = false
        viewModel.loadPayments()
        assertNull(viewModel.state.value.loadError)
        assertEquals(0.0, viewModel.state.value.outstandingBalance, 0.0)
        PaymentFilter.entries.forEach {
            viewModel.selectFilter(it)
            assertTrue(viewModel.state.value.visiblePayments.isEmpty())
        }
    }
}
