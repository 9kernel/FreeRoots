package org.freeroots.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Keeps the scheduled cadence and skips occurrences already past at completion. */
fun nextCareOccurrence(planned: LocalDate, completed: LocalDate, intervalDays: Long): LocalDate {
    require(intervalDays in 1..3650)
    val elapsed = ChronoUnit.DAYS.between(planned, completed).coerceAtLeast(0)
    return planned.plusDays((elapsed / intervalDays + 1) * intervalDays)
}
