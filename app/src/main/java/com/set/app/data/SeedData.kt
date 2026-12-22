package com.set.app.data

/** Rotina de exemplo oferecida quando o usuário ainda não tem treinos. */
object SeedData {

    private data class SeedExercise(val name: String, val sets: Int, val reps: Int, val weight: Double)
    private data class SeedWorkout(val name: String, val description: String, val day: Int, val exercises: List<SeedExercise>)

    private val routine = listOf(
        SeedWorkout(
            "Push", "Peito, Ombro e Tríceps", 0, listOf(
                SeedExercise("Supino Reto (Barra)", 4, 8, 80.0),
                SeedExercise("Supino Inclinado (Halter)", 4, 10, 28.0),
                SeedExercise("Desenvolvimento (Halter)", 3, 8, 26.0),
                SeedExercise("Elevação Lateral", 3, 12, 10.0),
                SeedExercise("Tríceps na Polia", 3, 12, 40.0)
            )
        ),
        SeedWorkout(
            "Pull", "Costas e Bíceps", 1, listOf(
                SeedExercise("Puxada Frontal", 4, 10, 55.0),
                SeedExercise("Remada Curvada", 4, 8, 60.0),
                SeedExercise("Remada Unilateral", 3, 10, 30.0),
                SeedExercise("Rosca Direta", 3, 10, 30.0),
                SeedExercise("Rosca Martelo", 3, 12, 12.0)
            )
        ),
        SeedWorkout(
            "Legs", "Pernas", 2, listOf(
                SeedExercise("Agachamento Livre", 4, 8, 80.0),
                SeedExercise("Leg Press", 4, 10, 160.0),
                SeedExercise("Cadeira Extensora", 3, 12, 50.0),
                SeedExercise("Mesa Flexora", 3, 12, 45.0),
                SeedExercise("Panturrilha em Pé", 4, 15, 60.0)
            )
        ),
        SeedWorkout(
            "Upper", "Superiores (Geral)", 4, listOf(
                SeedExercise("Supino Reto (Barra)", 4, 8, 80.0),
                SeedExercise("Puxada Frontal", 4, 10, 55.0),
                SeedExercise("Desenvolvimento (Halter)", 3, 8, 26.0),
                SeedExercise("Remada Curvada", 3, 10, 50.0),
                SeedExercise("Rosca Direta", 3, 12, 25.0)
            )
        )
    )

    fun load(repo: SetRepository) {
        routine.forEach { workout ->
            val id = repo.createWorkout(workout.name, workout.description, workout.day)
            workout.exercises.forEach { exercise ->
                repo.createExercise(id, exercise.name, exercise.sets, exercise.reps, exercise.weight)
            }
        }
    }
}
