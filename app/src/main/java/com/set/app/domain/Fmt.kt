package com.set.app.domain

import java.util.Locale
import kotlin.math.abs

object Fmt {

    val LOCALE: Locale = Locale("pt", "BR")

    private val dfDate = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy", LOCALE)
    private val dfShort = java.time.format.DateTimeFormatter.ofPattern("d MMM", LOCALE)
    private val dfFull = java.time.format.DateTimeFormatter.ofPattern("EEE, d 'de' MMM", LOCALE)
    private val dfTime = java.time.format.DateTimeFormatter.ofPattern("HH:mm", LOCALE)
    private val dfWeekday = java.time.format.DateTimeFormatter.ofPattern("EEE", LOCALE)
    private val dfMonthYear = java.time.format.DateTimeFormatter.ofPattern("MMMM 'de' yyyy", LOCALE)

    private fun clean(text: String): String = text.replace(".", "").replace("  ", " ").trim()

    private fun capitalize(text: String): String =
        text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(LOCALE) else it.toString() }

    fun date(ms: Long): String = dfDate.format(Week.dateOf(ms))

    fun shortDate(ms: Long): String = clean(dfShort.format(Week.dateOf(ms)))

    fun fullDate(ms: Long): String = capitalize(clean(dfFull.format(Week.dateOf(ms))))

    fun time(ms: Long): String = dfTime.format(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()))

    fun weekday(ms: Long): String = capitalize(clean(dfWeekday.format(Week.dateOf(ms))))

    fun monthYear(ms: Long): String = capitalize(clean(dfMonthYear.format(Week.dateOf(ms))))

    fun dayMonth(day: java.time.LocalDate): String = clean(dfShort.format(day))

    /** 12.345,5 */
    fun num(value: Double, decimals: Int = 1): String =
        String.format(LOCALE, if (decimals <= 0) "%,.0f" else "%,.${decimals}f", value)

    /** 80 · 82,5 */
    fun weight(value: Double): String =
        if (abs(value - value.toLong()) < 0.001) String.format(LOCALE, "%,d", value.toLong())
        else String.format(LOCALE, "%,.1f", value)

    fun kcal(value: Double): String = String.format(LOCALE, "%,.0f", value)

    fun duration(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val rest = safe % 60
        return if (hours > 0) "${hours}h ${rest.toString().padStart(2, '0')}min" else "$rest min"
    }

    fun minutesBetween(from: Long, to: Long): Int =
        (((to - from) / 60000L).toInt()).coerceAtLeast(1)

    fun signed(value: Double, decimals: Int = 1): String {
        val prefix = if (value > 0) "+" else ""
        return prefix + num(value, decimals)
    }
}
