package com.euforia.jine.core.time

import com.euforia.jine.core.localization.JineLanguageManager
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class PhoneClockReading(val time: String, val date: String)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val spanishDate = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("es"))
private val englishDate = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)

internal fun formatPhoneClock(now: ZonedDateTime, language: String): PhoneClockReading {
    val dateFormat = if (language == JineLanguageManager.ENGLISH) englishDate else spanishDate
    return PhoneClockReading(timeFormat.format(now), dateFormat.format(now))
}

internal fun millisUntilNextMinute(now: ZonedDateTime): Long =
    60_000L - now.second * 1_000L - now.nano / 1_000_000L
