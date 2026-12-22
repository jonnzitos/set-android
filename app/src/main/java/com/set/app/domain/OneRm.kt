package com.set.app.domain

object OneRm {
    /** Fórmula de Epley: 1RM ≈ carga · (1 + reps / 30). */
    fun epley(weight: Double, reps: Int): Double =
        if (reps <= 1 || weight <= 0.0) weight else weight * (1.0 + reps / 30.0)
}
