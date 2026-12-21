package com.condohub.android.util

import java.text.NumberFormat
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

class Formatter(private val clock: Clock = Clock.systemDefaultZone()) {
    fun formatCurrency(value: Double): String = NumberFormat.getCurrencyInstance(br).format(value)
    fun formatDate(date: Instant): String = localized(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM), date)
    fun formatTime(date: Instant): String = localized(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT), date)
    fun formatDateTime(date: Instant): String =
        localized(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT), date)

    fun formatRelativeDate(date: Instant): String {
        val now = clock.instant().atZone(clock.zone)
        val then = date.atZone(clock.zone)
        return when (ChronoUnit.DAYS.between(then.toLocalDate(), now.toLocalDate())) {
            -1L -> "Amanhã"
            0L -> "Hoje"
            1L -> "Ontem"
            else -> when (val days = ChronoUnit.DAYS.between(then, now)) {
                in 1L..6L -> "Há $days dias"
                else -> formatDate(date)
            }
        }
    }

    fun formatPhone(phone: String): String {
        val digits = phone.filter(Char::isDigit)
        return if (digits.length in 10..11) {
            "(${digits.take(2)}) ${digits.drop(2).dropLast(4)}-${digits.takeLast(4)}"
        } else phone
    }

    fun formatFileSize(bytes: Int): String {
        val (divisor, unit) = when {
            bytes >= 1_000_000_000 -> 1_000_000_000.0 to "GB"
            bytes >= 1_000_000 -> 1_000_000.0 to "MB"
            else -> 1_000.0 to "KB"
        }
        val value = NumberFormat.getNumberInstance(br).apply { maximumFractionDigits = 2 }
        return "${value.format(bytes / divisor)} $unit"
    }

    private fun localized(format: DateTimeFormatter, date: Instant) =
        format.withLocale(br).withZone(clock.zone).format(date)

    companion object {
        val shared = Formatter()
        private val br = Locale.forLanguageTag("pt-BR")
    }
}
