package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class DatesTest {

    private val zone = ZoneId.of("Africa/Mogadishu")

    private fun millisAt(hour: Int, minute: Int) =
        ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `a day is written short`() {
        assertEquals("28 Dec", Dates.day(millisAt(13, 0), zone, Locale.UK))
    }

    @Test
    fun `the day is the one in the shop's own zone`() {
        // 23:30 in Mogadishu is still the 28th there, though it is 20:30 in London.
        assertEquals("28 Dec", Dates.day(millisAt(23, 30), zone, Locale.UK))
    }
}
