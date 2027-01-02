package com.set.app.data

data class Profile(
    val name: String? = null,
    val age: Int? = null,
    val sex: String? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val weightUpdatedAt: Long? = null,
    /** Se as calorias estimadas da musculação entram no total exibido no Início. */
    val includeStrengthCalories: Boolean = true,
    /** Caminho local da foto de perfil (arquivo em filesDir/profile). */
    val avatarPath: String? = null,
    /** Caminho local da imagem de banner (arquivo em filesDir/profile). */
    val bannerPath: String? = null
) {
    val hasBodyData: Boolean get() = weightKg != null && weightKg > 0
}

data class WeightEntry(
    val id: Long = 0,
    val weightKg: Double,
    val recordedAt: Long,
    val note: String? = null
)

data class Workout(
    val id: Long = 0,
    val name: String,
    val description: String? = null,
    /** 0 = segunda ... 6 = domingo. null = sem dia fixo. */
    val dayOfWeek: Int? = null,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

data class Exercise(
    val id: Long = 0,
    val workoutId: Long,
    val name: String,
    val position: Int = 0,
    val sets: Int = 3,
    val reps: Int = 10,
    val weight: Double = 0.0
)

data class Session(
    val id: Long = 0,
    val workoutId: Long? = null,
    val workoutName: String,
    val startedAt: Long,
    val finishedAt: Long,
    val totalVolume: Double = 0.0,
    val totalSets: Int = 0,
    val calories: Double = 0.0,
    val notes: String? = null
) {
    val durationMin: Int
        get() = (((finishedAt - startedAt) / 60000L).toInt()).coerceAtLeast(1)
}

data class SessionSet(
    val id: Long = 0,
    val sessionId: Long = 0,
    val exerciseName: String,
    val exercisePosition: Int = 0,
    val setIndex: Int = 1,
    val reps: Int,
    val weight: Double
)

data class CardioEntry(
    val id: Long = 0,
    val type: String,
    val date: Long,
    val durationMin: Double,
    val speedKmh: Double? = null,
    val inclinePct: Double? = null,
    val distanceKm: Double? = null,
    val avgHr: Int? = null,
    val calories: Double = 0.0,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/** Série nova a ser gravada no histórico de uma sessão. */
data class NewSet(
    val exerciseName: String,
    val exercisePosition: Int,
    val setIndex: Int,
    val reps: Int,
    val weight: Double,
    val completed: Boolean
)

/** Uma série já registrada, usada nos gráficos de progressão. */
data class SetPoint(
    val sessionId: Long,
    val finishedAt: Long,
    val workoutName: String,
    val reps: Int,
    val weight: Double
)

/** Série concluída no histórico, com o exercício — usada nos recordes pessoais. */
data class HistorySet(
    val exerciseName: String,
    val sessionId: Long,
    val finishedAt: Long,
    val reps: Int,
    val weight: Double
)

/** Série de um treino em andamento (persistida até concluir ou descartar). */
data class ActiveSet(
    val reps: Int,
    val weight: Double,
    val done: Boolean
)

data class ActiveExercise(
    val name: String,
    val position: Int,
    val sets: List<ActiveSet>
)

/** Rascunho persistido do treino ativo, restaurado ao reabrir o app. */
data class ActiveSession(
    val workoutId: Long,
    val workoutName: String,
    val startedAt: Long,
    val bodyWeightKg: Double,
    val exercises: List<ActiveExercise>
)
