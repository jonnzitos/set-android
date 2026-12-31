package com.set.app.ui.session

data class DraftSet(
    var reps: Int,
    var weight: Double,
    var done: Boolean
)

data class DraftExercise(
    val name: String,
    val position: Int,
    val sets: MutableList<DraftSet>,
    val lastInfo: String?
)

/**
 * Define as séries iniciais de um exercício ao iniciar um treino.
 *
 * Com histórico, espelha exatamente a última sessão registrada (quantidade de séries,
 * repetições e carga de cada série). Sem histórico, usa os alvos da rotina.
 */
object SessionPrefill {
    fun initialSets(
        targetSets: Int,
        targetReps: Int,
        targetWeight: Double,
        lastSets: List<Pair<Int, Double>>
    ): MutableList<DraftSet> {
        if (lastSets.isNotEmpty()) {
            return lastSets.map { (reps, weight) -> DraftSet(reps, weight, false) }.toMutableList()
        }
        return (0 until targetSets.coerceAtLeast(1))
            .map { DraftSet(targetReps, targetWeight, false) }
            .toMutableList()
    }
}
