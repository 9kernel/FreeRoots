package org.freeroots.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class CareRecurrenceTest {
    @Test fun preservesCadenceAndSkipsPastOccurrences() {
        val planned = LocalDate.parse("2026-12-01")
        assertEquals(LocalDate.parse("2026-12-08"), nextCareOccurrence(planned, planned, 7))
        assertEquals(LocalDate.parse("2026-12-22"), nextCareOccurrence(planned, LocalDate.parse("2026-12-17"), 7))
        assertEquals(LocalDate.parse("2026-12-08"), nextCareOccurrence(planned, planned.minusDays(2), 7))
        assertThrows(IllegalArgumentException::class.java) { nextCareOccurrence(planned, planned, 0) }
    }
}
