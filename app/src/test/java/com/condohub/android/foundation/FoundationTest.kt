package com.condohub.android.foundation

import com.condohub.android.data.*
import com.condohub.android.domain.*
import com.condohub.android.services.*
import com.condohub.android.util.DemoDateParser
import com.condohub.android.util.Formatter
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

private val now = Instant.parse("2026-09-10T12:00:00Z")
private val clock = Clock.fixed(now, ZoneOffset.UTC)
private fun assets() = MockDataAssets { File("src/main/assets", it).readText() }

class AuthServiceTest {
    private fun service() = AuthService(MockUserRepository(DemoSessionStore(clock)))

    @Test fun signInWaitsForOnboarding() = runTest {
        val auth = service()
        val user = auth.signIn("resident@condohub.app", "Demo1234")
        assertEquals(user, auth.state.value.currentUser)
        assertFalse(auth.state.value.isAuthenticated)
        auth.completeAuthentication()
        assertTrue(auth.state.value.isAuthenticated)
    }

    @Test fun signUpWaitsForOnboarding() = runTest {
        val auth = service()
        val user = auth.signUp("Ana", "ana@example.com", "11999999999", "demo")
        assertEquals(user, auth.state.value.currentUser)
        assertFalse(auth.state.value.isAuthenticated)
        auth.completeAuthentication()
        assertTrue(auth.state.value.isAuthenticated)
    }

    @Test fun completionRequiresValidCredentials() = runTest {
        val auth = service()
        assertTrue(runCatching { auth.signIn("resident@condohub.app", "wrong") }.exceptionOrNull() is AppError.Authentication)
        auth.completeAuthentication()
        assertEquals(AuthState(), auth.state.value)
    }

    @Test fun signOutClosesSessionAndClearsPin() = runTest {
        val auth = service()
        auth.signIn("resident@condohub.app", "Demo1234")
        auth.completeAuthentication()
        auth.setPIN("1234")
        assertTrue(auth.verifyPIN("1234"))
        auth.signOut()
        assertEquals(AuthState(), auth.state.value)
        assertFalse(auth.verifyPIN("1234"))
    }
}

class DemoDateParserTest {
    @Test fun parsesDateWithoutCurrentDateAndIsoOffset() {
        assertEquals(Instant.parse("2026-09-10T00:00:00Z"), DemoDateParser.parse("2026-09-10", ZoneOffset.UTC))
        assertEquals(now, DemoDateParser.parse("2026-09-10T09:00:00-03:00"))
    }

    @Test fun reservationDtoUsesClockTime() {
        val dto = ReservationDTO("8464f8d9-94cf-46b9-b49d-4d45bcf33ea8", "Pool",
            "2026-09-10T09:30:00", "2026-09-10T10:30:00", "confirmed", 2, "Ana")
        assertEquals("09:30", dto.toModel().startTime)
        assertEquals("10:30", dto.toModel().endTime)
    }

    @Test fun rejectsInvalidDates() {
        assertNull(DemoDateParser.parse("2026-02-30"))
        assertThrows(IllegalArgumentException::class.java) { DemoDateParser.parseRequired("bad") }
    }

    @Test fun allSixBundledFixturesDecode() {
        val data = assets()
        assertTrue(listOf(data.users(), data.visitors(), data.deliveries(), data.maintenance(),
            data.payments(), data.reservations()).all { it.isNotEmpty() })
    }
}

class FormatterTest {
    private val formatter = Formatter(clock)

    @Test fun relativeDatesNeverShowNegativeCounts() {
        assertEquals("Hoje", formatter.formatRelativeDate(now))
        assertEquals("Ontem", formatter.formatRelativeDate(now.minusSeconds(86_400)))
        assertEquals("Amanhã", formatter.formatRelativeDate(now.plusSeconds(86_400)))
        assertEquals("Há 3 dias", formatter.formatRelativeDate(now.minusSeconds(259_200)))
        val future = now.plusSeconds(259_200)
        assertEquals(formatter.formatDate(future), formatter.formatRelativeDate(future))
    }

    @Test fun formatsBrazilianCurrencyAndPhone() {
        assertEquals("R$ 1.248,50", formatter.formatCurrency(1248.50).replace('\u00a0', ' '))
        assertEquals("(11) 98765-4321", formatter.formatPhone("11987654321"))
        assertEquals("(11) 3456-7890", formatter.formatPhone("1134567890"))
        assertEquals("123", formatter.formatPhone("123"))
    }
}

class DemoSessionStoreTest {
    private val dependencies = DependencyContainer(assets(), clock)

    @Test fun seedIsCoherentAndResetRestoresBaseline() = runTest {
        val initial = dependencies.demoSessionStore.state.value
        assertEquals(initial.apartment.id, initial.currentUser.apartmentId)
        assertNotNull(initial.apartment.householdMembers)
        dependencies.authService.signOut()
        dependencies.resetDemoSession()
        assertTrue(dependencies.authService.state.value.isAuthenticated)
        assertEquals(initial.currentUser, dependencies.userRepository.getCurrentUser())
        assertEquals(1248.50, dependencies.paymentRepository.getOutstandingBalance(), 0.0)
    }

    @Test fun homeReadsSeedOnFirstRequest() = runTest {
        assertTrue(dependencies.visitorRepository.getUpcomingVisitors().isNotEmpty())
        assertTrue(dependencies.deliveryRepository.getDeliveries().isNotEmpty())
        assertTrue(dependencies.announcementRepository.getAnnouncements().isNotEmpty())
        assertTrue(dependencies.notificationRepository.getUnreadCount() > 0)
    }

    @Test fun visitorCodeAndCancellationSurviveReads() = runTest {
        val repository = dependencies.visitorRepository
        val created = repository.createVisitor(repository.getVisitors().first().copy(id = java.util.UUID.randomUUID(), accessCode = ""))
        assertTrue(created.accessCode.matches(Regex("[A-Z0-9]{6}")))
        assertEquals(created, repository.getVisitor(created.id))
        repository.cancelVisitor(created.id)
        assertEquals(VisitorStatus.CANCELLED, repository.getVisitor(created.id).status)
        assertTrue(repository.getVisitorHistory().any { it.id == created.id })
    }

    @Test fun seededOverlapBlocksUntilCancelled() = runTest {
        val repository = dependencies.reservationRepository
        val seeded = repository.getUpcomingReservations().single()
        assertFalse(repository.checkAvailability(seeded.area, seeded.date, "18:30", "19:30"))
        assertTrue(repository.checkAvailability(seeded.area, seeded.date, "18:30", "19:00"))
        repository.cancelReservation(seeded.id)
        assertTrue(repository.checkAvailability(seeded.area, seeded.date, "19:00", "19:30"))
    }

    @Test fun deliveryPaymentAndMaintenanceMutationsPersistInSession() = runTest {
        val delivery = dependencies.deliveryRepository
        val deliveryId = delivery.getDeliveries().first().id
        delivery.markAsPickedUp(deliveryId)
        assertEquals(DeliveryStatus.PICKED_UP, delivery.getDelivery(deliveryId).status)

        val payment = dependencies.paymentRepository
        val paymentId = payment.getPayments().first().id
        payment.processPayment(paymentId, PaymentMethod.PIX)
        assertEquals(PaymentStatus.PAID, payment.getPayment(paymentId).status)
        assertEquals(0.0, payment.getOutstandingBalance(), 0.0)

        val maintenance = dependencies.maintenanceRepository
        val request = maintenance.getActiveRequests().first()
        maintenance.cancelMaintenanceRequest(request.id)
        assertEquals(MaintenanceStatus.CANCELLED, maintenance.getMaintenanceRequest(request.id).status)
        assertFalse(maintenance.getActiveRequests().any { it.id == request.id })
    }
}

private fun reservation(start: String, end: String, status: ReservationStatus = ReservationStatus.CONFIRMED) =
    Reservation(area = ReservationArea.POOL, date = now, startTime = start, endTime = end, status = status,
        reservationCode = "", fee = 0.0)

class ReservationScheduleTest {
    private val repository = MockReservationRepository(DemoSessionStore(clock))

    @Test fun availabilityRejectsAlreadyStartedSlot() = runTest {
        assertFalse(repository.checkAvailability(ReservationArea.POOL, now, "11:30", "12:30"))
        assertTrue(repository.checkAvailability(ReservationArea.POOL, now, "12:30", "13:00"))
        assertFalse(repository.checkAvailability(ReservationArea.POOL, now, "12:60", "13:00"))
    }

    @Test fun creationRejectsPastAndAcceptsFutureToday() = runTest {
        assertTrue(runCatching { repository.createReservation(reservation("11:30", "12:30")) }.exceptionOrNull() is AppError.Validation)
        val created = repository.createReservation(reservation("13:00", "13:30"))
        assertEquals(created, repository.getReservation(created.id))
        assertTrue(created.reservationCode.startsWith("RES20260910"))
    }

    @Test fun homeAndListAgreeOnUpcomingReservations() = runTest {
        val created = repository.createReservation(reservation("13:00", "13:30"))
        val upcoming = ReservationsUseCase(clock).getUpcomingReservations(repository.getReservations())
        assertEquals(upcoming, repository.getUpcomingReservations())
        assertEquals(created.id, HomeUseCase(clock).getUpcomingItems(emptyList(), upcoming, emptyList()).first().id)
    }

    @Test fun reservationRemainsUpcomingUntilEnd() {
        val ongoing = reservation("11:30", "12:30")
        assertTrue(ongoing.isUpcoming(now, clock.zone))
        assertFalse(ongoing.isUpcoming(now.plusSeconds(1800), clock.zone))
        assertFalse(ongoing.copy(status = ReservationStatus.CANCELLED).isUpcoming(now, clock.zone))
    }
}

class HomeUseCaseTest {
    private val useCase = HomeUseCase(clock)
    private val seed = DemoSessionStore(clock).state.value

    @Test fun greeting() {
        assertEquals("Olá", useCase.getGreeting(null))
        assertEquals("Boa tarde, Vitor", useCase.getGreeting(seed.currentUser))
    }
    @Test fun outstandingBalance() = assertEquals(1248.50, useCase.getOutstandingBalance(seed.payments), 0.0)
    @Test fun activeMaintenanceCount() = assertEquals(2, useCase.getActiveMaintenanceCount(seed.maintenanceRequests))
    @Test fun unreadNotificationCount() = assertEquals(4, useCase.getUnreadNotificationCount(seed.notifications))
}

class VisitorsUseCaseTest {
    private val useCase = VisitorsUseCase(clock)
    private val future = DemoSessionStore(clock).state.value.visitors.first()
    private val active = future.copy(arrivalDate = now.minusSeconds(60), expirationDate = now.plusSeconds(60), status = VisitorStatus.ACTIVE)

    @Test fun upcomingVisitors() = assertEquals(listOf(future), useCase.getUpcomingVisitors(listOf(active, future, future.copy(status = VisitorStatus.CANCELLED))))
    @Test fun activeVisitors() = assertEquals(listOf(active), useCase.getActiveVisitors(listOf(future, active)))
    @Test fun statusMessage() = assertEquals("Visitante ativo no condomínio", useCase.getVisitorStatusMessage(active))
    @Test fun maximumActiveVisitors() {
        assertTrue(useCase.canAddNewVisitor(List(4) { active }))
        assertFalse(useCase.canAddNewVisitor(List(5) { active }))
    }
}

class DeliveriesUseCaseTest {
    private val useCase = DeliveriesUseCase(clock.zone)
    private val deliveries = DemoSessionStore(clock).state.value.deliveries

    @Test fun pendingDeliveries() = assertEquals(listOf(deliveries.first()), useCase.getPendingDeliveries(deliveries))
    @Test fun deliveriesByDate() = assertEquals(listOf(deliveries.first()), useCase.getDeliveriesByDate(deliveries, now))
    @Test fun statusMessage() = assertEquals("Pronto para retirada", useCase.getDeliveryStatusMessage(deliveries.first()))
}

class MaintenanceUseCaseTest {
    private val useCase = MaintenanceUseCase()
    private val requests = DemoSessionStore(clock).state.value.maintenanceRequests

    @Test fun activeRequests() = assertEquals(requests.reversed(), useCase.getActiveRequests(requests + requests.first().copy(status = MaintenanceStatus.COMPLETED)))
    @Test fun urgentRequests() = assertEquals(listOf(requests.first()), useCase.getUrgentRequests(requests))
    @Test fun statusMessage() = assertEquals("Agendado", useCase.getMaintenanceStatusMessage(requests.first()))
    @Test fun limitsNewRequests() {
        assertTrue(useCase.canCreateNewRequest(requests))
        assertFalse(useCase.canCreateNewRequest(requests + requests.first()))
    }
}

class PaymentsUseCaseTest {
    private val useCase = PaymentsUseCase()
    private val pending = DemoSessionStore(clock).state.value.payments.first()
    private val overdue = pending.copy(status = PaymentStatus.OVERDUE)
    private val paid = pending.copy(status = PaymentStatus.PAID)
    private val payments = listOf(pending, overdue, paid)

    @Test fun outstandingBalance() = assertEquals(2497.0, useCase.getOutstandingBalance(payments), 0.0)
    @Test fun pendingPayments() = assertEquals(listOf(pending), useCase.getPendingPayments(payments))
    @Test fun overduePayments() = assertEquals(listOf(overdue), useCase.getOverduePayments(payments))
    @Test fun statusMessage() = assertEquals("Pagamento atrasado", useCase.getPaymentStatusMessage(overdue))
    @Test fun onlyPendingAndOverdueCanBeProcessed() {
        assertTrue(useCase.canProcessPayment(pending))
        assertTrue(useCase.canProcessPayment(overdue))
        assertFalse(useCase.canProcessPayment(paid))
    }
}

class ReservationsUseCaseTest {
    private val useCase = ReservationsUseCase(clock)

    @Test fun upcomingAndHistory() {
        val upcoming = reservation("12:30", "13:00")
        val cancelled = upcoming.copy(status = ReservationStatus.CANCELLED)
        assertEquals(listOf(upcoming), useCase.getUpcomingReservations(listOf(upcoming, cancelled)))
        assertEquals(listOf(cancelled), useCase.getReservationHistory(listOf(upcoming, cancelled)))
    }
    @Test fun availableTimeSlots() {
        val slots = useCase.getAvailableTimeSlots(ReservationArea.POOL)
        assertEquals(32, slots.size)
        assertEquals("06:00", slots.first())
        assertEquals("21:30", slots.last())
    }
    @Test fun availabilityRespectsOpeningHours() {
        assertTrue(useCase.isTimeSlotAvailable(ReservationArea.POOL, "06:00"))
        assertFalse(useCase.isTimeSlotAvailable(ReservationArea.POOL, "22:00"))
    }
    @Test fun statusMessage() = assertEquals("Reserva confirmada", useCase.getReservationStatusMessage(reservation("12:30", "13:00")))
}
