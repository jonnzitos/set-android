package com.set.app.domain

/**
 * Estimativas de gasto energético.
 *
 * Cardio de esteira/caminhada/corrida usa as equações metabólicas do ACSM:
 *   caminhada  VO2 = 0,1·S + 1,8·S·G + 3,5
 *   corrida    VO2 = 0,2·S + 0,9·S·G + 3,5
 * com S em m/min, G = inclinação em fração e VO2 em mL/kg/min.
 * O gasto é VO2 · peso / 1000 · 5,0 kcal por minuto (≈5 kcal por litro de O2).
 *
 * Bicicleta sem potência, elíptico, remo e demais usam MET:
 *   kcal = MET · 3,5 · peso / 200 · minutos
 *
 * Musculação usa MET ajustado pela densidade de séries por minuto.
 *
 * Todos os valores são ESTIMATIVAS, não medições exatas.
 */
object Calories {

    const val TYPE_TREADMILL = "Esteira"
    const val TYPE_RUN = "Corrida"
    const val TYPE_WALK = "Caminhada"
    const val TYPE_BIKE = "Bicicleta"
    const val TYPE_ELLIPTICAL = "Elíptico"
    const val TYPE_ROW = "Remo"
    const val TYPE_OTHER = "Outro"

    val TYPES = listOf(TYPE_TREADMILL, TYPE_RUN, TYPE_WALK, TYPE_BIKE, TYPE_ELLIPTICAL, TYPE_ROW, TYPE_OTHER)

    data class Estimate(val kcal: Double, val method: String) {
        val valid: Boolean get() = kcal > 0
    }

    fun cardio(
        type: String,
        minutes: Double,
        weightKg: Double,
        speedKmh: Double?,
        inclinePct: Double?,
        watts: Double? = null
    ): Estimate {
        if (minutes <= 0.0) return Estimate(0.0, "Informe a duração da atividade")
        if (weightKg <= 0.0) return Estimate(0.0, "Cadastre seu peso corporal no perfil")
        val speed = speedKmh ?: 0.0
        val grade = ((inclinePct ?: 0.0) / 100.0).coerceIn(0.0, 0.30)

        return when (type) {
            TYPE_TREADMILL -> when {
                speed <= 0.0 -> Estimate(0.0, "Informe a velocidade média")
                speed > 8.0 -> Estimate(
                    acsm(0.2, 0.9, speed, grade, weightKg, minutes),
                    "ACSM · corrida em esteira (peso, velocidade e inclinação)"
                )
                else -> Estimate(
                    acsm(0.1, 1.8, speed, grade, weightKg, minutes),
                    "ACSM · caminhada em esteira (peso, velocidade e inclinação)"
                )
            }

            TYPE_RUN -> if (speed > 0.0) {
                Estimate(acsm(0.2, 0.9, speed, grade, weightKg, minutes), "ACSM · corrida (peso, velocidade e inclinação)")
            } else {
                Estimate(met(9.8, weightKg, minutes), "MET · corrida moderada")
            }

            TYPE_WALK -> if (speed > 0.0) {
                Estimate(acsm(0.1, 1.8, speed, grade, weightKg, minutes), "ACSM · caminhada (peso, velocidade e inclinação)")
            } else {
                Estimate(met(4.3, weightKg, minutes), "MET · caminhada moderada")
            }

            TYPE_BIKE -> if (watts != null && watts > 0.0) {
                Estimate(cycling(watts, weightKg, minutes), "ACSM · cicloergômetro (potência média)")
            } else {
                Estimate(met(bikeMet(speed), weightKg, minutes), "MET · bicicleta (intensidade pela velocidade)")
            }

            TYPE_ELLIPTICAL -> Estimate(met(5.0, weightKg, minutes), "MET · elíptico")
            TYPE_ROW -> Estimate(met(7.0, weightKg, minutes), "MET · remo")
            else -> Estimate(met(6.0, weightKg, minutes), "MET · atividade geral")
        }
    }

    /** kcal estimadas de uma sessão de musculação. */
    fun strength(durationMin: Double, sets: Int, weightKg: Double): Double {
        if (durationMin <= 0.0 || sets <= 0 || weightKg <= 0.0) return 0.0
        return met(strengthMet(durationMin, sets), weightKg, durationMin)
    }

    fun strengthMet(durationMin: Double, sets: Int): Double {
        if (durationMin <= 0.0 || sets <= 0) return 0.0
        val density = sets / durationMin
        return when {
            density < 0.25 -> 3.5
            density < 0.5 -> 5.0
            else -> 6.0
        }
    }

    fun met(mets: Double, weightKg: Double, minutes: Double): Double =
        mets * 3.5 * weightKg / 200.0 * minutes

    /**
     * Total de gasto exibido no Início: cardio sempre entra; musculação só quando
     * a preferência do usuário estiver habilitada.
     */
    fun totalExpenditure(strengthKcal: Double, cardioKcal: Double, includeStrength: Boolean): Double =
        (if (includeStrength) strengthKcal else 0.0) + cardioKcal

    private fun acsm(a: Double, b: Double, speedKmh: Double, grade: Double, weightKg: Double, minutes: Double): Double {
        val s = speedKmh * 1000.0 / 60.0
        val vo2 = a * s + b * s * grade + 3.5
        return vo2 * weightKg / 1000.0 * 5.0 * minutes
    }

    private fun cycling(watts: Double, weightKg: Double, minutes: Double): Double {
        val vo2 = 10.8 * watts / weightKg + 7.0
        return vo2 * weightKg / 1000.0 * 5.0 * minutes
    }

    private fun bikeMet(speedKmh: Double): Double = when {
        speedKmh < 16.0 -> 6.8
        speedKmh < 20.0 -> 8.0
        speedKmh < 24.0 -> 10.0
        else -> 12.0
    }
}
