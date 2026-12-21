package com.condohub.android.features.reservations

import androidx.lifecycle.ViewModel
import com.condohub.android.domain.*
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

internal class ReservationsViewModel(
    private val repository: ReservationRepository,
    private val useCase: ReservationsUseCase,
    internal val clock: Clock,
) : ViewModel() {
    val zone: java.time.ZoneId get() = clock.zone
    suspend fun reservations() = repository.getReservations()

    fun upcoming(reservations: List<Reservation>) = useCase.getUpcomingReservations(reservations)
    fun history(reservations: List<Reservation>) = useCase.getReservationHistory(reservations)

    val today: LocalDate get() = LocalDate.now(clock)

    fun initialDay(reservations: List<Reservation>): LocalDate =
        upcoming(reservations).firstOrNull()?.date?.atZone(clock.zone)?.toLocalDate() ?: today

    fun startTimes(area: ReservationArea) = useCase.getAvailableTimeSlots(area)

    fun endTimes(area: ReservationArea, start: String) =
        startTimes(area).filter { it > start } + area.openingHours.substringAfter(" - ")

    suspend fun bookedSlots(area: ReservationArea, day: LocalDate) =
        repository.getBookedSlots(area, day.atStartOfDay(clock.zone).toInstant(), clock.zone)

    fun isAvailable(slots: List<ReservationBookedSlot>, area: ReservationArea, day: LocalDate, start: String, end: String) =
        day >= today && ReservationSchedule.isSlotAvailable(slots, area, day.atStartOfDay(clock.zone).toInstant(), start, end, clock)

    suspend fun isAvailable(area: ReservationArea, day: LocalDate, start: String, end: String): Boolean =
        day >= today && start in startTimes(area) && end in endTimes(area, start) &&
            repository.checkAvailability(area, day.atStartOfDay(clock.zone).toInstant(), start, end)

    suspend fun create(area: ReservationArea, day: LocalDate, start: String, end: String, apartmentId: UUID? = null): Reservation {
        if (!isAvailable(area, day, start, end)) {
            throw AppError.Validation("O horário selecionado não está disponível.")
        }
        return repository.createReservation(Reservation(
            area = area,
            date = day.atStartOfDay(clock.zone).toInstant(),
            startTime = start,
            endTime = end,
            status = ReservationStatus.CONFIRMED,
            reservationCode = "",
            fee = area.fee,
            apartmentId = apartmentId,
        ))
    }

    fun canCancel(reservation: Reservation) = reservation.isUpcoming(clock.instant(), clock.zone)

    suspend fun cancel(reservation: Reservation) {
        if (canCancel(reservation)) repository.cancelReservation(reservation.id)
    }
}
