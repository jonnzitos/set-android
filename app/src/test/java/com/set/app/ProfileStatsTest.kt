package com.set.app

import com.set.app.data.CardioEntry
import com.set.app.data.HistorySet
import com.set.app.data.Session
import com.set.app.data.WeightEntry
import com.set.app.domain.ProfileStats
import com.set.app.domain.Week
import com.set.app.domain.WeightPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProfileStatsTest {

    private val today = LocalDate.of(2026, 12, 31)

    private fun ms(date: LocalDate): Long = Week.startMillis(date)

    private fun session(day: LocalDate, volume: Double, id: Long = 0) = Session(
        id = id,
        workoutName = "Treino",
        startedAt = ms(day),
        finishedAt = ms(day) + 3_600_000L,
        totalVolume = volume
    )

    @Test
    fun `resumo soma treinos volume cardio e variacao de peso`() {
        val sessions = listOf(session(today, 1000.0, 1), session(today.minusDays(2), 500.0, 2))
        val cardio = listOf(
            CardioEntry(type = "Corrida", date = ms(today), durationMin = 30.0),
            CardioEntry(type = "Bike", date = ms(today), durationMin = 20.5)
        )
        val weights = listOf(
            WeightEntry(weightKg = 79.0, recordedAt = ms(today.minusDays(30))),
            WeightEntry(weightKg = 80.0, recordedAt = ms(today)),
            WeightEntry(weightKg = 78.0, recordedAt = ms(today.minusDays(100)))
        )

        val summary = ProfileStats.summary(sessions, cardio, weights)

        assertEquals(2, summary.workoutCount)
        assertEquals(1500.0, summary.totalVolumeKg, 0.0001)
        assertEquals(50.5, summary.cardioMinutes, 0.0001)
        assertEquals(80.0, summary.currentWeightKg!!, 0.0001)
        assertEquals(2.0, summary.weightChangeKg!!, 0.0001)
    }

    @Test
    fun `resumo sem pesos nao inventa variacao`() {
        val summary = ProfileStats.summary(emptyList(), emptyList(), emptyList())
        assertEquals(0, summary.workoutCount)
        assertEquals(0.0, summary.totalVolumeKg, 0.0001)
        assertEquals(null, summary.currentWeightKg)
        assertEquals(null, summary.weightChangeKg)
    }

    @Test
    fun `sequencia conta semanas consecutivas com treino`() {
        val monday = Week.startOfWeek(today)
        val sessions = listOf(
            session(monday.minusWeeks(2).plusDays(1), 100.0, 1),
            session(monday.minusWeeks(1).plusDays(3), 100.0, 2),
            session(monday.plusDays(2), 100.0, 3)
        )
        assertEquals(3, ProfileStats.weekStreak(sessions, today))
    }

    @Test
    fun `sequencia comeca na semana anterior quando ainda nao treinou nesta semana`() {
        val monday = Week.startOfWeek(today)
        val sessions = listOf(
            session(monday.minusWeeks(2).plusDays(1), 100.0, 1),
            session(monday.minusWeeks(1).plusDays(3), 100.0, 2)
        )
        assertEquals(2, ProfileStats.weekStreak(sessions, today))
    }

    @Test
    fun `semana sem treino quebra a sequencia e lista vazia zera`() {
        val monday = Week.startOfWeek(today)
        val sessions = listOf(
            session(monday.minusWeeks(3).plusDays(1), 100.0, 1),
            session(monday.minusWeeks(1).plusDays(3), 100.0, 2)
        )
        assertEquals(1, ProfileStats.weekStreak(sessions, today))
        assertEquals(0, ProfileStats.weekStreak(emptyList(), today))
    }

    @Test
    fun `volume semanal agrupa por semana de segunda a domingo`() {
        val monday = Week.startOfWeek(today)
        val sessions = listOf(
            session(monday.plusDays(0), 100.0, 1),
            session(monday.plusDays(6), 250.0, 2),
            session(monday.minusWeeks(1).plusDays(2), 400.0, 3),
            session(monday.minusWeeks(9), 999.0, 4)
        )

        val weeks = ProfileStats.weeklyVolume(sessions, weeks = 8, today = today)

        assertEquals(8, weeks.size)
        assertEquals(monday.minusWeeks(7), weeks.first().weekStart)
        assertEquals(monday, weeks.last().weekStart)
        assertEquals(400.0, weeks[6].volumeKg, 0.0001) // última semana anterior
        assertEquals(350.0, weeks.last().volumeKg, 0.0001)
        assertEquals(0.0, weeks[0].volumeKg, 0.0001)
    }

    @Test
    fun `filtro de peso respeita o periodo escolhido`() {
        val weights = listOf(
            WeightEntry(weightKg = 80.0, recordedAt = ms(today.minusDays(10))),
            WeightEntry(weightKg = 81.0, recordedAt = ms(today.minusDays(50))),
            WeightEntry(weightKg = 82.0, recordedAt = ms(today.minusDays(100))),
            WeightEntry(weightKg = 83.0, recordedAt = ms(today.minusDays(200))),
            WeightEntry(weightKg = 84.0, recordedAt = ms(today.minusDays(400)))
        )

        assertEquals(1, ProfileStats.filterWeights(weights, WeightPeriod.D30, today).size)
        assertEquals(2, ProfileStats.filterWeights(weights, WeightPeriod.D90, today).size)
        assertEquals(3, ProfileStats.filterWeights(weights, WeightPeriod.D180, today).size)
        assertEquals(4, ProfileStats.filterWeights(weights, WeightPeriod.D365, today).size)
        val all = ProfileStats.filterWeights(weights, WeightPeriod.ALL, today)
        assertEquals(5, all.size)
        assertTrue(all.zipWithNext().all { (a, b) -> a.recordedAt <= b.recordedAt })
    }

    @Test
    fun `recordes usam maior carga 1RM estimada e ganho desde a primeira carga`() {
        val t = ms(today)
        val history = listOf(
            HistorySet("Supino", 1, t - 30_000, 10, 40.0),
            HistorySet("supino", 2, t - 20_000, 8, 50.0),
            HistorySet("SUPINO", 3, t - 10_000, 10, 50.0),
            HistorySet("Agachamento", 1, t - 30_000, 5, 80.0),
            HistorySet("Rosca", 1, t - 30_000, 10, 0.0)
        )

        val records = ProfileStats.records(history, limit = 5)

        assertEquals(2, records.size)
        val agachamento = records[0]
        assertEquals("Agachamento", agachamento.name)
        assertEquals(80.0, agachamento.maxWeightKg, 0.0001)
        assertEquals(80.0 * (1 + 5 / 30.0), agachamento.estimatedOneRmKg, 0.001)
        assertEquals(0.0, agachamento.gainKg, 0.0001)
        assertEquals(1, agachamento.sessionCount)

        val supino = records[1]
        assertEquals("Supino", supino.name)
        assertEquals(50.0, supino.maxWeightKg, 0.0001)
        assertEquals(10, supino.repsAtMax)
        assertEquals(50.0 * (1 + 10 / 30.0), supino.estimatedOneRmKg, 0.001)
        assertEquals(40.0, supino.firstWeightKg, 0.0001)
        assertEquals(10.0, supino.gainKg, 0.0001)
        assertEquals(3, supino.sessionCount)
    }

    @Test
    fun `recordes respeitam o limite e historico vazio`() {
        val t = ms(today)
        val history = (1..8).map { i ->
            HistorySet("Exercício $i", i.toLong(), t, 10, 10.0 * i)
        }
        assertEquals(5, ProfileStats.records(history, limit = 5).size)
        assertEquals(80.0, ProfileStats.records(history, limit = 5).first().maxWeightKg, 0.0001)
        assertTrue(ProfileStats.records(emptyList()).isEmpty())
    }
}
