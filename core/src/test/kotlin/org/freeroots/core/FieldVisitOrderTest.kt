package org.freeroots.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FieldVisitOrderTest {
    @Test fun ordersFromPositionAcrossAntimeridianAndKeepsDuplicateLocations() {
        val stops = listOf(
            Stop("far", Point(0.0, 179.0)),
            Stop("near", Point(0.0, -179.99)),
            Stop("same", Point(0.0, -179.99)),
            Stop("middle", Point(0.0, -179.9))
        )
        val ordered = fieldVisitOrder(Point(0.0, 179.99), stops)
        assertEquals(setOf("near", "same"), ordered.take(2).map { it.id }.toSet())
        assertEquals(listOf("middle", "far"), ordered.drop(2).map { it.id })
        assertEquals(emptyList<Stop>(), fieldVisitOrder(Point(0.0, 0.0), emptyList()))
    }
}
