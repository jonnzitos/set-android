package com.set.app

import com.set.app.domain.Fmt
import com.set.app.domain.OneRm
import com.set.app.domain.Week
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DomainTest {

    @Test
    fun `inicio da semana sempre cai na segunda e contem a data`() {
        val dates = listOf(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 3, 15),
            LocalDate.of(2026, 6, 10),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2024, 2, 29)
        )
        dates.forEach { date ->
            val start = Week.startOfWeek(date)
            assertEquals(DayOfWeek.MONDAY, start.dayOfWeek)
            assertFalse(start.isAfter(date))
            assertTrue(start.plusDays(7).isAfter(date))
        }
    }

    @Test
    fun `indice do dia vai de 0 na segunda a 6 no domingo`() {
        val monday = Week.startOfWeek(LocalDate.of(2026, 6, 10))
        assertEquals(0, Week.dayIndex(monday))
        assertEquals(6, Week.dayIndex(monday.plusDays(6)))
    }

    @Test
    fun `intervalo semanal tem exatamente sete dias`() {
        val range = Week.range(LocalDate.of(2026, 6, 10))
        val days = (range.last + 1 - range.first) / (24 * 60 * 60 * 1000L)
        assertEquals(7L, days)
    }

    @Test
    fun `epley calcula 1RM estimado`() {
        assertEquals(80.0, OneRm.epley(80.0, 1), 0.0001)
        assertEquals(101.333, OneRm.epley(80.0, 8), 0.01)
        assertEquals(0.0, OneRm.epley(0.0, 8), 0.0001)
    }

    @Test
    fun `formatacao de numeros em pt-BR`() {
        assertEquals("80", Fmt.weight(80.0))
        assertEquals("82,5", Fmt.weight(82.5))
        assertEquals("12.450", Fmt.kcal(12450.0))
        assertEquals("1h 15min", Fmt.duration(75))
        assertEquals("45 min", Fmt.duration(45))
        assertEquals("+2,5", Fmt.signed(2.5))
    }
}
