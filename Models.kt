package com.fitalarm.app.domain

import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

enum class Exercise(
    val title: String,
    val plural: String,
    val isHold: Boolean,
    val summary: String,
    val setupTip: String,
) {
    PUSH_UP(
        "Flexões", "flexões", false,
        "Corpo reto, cotovelos até 90°.",
        "Apoie o celular no chão, a uns 2 m, de lado para você. O corpo inteiro precisa aparecer.",
    ),
    SQUAT(
        "Agachamentos", "agachamentos", false,
        "Desça até os joelhos dobrarem 90°.",
        "Apoie o celular na altura da cintura, a uns 2 m. Corpo inteiro visível, de frente ou de lado.",
    ),
    JUMPING_JACK(
        "Polichinelos", "polichinelos", false,
        "Braços acima da cabeça e pernas abertas.",
        "Apoie o celular a uns 2 m, de frente para você, com o corpo inteiro visível.",
    ),
    SIT_UP(
        "Abdominais", "abdominais", false,
        "Deitado, suba o tronco até quase sentar.",
        "Apoie o celular no chão, de lado, mostrando o corpo deitado inteiro. Joelhos dobrados.",
    ),
    PLANK(
        "Prancha", "prancha", true,
        "Corpo alinhado, sem quadril caído.",
        "Apoie o celular no chão, de lado para você. O corpo inteiro precisa aparecer.",
    );

    companion object {
        fun fromName(name: String): Exercise? = entries.firstOrNull { it.name == name }
    }
}

enum class Difficulty(val title: String, val reps: Int) {
    EASY("Fácil", 5),
    MEDIUM("Médio", 10),
    HARD("Difícil", 20),
    CUSTOM("Personalizado", 0);

    companion object {
        fun fromName(name: String): Difficulty = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class AlarmIntensity(val title: String, val volume: Float, val rampSeconds: Int) {
    SOFT("Suave", 0.6f, 30),
    MEDIUM("Média", 0.85f, 12),
    STRONG("Forte", 1.0f, 0);

    companion object {
        fun fromName(name: String): AlarmIntensity = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

/** Uma etapa do desafio: repetições, ou segundos quando o exercício é de manutenção (prancha). */
data class ChallengeStep(val exercise: Exercise, val target: Int) {
    val label: String
        get() = if (exercise.isHold) "prancha de $target s" else "$target ${exercise.plural}"
}

data class StepResult(val exercise: Exercise, val amount: Int)

object Challenge {
    /** Prancha: cada "repetição" da dificuldade vale 3 s (fácil 15 s, médio 30 s, difícil 60 s). */
    const val PLANK_SECONDS_PER_REP = 3

    fun targetFor(exercise: Exercise, reps: Int): Int =
        if (exercise.isHold) reps * PLANK_SECONDS_PER_REP else reps

    fun defaultTarget(exercise: Exercise): Int = if (exercise.isHold) 30 else 10
    fun targetRange(exercise: Exercise): IntRange = if (exercise.isHold) 10..180 else 1..60
    fun targetStep(exercise: Exercise): Int = if (exercise.isHold) 5 else 1

    fun forDifficulty(exercises: List<Exercise>, difficulty: Difficulty): List<ChallengeStep> =
        exercises.sortedBy { it.ordinal }.map { ChallengeStep(it, targetFor(it, difficulty.reps)) }

    fun encode(steps: List<ChallengeStep>): String =
        steps.joinToString(",") { "${it.exercise.name}:${it.target}" }

    fun decode(spec: String): List<ChallengeStep> =
        spec.split(",").mapNotNull { part ->
            val bits = part.trim().split(":")
            if (bits.size != 2) return@mapNotNull null
            val exercise = Exercise.fromName(bits[0]) ?: return@mapNotNull null
            val target = bits[1].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            ChallengeStep(exercise, target)
        }

    fun describe(steps: List<ChallengeStep>): String =
        if (steps.isEmpty()) "Nenhum exercício" else steps.joinToString(", ") { it.label }
}

object Days {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000
    val labels = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
    val initials = listOf("S", "T", "Q", "Q", "S", "S", "D")

    fun describe(mask: Int): String = when (mask) {
        0 -> "Uma vez"
        ALL -> "Todos os dias"
        WEEKDAYS -> "Dias úteis"
        WEEKEND -> "Fins de semana"
        else -> labels.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.joinToString(" ")
    }
}

object ToneCatalog {
    const val CLASSIC = "builtin:classic"
    const val SIREN = "builtin:siren"
    const val PULSE = "builtin:pulse"
    const val SYSTEM = "system"
    const val URI_PREFIX = "uri:"
    const val DEFAULT = CLASSIC

    val builtin = listOf(
        CLASSIC to "Despertar clássico",
        SIREN to "Sirene",
        PULSE to "Pulso",
        SYSTEM to "Toque de alarme do sistema",
    )
}

object SessionMode {
    const val ALARM = "ALARM"
    const val PRACTICE = "PRACTICE"
}

object AlarmTime {
    fun nextTrigger(hour: Int, minute: Int, daysMask: Int, now: ZonedDateTime): ZonedDateTime? {
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val bit = 1 shl (date.dayOfWeek.value - 1)
            if (daysMask != 0 && (daysMask and bit) == 0) continue
            val candidate = ZonedDateTime.of(date, LocalTime.of(hour, minute), now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    fun clock(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

    fun relative(from: ZonedDateTime, to: ZonedDateTime): String {
        val minutes = Duration.between(from, to).toMinutes().coerceAtLeast(0)
        val days = minutes / (24 * 60)
        val hours = (minutes % (24 * 60)) / 60
        val mins = minutes % 60
        return when {
            minutes < 1 -> "em menos de 1 min"
            days > 0 -> "em $days d $hours h"
            hours > 0 -> "em $hours h $mins min"
            else -> "em $mins min"
        }
    }

    fun dayWord(from: ZonedDateTime, to: ZonedDateTime): String {
        val diff = java.time.temporal.ChronoUnit.DAYS.between(from.toLocalDate(), to.toLocalDate())
        return when (diff) {
            0L -> "Hoje"
            1L -> "Amanhã"
            else -> Days.labels[to.dayOfWeek.value - 1]
        }
    }
}
