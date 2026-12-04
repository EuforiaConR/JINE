package com.euforia.jine

import com.euforia.jine.core.time.PhoneClockReading
import com.euforia.jine.core.time.formatPhoneClock
import com.euforia.jine.core.time.millisUntilNextMinute
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneClockTest {
    @Test
    fun formatsHourAndDateInBothAppLanguages() {
        val time = ZonedDateTime.parse("2026-12-04T17:37:00+01:00[Europe/Madrid]")
        assertEquals(PhoneClockReading("17:37", "viernes, 4 de diciembre"), formatPhoneClock(time, "es"))
        assertEquals(PhoneClockReading("17:37", "Friday, December 4"), formatPhoneClock(time, "en"))
    }

    @Test
    fun midnightUsesTheDateInTheDeviceZone() {
        val instant = Instant.parse("2026-12-05T05:00:00Z")
        val newYork = instant.atZone(ZoneId.of("America/New_York"))
        val losAngeles = instant.atZone(ZoneId.of("America/Los_Angeles"))
        assertEquals(PhoneClockReading("23:59", "viernes, 4 de diciembre"), formatPhoneClock(newYork.minusMinutes(1), "es"))
        assertEquals(PhoneClockReading("00:00", "sábado, 5 de diciembre"), formatPhoneClock(newYork, "es"))
        assertEquals(PhoneClockReading("21:00", "Friday, December 4"), formatPhoneClock(losAngeles, "en"))
    }

    @Test
    fun minuteDelayUsesTheSampledSecondAndWaitsAFullMinuteAtTheBoundary() {
        val minute = ZonedDateTime.parse("2026-12-04T17:37:00Z")
        assertEquals(60_000L, millisUntilNextMinute(minute))
        assertEquals(14_250L, millisUntilNextMinute(minute.plusSeconds(45).plusNanos(750_000_000)))
        assertEquals(1L, millisUntilNextMinute(minute.plusMinutes(1).minusNanos(1)))
    }
}
