package com.condohub.android.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

object DemoDateParser {
    fun parse(value: String, zone: ZoneId = ZoneId.systemDefault()): Instant? =
        parseOrNull { OffsetDateTime.parse(value).toInstant() }
            ?: parseOrNull { LocalDateTime.parse(value).atZone(zone).toInstant() }
            ?: parseOrNull { LocalDate.parse(value).atStartOfDay(zone).toInstant() }

    fun parseRequired(value: String): Instant =
        parse(value) ?: throw IllegalArgumentException("Data inválida no conjunto de demonstração: $value")

    fun parseOptional(value: String?): Instant? = value?.let(::parseRequired)

    fun timeString(date: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ROOT).withZone(zone).format(date)

    private inline fun parseOrNull(parse: () -> Instant): Instant? = try {
        parse()
    } catch (_: DateTimeParseException) {
        null
    }
}
