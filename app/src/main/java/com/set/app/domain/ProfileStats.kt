package com.set.app.domain

import com.set.app.data.CardioEntry
import com.set.app.data.HistorySet
import com.set.app.data.Session
import com.set.app.data.WeightEntry
import java.time.LocalDate
import java.util.Locale

/** Resumo geral do perfil para a linha de estatísticas. */
data class ProfileSummary(
    val workoutCount: Int,
    val totalVolumeKg: Double,
    val cardioMinutes: Double,
    val currentWeightKg: Double?,
    val weightChangeKg: Double?
)

/** Volume de musculação dentro de uma semana (segunda a domingo). */
data class WeekVolume(
    val weekStart: LocalDate,
    val volumeKg: Double
)

/** Melhor marca de um exercício no histórico. */
data class ExerciseRecord(
    val name: String,
    val maxWeightKg: Double,
    val repsAtMax: Int,
    val estimatedOneRmKg: Double,
    val firstWeightKg: Double,
    val gainKg: Double,
    val sessionCount: Int
)

/** Períodos do gráfico de peso corporal. */
enum class WeightPeriod(val days: Int?) {
    D30(30),
    D90(90),
    D180(180),
    D365(365),
    ALL(null)
}

/** Cálculos puros do perfil — sem Android — para facilitar testes. */
object ProfileStats {

    fun summary(
        sessions: List<Session>,
        cardio: List<CardioEntry>,
        weights: List<WeightEntry>
    ): ProfileSummary {
        val ascending = weights.sortedBy { it.recordedAt }
        val first = ascending.firstOrNull()?.weightKg
        val last = ascending.lastOrNull()?.weightKg
        return ProfileSummary(
            workoutCount = sessions.size,
            totalVolumeKg = sessions.sumOf { it.totalVolume },
            cardioMinutes = cardio.sumOf { it.durationMin },
            currentWeightKg = last,
            weightChangeKg = if (first != null && last != null) last - first else null
        )
    }

    /**
     * Semanas seguidas com pelo menos um treino. A semana atual conta se já treinou;
     * caso ainda não tenha treinado nesta semana, a sequência é contada a partir da anterior.
     */
    fun weekStreak(sessions: List<Session>, today: LocalDate = Week.today()): Int {
        if (sessions.isEmpty()) return 0
        val weeks = sessions.map { Week.startOfWeek(Week.dateOf(it.finishedAt)) }.toSet()
        var cursor = Week.startOfWeek(today)
        if (cursor !in weeks) cursor = cursor.minusWeeks(1)
        var streak = 0
        while (cursor in weeks) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }

    /** Volume de musculação por semana, da mais antiga para a atual. */
    fun weeklyVolume(
        sessions: List<Session>,
        weeks: Int = 8,
        today: LocalDate = Week.today()
    ): List<WeekVolume> {
        if (weeks <= 0) return emptyList()
        val current = Week.startOfWeek(today)
        return (weeks - 1 downTo 0).map { offset ->
            val start = current.minusWeeks(offset.toLong())
            val from = Week.startMillis(start)
            val to = Week.startMillis(start.plusWeeks(1))
            val volume = sessions
                .filter { it.finishedAt >= from && it.finishedAt < to }
                .sumOf { it.totalVolume }
            WeekVolume(start, volume)
        }
    }

    /** Filtra os registros de peso pelo período escolhido (em ordem cronológica). */
    fun filterWeights(
        weights: List<WeightEntry>,
        period: WeightPeriod,
        today: LocalDate = Week.today()
    ): List<WeightEntry> {
        val days = period.days ?: return weights.sortedBy { it.recordedAt }
        val from = Week.startMillis(today.minusDays(days.toLong()))
        return weights.filter { it.recordedAt >= from }.sortedBy { it.recordedAt }
    }

    /**
     * Recordes por exercício: maior carga registrada, 1RM estimada (Epley) e ganho
     * em relação à primeira carga registrada. Ordenados pela 1RM estimada.
     */
    fun records(history: List<HistorySet>, limit: Int = 5): List<ExerciseRecord> {
        data class Acc(
            val name: String,
            var maxWeight: Double,
            var repsAtMax: Int,
            var oneRm: Double,
            var firstWeight: Double,
            var firstAt: Long,
            val sessions: MutableSet<Long>
        )

        val byExercise = LinkedHashMap<String, Acc>()
        history.sortedBy { it.finishedAt }.forEach { set ->
            if (set.weight <= 0.0) return@forEach
            val key = set.exerciseName.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) return@forEach
            val oneRm = OneRm.epley(set.weight, set.reps)
            val acc = byExercise[key]
            if (acc == null) {
                byExercise[key] = Acc(
                    name = set.exerciseName.trim(),
                    maxWeight = set.weight,
                    repsAtMax = set.reps,
                    oneRm = oneRm,
                    firstWeight = set.weight,
                    firstAt = set.finishedAt,
                    sessions = mutableSetOf(set.sessionId)
                )
            } else {
                if (set.weight > acc.maxWeight + 0.0001 ||
                    (kotlin.math.abs(set.weight - acc.maxWeight) <= 0.0001 && set.reps > acc.repsAtMax)
                ) {
                    acc.maxWeight = set.weight
                    acc.repsAtMax = set.reps
                }
                if (oneRm > acc.oneRm) acc.oneRm = oneRm
                if (set.finishedAt < acc.firstAt) {
                    acc.firstAt = set.finishedAt
                    acc.firstWeight = set.weight
                }
                acc.sessions.add(set.sessionId)
            }
        }

        return byExercise.values
            .sortedWith(
                compareByDescending<Acc> { it.oneRm }
                    .thenByDescending { it.maxWeight }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
            .take(limit)
            .map { acc ->
                ExerciseRecord(
                    name = acc.name,
                    maxWeightKg = acc.maxWeight,
                    repsAtMax = acc.repsAtMax,
                    estimatedOneRmKg = acc.oneRm,
                    firstWeightKg = acc.firstWeight,
                    gainKg = acc.maxWeight - acc.firstWeight,
                    sessionCount = acc.sessions.size
                )
            }
    }
}
