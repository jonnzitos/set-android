package com.set.app

import com.set.app.domain.Calories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaloriesTest {

    @Test
    fun `esteira caminhando 6 km-h 60 min 80 kg segue ACSM`() {
        // VO2 = 0,1*100 + 1,8*100*0 + 3,5 = 13,5 mL/kg/min
        // kcal/min = 13,5 * 80 / 1000 * 5 = 5,4 -> 60 min = 324
        val result = Calories.cardio(Calories.TYPE_TREADMILL, 60.0, 80.0, 6.0, 0.0)
        assertEquals(324.0, result.kcal, 0.01)
        assertTrue(result.method.contains("caminhada"))
    }

    @Test
    fun `esteira correndo 10 km-h 60 min 80 kg usa equacao de corrida`() {
        // VO2 = 0,2*166,667 + 3,5 = 36,833 -> kcal/min = 14,733 -> 60 min = 884
        val result = Calories.cardio(Calories.TYPE_TREADMILL, 60.0, 80.0, 10.0, 0.0)
        assertEquals(884.0, result.kcal, 0.5)
        assertTrue(result.method.contains("corrida"))
    }

    @Test
    fun `inclinacao aumenta o gasto na esteira`() {
        val flat = Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 80.0, 10.0, 0.0).kcal
        val inclined = Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 80.0, 10.0, 5.0).kcal
        assertTrue(inclined > flat)
        // VO2 = 33,333 + 0,9*166,667*0,05 + 3,5 = 44,333 -> kcal/min = 17,733 -> 30 min = 532
        assertEquals(532.0, inclined, 0.5)
    }

    @Test
    fun `peso maior gasta mais`() {
        val light = Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 60.0, 8.0, 0.0).kcal
        val heavy = Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 100.0, 8.0, 0.0).kcal
        assertTrue(heavy > light)
    }

    @Test
    fun `sem peso ou sem duracao retorna estimativa invalida`() {
        assertFalse(Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 0.0, 8.0, 0.0).valid)
        assertFalse(Calories.cardio(Calories.TYPE_TREADMILL, 0.0, 80.0, 8.0, 0.0).valid)
        assertFalse(Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 80.0, 0.0, 0.0).valid)
    }

    @Test
    fun `esteira sem velocidade informa o campo faltante`() {
        val result = Calories.cardio(Calories.TYPE_TREADMILL, 30.0, 80.0, null, 0.0)
        assertFalse(result.valid)
        assertTrue(result.method.contains("velocidade"))
    }

    @Test
    fun `eliptico usa MET 5`() {
        // 5 * 3,5 * 70 / 200 * 30 = 183,75
        val result = Calories.cardio(Calories.TYPE_ELLIPTICAL, 30.0, 70.0, null, null)
        assertEquals(183.75, result.kcal, 0.01)
    }

    @Test
    fun `bicicleta sem velocidade usa MET moderado`() {
        val result = Calories.cardio(Calories.TYPE_BIKE, 60.0, 80.0, null, null)
        assertEquals(Calories.met(6.8, 80.0, 60.0), result.kcal, 0.01)
    }

    @Test
    fun `musculacao escala o MET pela densidade de series`() {
        // 18 séries em 60 min -> 0,3 séries/min -> MET 5,0
        assertEquals(5.0, Calories.strengthMet(60.0, 18), 0.0001)
        assertEquals(3.5, Calories.strengthMet(60.0, 6), 0.0001)
        assertEquals(6.0, Calories.strengthMet(40.0, 30), 0.0001)
        // 5,0 * 3,5 * 80 / 200 * 60 = 420
        assertEquals(420.0, Calories.strength(60.0, 18, 80.0), 0.01)
    }

    @Test
    fun `musculacao sem series ou sem peso zera`() {
        assertEquals(0.0, Calories.strength(60.0, 0, 80.0), 0.0001)
        assertEquals(0.0, Calories.strength(60.0, 10, 0.0), 0.0001)
    }

    @Test
    fun `total de gasto inclui musculacao apenas quando habilitado`() {
        assertEquals(300.0, Calories.totalExpenditure(120.0, 180.0, includeStrength = true), 0.0001)
        assertEquals(180.0, Calories.totalExpenditure(120.0, 180.0, includeStrength = false), 0.0001)
        // cardio continua independente da preferencia
        assertEquals(180.0, Calories.totalExpenditure(0.0, 180.0, includeStrength = false), 0.0001)
        assertEquals(180.0, Calories.totalExpenditure(0.0, 180.0, includeStrength = true), 0.0001)
    }
}
