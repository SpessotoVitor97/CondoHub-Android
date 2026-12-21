package com.condohub.android.domain

import java.time.Instant
import java.time.ZoneId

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
}

fun Reservation.startDate(zone: ZoneId = ZoneId.systemDefault()): Instant =
    ReservationSchedule.date(date, startTime, zone) ?: date

fun Reservation.endDate(zone: ZoneId = ZoneId.systemDefault()): Instant =
    ReservationSchedule.date(date, endTime, zone) ?: date

fun Reservation.isUpcoming(asOf: Instant, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    (status == ReservationStatus.PENDING || status == ReservationStatus.CONFIRMED) && endDate(zone) > asOf
