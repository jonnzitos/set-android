package com.set.app.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Semana começa na segunda-feira. */
object Week {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun today(): LocalDate = LocalDate.now()

    fun startOfWeek(date: LocalDate = today()): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun startMillis(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun millis(date: LocalDate): Long = startMillis(date)

    fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Índice do dia: 0 = segunda ... 6 = domingo. */
    fun dayIndex(date: LocalDate): Int = date.dayOfWeek.value - 1

    fun dayIndex(ms: Long): Int = dayIndex(dateOf(ms))

    /** Intervalo [início, fim) em millis da semana que contém [date]. */
    fun range(date: LocalDate = today()): LongRange {
        val start = startMillis(startOfWeek(date))
        val end = startMillis(startOfWeek(date).plusDays(7)) - 1
        return start..end
    }

    fun daysOfWeek(): List<LocalDate> {
        val start = startOfWeek()
        return (0L until 7L).map { start.plusDays(it) }
    }

    val dayShortNames = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
}
