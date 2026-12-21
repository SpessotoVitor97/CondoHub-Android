package com.condohub.android.domain

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

data class ReservationBookedSlot(val startTime: String, val endTime: String)

object ReservationSchedule {
    fun minutesSinceMidnight(value: String): Int? {
        val parts = value.split(':')
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return hour * 60 + minute
    }

    fun date(day: Instant, time: String, zone: ZoneId = ZoneId.systemDefault()): Instant? =
        minutesSinceMidnight(time)?.let {
            day.atZone(zone).toLocalDate().atTime(it / 60, it % 60).atZone(zone).toInstant()
        }

    fun upcoming(reservations: List<Reservation>, asOf: Instant, zone: ZoneId = ZoneId.systemDefault()) =
        reservations.filter { it.isUpcoming(asOf, zone) }.sortedBy { it.startDate(zone) }

    fun history(reservations: List<Reservation>, asOf: Instant, zone: ZoneId = ZoneId.systemDefault()) =
        reservations.filterNot { it.isUpcoming(asOf, zone) }.sortedByDescending { it.startDate(zone) }

    fun isAvailable(
        reservations: List<Reservation>, area: ReservationArea, day: Instant,
        startTime: String, endTime: String, clock: Clock,
    ): Boolean = isSlotAvailable(bookedSlots(reservations, area, day, clock.zone), area, day, startTime, endTime, clock)

    fun bookedSlots(reservations: List<Reservation>, area: ReservationArea, day: Instant, zone: ZoneId) =
        reservations.filter {
            it.area == area && it.date.atZone(zone).toLocalDate() == day.atZone(zone).toLocalDate() &&
                (it.status == ReservationStatus.CONFIRMED || it.status == ReservationStatus.PENDING)
        }.map { ReservationBookedSlot(it.startTime, it.endTime) }.distinct().sortedBy { it.startTime }

    fun isSlotAvailable(
        bookedSlots: List<ReservationBookedSlot>, area: ReservationArea, day: Instant,
        startTime: String, endTime: String, clock: Clock,
    ): Boolean {
        val start = minutesSinceMidnight(startTime) ?: return false
        val end = minutesSinceMidnight(endTime) ?: return false
        val (opens, closes) = area.openingHours.split(" - ").map { checkNotNull(minutesSinceMidnight(it)) }
        if (start >= end || start < opens || end > closes) return false
        val zone = clock.zone
        if (checkNotNull(date(day, startTime, zone)) < clock.instant()) return false
        return bookedSlots.none { existing ->
            minutesSinceMidnight(existing.startTime)?.let { it < end } == true &&
                minutesSinceMidnight(existing.endTime)?.let { start < it } == true
        }
    }
}

fun Reservation.startDate(zone: ZoneId = ZoneId.systemDefault()): Instant =
    ReservationSchedule.date(date, startTime, zone) ?: date

fun Reservation.endDate(zone: ZoneId = ZoneId.systemDefault()): Instant =
    ReservationSchedule.date(date, endTime, zone) ?: date

fun Reservation.isUpcoming(asOf: Instant, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    (status == ReservationStatus.PENDING || status == ReservationStatus.CONFIRMED) && endDate(zone) > asOf
