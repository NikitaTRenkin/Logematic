package com.example.logematic.ui.timing

/** Один записанный интервал. Отсутствие значения не считается логическим нулем. */
internal data class TimingInterval(
    val level: Boolean?,
    val transitionFrom: Boolean?,
)

internal fun timingIntervals(samples: List<Boolean?>): List<TimingInterval> =
    samples.mapIndexed { index, level ->
        val previous = samples.getOrNull(index - 1)
        TimingInterval(level, previous?.takeIf { level != null && it != level })
    }
