package com.condohub.android.features

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockMaintenanceRepository
import com.condohub.android.data.MockReservationRepository
import com.condohub.android.domain.*
import com.condohub.android.features.maintenance.MaintenanceViewModel
import com.condohub.android.features.reservations.ReservationsViewModel
import com.condohub.android.features.reservations.resultTitle
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private val clock = Clock.fixed(Instant.parse("2026-09-10T12:00:00Z"), ZoneOffset.UTC)

class ReservationsViewModelTest {
    @Test fun bookingResultOnlyShowsConfirmedForConfirmedStatus() {
        assertEquals("Reserva pendente", ReservationStatus.PENDING.resultTitle())
        assertEquals("Reserva confirmada", ReservationStatus.CONFIRMED.resultTitle())
    }

    private val model = ReservationsViewModel(
        MockReservationRepository(DemoSessionStore(clock)), ReservationsUseCase(clock), clock,
    )

    @Test fun seededConflictRejectsOverlappingSlotsButAllowsAdjacentSlots() = runTest {
        val seed = model.upcoming(model.reservations()).single()
        val day = model.initialDay(model.reservations())
        assertEquals(listOf("09:00", "09:30", "10:00"), model.startTimes(seed.area).take(3))
        assertEquals(listOf("23:00"), model.endTimes(seed.area, "22:30"))
        assertFalse(model.isAvailable(seed.area, day, "18:30", "19:30"))
        assertFalse(model.isAvailable(seed.area, day, "19:00", "23:00"))
        assertTrue(model.isAvailable(seed.area, day, "18:30", "19:00"))
        assertFalse(model.isAvailable(seed.area, day, "18:15", "19:00"))
        assertTrue(runCatching { model.create(seed.area, day, "19:00", "23:00") }.exceptionOrNull() is AppError.Validation)
    }

    @Test fun createsConfirmedReservationAndCancellationMovesItToHistory() = runTest {
        val area = ReservationArea.POOL
        val day = model.today.plusDays(1)
        val created = model.create(area, day, "10:00", "10:30")
        assertEquals(ReservationStatus.CONFIRMED, created.status)
        assertTrue(created.reservationCode.startsWith("RES"))
        assertTrue(model.upcoming(model.reservations()).contains(created))
        assertFalse(model.isAvailable(area, day, "10:00", "10:30"))
        model.cancel(created)
        assertFalse(model.upcoming(model.reservations()).any { it.id == created.id })
        val cancelled = model.history(model.reservations()).single()
        assertEquals(created.id, cancelled.id)
        assertEquals(ReservationStatus.CANCELLED, cancelled.status)
        assertTrue(model.isAvailable(area, day, "10:00", "10:30"))
    }
}

class MaintenanceViewModelTest {
    private val model = MaintenanceViewModel(
        MockMaintenanceRepository(DemoSessionStore(clock)), MaintenanceUseCase(), clock,
    )

    private suspend fun create() =
        model.create(MaintenanceCategory.ELECTRICAL, "  Luz queimada  ", " Trocar lâmpada ", MaintenancePriority.HIGH)

    @Test fun capRejectsFourthActiveRequestAndCancellationFreesSpace() = runTest {
        assertEquals(2, model.active(model.requests()).size)
        val created = create()
        assertEquals(MaintenanceStatus.REPORTED, created.status)
        assertEquals(MaintenanceCategory.ELECTRICAL, created.category)
        assertEquals(MaintenancePriority.HIGH, created.priority)
        assertEquals("Luz queimada", created.title)
        assertEquals("Trocar lâmpada", created.requestDescription)
        assertFalse(model.canCreate(model.requests()))
        assertTrue(runCatching { create() }.exceptionOrNull() is AppError.Validation)
        model.cancel(created)
        assertEquals(created.copy(status = MaintenanceStatus.CANCELLED), model.history(model.requests()).single())
        assertTrue(model.canCreate(model.requests()))
        create()
        assertEquals(3, model.active(model.requests()).size)
    }

    @Test fun concurrentCreatesCannotPassTheCap() = runTest {
        val first = async { runCatching { create() } }
        val second = async { runCatching { create() } }
        assertEquals(1, listOf(first.await(), second.await()).count { it.isSuccess })
        assertEquals(3, model.active(model.requests()).size)
    }

    @Test fun rejectsBlankInputAndDoesNotCancelScheduledRequests() = runTest {
        val scheduled = model.active(model.requests()).first { it.status == MaintenanceStatus.SCHEDULED }
        assertFalse(model.canCancel(scheduled))
        model.cancel(scheduled)
        assertTrue(model.active(model.requests()).contains(scheduled))
        val result = runCatching {
            model.create(MaintenanceCategory.PLUMBING, " ", "Descrição", MaintenancePriority.MEDIUM)
        }
        assertTrue(result.exceptionOrNull() is AppError.Validation)
        assertEquals(2, model.active(model.requests()).size)
    }
}
