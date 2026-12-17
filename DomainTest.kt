package com.fitalarm.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DomainTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    // 16/12/2026 é uma quarta-feira.
    private fun at(day: Int, hour: Int, minute: Int) = ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)

    @Test
    fun nextTrigger_skipsTimeAlreadyPassedToday() {
        val next = AlarmTime.nextTrigger(6, 30, Days.ALL, at(16, 7, 0))
        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 17), next!!.toLocalDate())
    }

    @Test
    fun nextTrigger_laterTodayStaysToday() {
        val next = AlarmTime.nextTrigger(6, 30, Days.ALL, at(16, 5, 0))!!
        assertEquals(LocalDate.of(2026, 12, 16), next.toLocalDate())
    }

    @Test
    fun nextTrigger_weekdaysSkipWeekend() {
        // Sexta 18/12 às 07:00 com alarme 06:30 de segunda a sexta -> segunda 21/12.
        val next = AlarmTime.nextTrigger(6, 30, Days.WEEKDAYS, at(18, 7, 0))!!
        assertEquals(LocalDate.of(2026, 12, 21), next.toLocalDate())
    }

    @Test
    fun nextTrigger_oneShotUsesNextOccurrence() {
        val next = AlarmTime.nextTrigger(6, 30, 0, at(16, 22, 0))!!
        assertEquals(LocalDate.of(2026, 12, 17), next.toLocalDate())
    }

    @Test
    fun challenge_encodeDecodeRoundTrip() {
        val steps = listOf(ChallengeStep(Exercise.PUSH_UP, 10), ChallengeStep(Exercise.PLANK, 30))
        assertEquals(steps, Challenge.decode(Challenge.encode(steps)))
    }

    @Test
    fun challenge_decodeIgnoresGarbage() {
        val steps = Challenge.decode("PUSH_UP:10,FOO:3,SQUAT:abc,SQUAT:-1,SIT_UP:5,")
        assertEquals(listOf(ChallengeStep(Exercise.PUSH_UP, 10), ChallengeStep(Exercise.SIT_UP, 5)), steps)
        assertNull(Exercise.fromName("FOO"))
    }

    @Test
    fun challenge_difficultyMapsRepsAndPlankSeconds() {
        val easy = Challenge.forDifficulty(listOf(Exercise.PLANK, Exercise.PUSH_UP), Difficulty.EASY)
        assertEquals(ChallengeStep(Exercise.PUSH_UP, 5), easy[0])
        assertEquals(ChallengeStep(Exercise.PLANK, 15), easy[1])
        val hard = Challenge.forDifficulty(listOf(Exercise.SQUAT, Exercise.PLANK), Difficulty.HARD)
        assertEquals(20, hard[0].target)
        assertEquals(60, hard[1].target)
    }

    @Test
    fun days_describe() {
        assertEquals("Uma vez", Days.describe(0))
        assertEquals("Todos os dias", Days.describe(Days.ALL))
        assertEquals("Dias úteis", Days.describe(Days.WEEKDAYS))
        assertEquals("Seg Qua", Days.describe(0b0000101))
    }
}
