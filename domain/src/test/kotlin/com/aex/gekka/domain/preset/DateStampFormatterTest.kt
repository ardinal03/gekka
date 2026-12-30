package com.aex.gekka.domain.preset

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class DateStampFormatterTest {

    @Test
    fun `formats Gregorian two-digit year even when system locale uses Buddhist calendar`() {
        val originalLocale = Locale.getDefault()
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            Locale.setDefault(Locale.forLanguageTag("th-TH"))
            val utc2026Dec30 = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
                set(2026, 11, 30, 12, 0, 0)
                set(GregorianCalendar.MILLISECOND, 0)
            }.timeInMillis

            assertEquals("'26 12 30", DateStampFormatter.format(utc2026Dec30))
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalTz)
        }
    }
}
