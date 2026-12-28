package com.aex.noctis.domain.preset

import java.util.Calendar
import java.util.Locale

/**
 * Formats retro 90s/2000s camera date stamp text (`'YY MM DD`, e.g. `'26 12 28`).
 */
object DateStampFormatter {

    fun format(epochMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val year2 = cal.get(Calendar.YEAR) % 100
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "'%02d %02d %02d", year2, month, day)
    }
}
