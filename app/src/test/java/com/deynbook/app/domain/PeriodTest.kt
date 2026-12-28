package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PeriodTest {

    // A zone with no daylight saving, so the test says what it means.
    private val zone = ZoneId.of("Africa/Mogadishu")

    /** Half past midnight: close enough to the boundary to catch an off-by-one day. */
    private val now = ZonedDateTime.of(2026, 12, 28, 0, 30, 0, 0, zone)
        .toInstant().toEpochMilli()

    private fun dateAt(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun startsAtMidnight(millis: Long) {
        val time = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
        assertEquals("Should start at midnight", 0, time.hour)
        assertEquals(0, time.minute)
        assertEquals(0, time.second)
        assertEquals(0, time.nano)
    }

    @Test
    fun `today starts at local midnight and ends at the next one`() {
        val range = Period.range(ReportPeriod.TODAY, now, zone)
        startsAtMidnight(range.startMillis)
        startsAtMidnight(range.endMillis)
        assertEquals(LocalDate.of(2026, 12, 28), dateAt(range.startMillis))
        assertEquals(LocalDate.of(2026, 12, 29), dateAt(range.endMillis))
    }

    @Test
    fun `seven days means today and the six before it`() {
        val range = Period.range(ReportPeriod.LAST_7_DAYS, now, zone)
        assertEquals(LocalDate.of(2026, 12, 22), dateAt(range.startMillis))
        assertEquals(LocalDate.of(2026, 12, 29), dateAt(range.endMillis))
    }

    @Test
    fun `thirty days means today and the twenty nine before it`() {
        val range = Period.range(ReportPeriod.LAST_30_DAYS, now, zone)
        assertEquals(LocalDate.of(2026, 11, 29), dateAt(range.startMillis))
    }

    @Test
    fun `this month starts on the first`() {
        val range = Period.range(ReportPeriod.THIS_MONTH, now, zone)
        assertEquals(LocalDate.of(2026, 12, 1), dateAt(range.startMillis))
        startsAtMidnight(range.startMillis)
    }

    @Test
    fun `a range includes its start and excludes its end`() {
        val range = Period.range(ReportPeriod.TODAY, now, zone)
        assertTrue(range.startMillis in range)
        assertTrue(now in range)
        assertFalse(range.endMillis in range)
        assertFalse(range.startMillis - 1 in range)
    }
}
