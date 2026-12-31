package com.set.app

import com.set.app.ui.session.SessionPrefill
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionPrefillTest {

    @Test
    fun `com historico espelha exatamente a ultima sessao`() {
        // Última sessão fez 4 séries, embora a rotina peça 3 alvos diferentes.
        val sets = SessionPrefill.initialSets(
            targetSets = 3,
            targetReps = 10,
            targetWeight = 30.0,
            lastSets = listOf(12 to 40.0, 10 to 45.0, 8 to 50.0, 6 to 55.0)
        )
        assertEquals(4, sets.size)
        assertEquals(12 to 40.0, sets[0].reps to sets[0].weight)
        assertEquals(10 to 45.0, sets[1].reps to sets[1].weight)
        assertEquals(8 to 50.0, sets[2].reps to sets[2].weight)
        assertEquals(6 to 55.0, sets[3].reps to sets[3].weight)
        assertEquals(listOf(false, false, false, false), sets.map { it.done })
    }

    @Test
    fun `sem historico usa os alvos da rotina`() {
        val sets = SessionPrefill.initialSets(
            targetSets = 3,
            targetReps = 10,
            targetWeight = 30.0,
            lastSets = emptyList()
        )
        assertEquals(3, sets.size)
        sets.forEach {
            assertEquals(10, it.reps)
            assertEquals(30.0, it.weight, 0.0001)
            assertEquals(false, it.done)
        }
    }

    @Test
    fun `rotina sem series validas garante ao menos uma serie`() {
        val sets = SessionPrefill.initialSets(
            targetSets = 0,
            targetReps = 8,
            targetWeight = 20.0,
            lastSets = emptyList()
        )
        assertEquals(1, sets.size)
        assertEquals(8, sets[0].reps)
        assertEquals(20.0, sets[0].weight, 0.0001)
    }

    @Test
    fun `historico com uma serie unica prevalece sobre os alvos`() {
        val sets = SessionPrefill.initialSets(
            targetSets = 5,
            targetReps = 5,
            targetWeight = 100.0,
            lastSets = listOf(3 to 80.0)
        )
        assertEquals(1, sets.size)
        assertEquals(3, sets[0].reps)
        assertEquals(80.0, sets[0].weight, 0.0001)
    }
}
