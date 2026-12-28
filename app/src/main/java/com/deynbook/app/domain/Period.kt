package com.deynbook.app.domain

import java.time.Instant
import java.time.ZoneId

enum class ReportPeriod { TODAY, LAST_7_DAYS, LAST_30_DAYS, THIS_MONTH }

/** A stretch of time. The start is included and the end is not. */
data class DateRange(val startMillis: Long, val endMillis: Long) {
    operator fun contains(millis: Long): Boolean = millis >= startMillis && millis < endMillis
}

/**
 * Turns a named period into a stretch of time in the shop's own zone, so "today"
 * means the shopkeeper's today and not the one in London.
 */
object Period {

    fun range(period: ReportPeriod, now: Long, zone: ZoneId): DateRange {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val firstDay = when (period) {
            ReportPeriod.TODAY -> today
            ReportPeriod.LAST_7_DAYS -> today.minusDays(6)
            ReportPeriod.LAST_30_DAYS -> today.minusDays(29)
            ReportPeriod.THIS_MONTH -> today.withDayOfMonth(1)
        }
        return DateRange(
            startMillis = firstDay.atStartOfDay(zone).toInstant().toEpochMilli(),
            endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }
}
