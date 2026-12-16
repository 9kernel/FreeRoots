package org.freeroots.core

import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class FieldMathTest {
    @Test fun rejectsInvalidCoordinates() {
        for ((lat, lon) in listOf(91.0 to 0.0, 0.0 to -181.0, Double.NaN to 0.0, 0.0 to Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { Point(lat, lon) }
        }
    }

    @Test fun distanceAndBearing() {
        val from = Point(0.0, 0.0)
        assertEquals(0.0, from.distanceTo(from), 0.001)
        assertEquals(111_195.0, from.distanceTo(Point(0.0, 1.0)), 0.2)
        assertEquals(90.0, from.bearingTo(Point(0.0, 1.0)), 0.001)
        assertEquals(270.0, from.bearingTo(Point(0.0, -1.0)), 0.001)
        assertEquals(0.0, from.bearingTo(Point(1.0, 0.0)), 0.001)
        assertEquals(180.0, from.bearingTo(Point(-1.0, 0.0)), 0.001)
        assertEquals(20_015_114.4, from.distanceTo(Point(0.0, 180.0)), 0.2)
    }

    @Test fun boundingBoxCrossesAntimeridian() {
        val origin = Point(0.0, 179.998)
        val bounds = origin.bounds(1000.0)
        assertTrue(bounds.west > bounds.east)
        assertTrue(Point(0.0, -179.999).distanceTo(origin) < 1000.0)
        assertEquals(-180.0, Point(89.99, 3.0).bounds(10_000.0).west, 0.0)
        assertEquals(180.0, Point(-89.99, 3.0).bounds(10_000.0).east, 0.0)
        assertThrows(IllegalArgumentException::class.java) { origin.bounds(-1.0) }
    }

    @Test fun routeKeepsStopsAndHandlesOpenAndClosedLoops() {
        val origin = Point(0.0, 0.0)
        val stops = listOf(Stop("c", Point(0.0, 0.03)), Stop("a", Point(0.0, 0.01)), Stop("b", Point(0.0, 0.02)))
        for (closed in listOf(false, true)) {
            val planned = optimizeRoute(origin, stops, closed)
            assertEquals(stops.toSet(), planned.toSet())
            assertTrue(routeLength(origin, planned, closed) <= routeLength(origin, stops, closed))
        }
        assertEquals(0.0, routeLength(origin, emptyList(), true), 0.0)
        assertEquals(emptyList<Stop>(), optimizeRoute(origin, emptyList(), false))
        assertTrue(routeLength(origin, stops, true) > routeLength(origin, stops, false))
    }

    @Test fun twoOptImprovesNearestNeighbourOnOpenRoute() {
        val origin = Point(0.0, 0.0)
        val stops = listOf(
            Stop("A", Point(0.04, 0.01)), Stop("B", Point(0.08, 0.04)), Stop("C", Point(0.09, -0.01)),
            Stop("D", Point(-0.02, 0.05)), Stop("E", Point(-0.09, -0.04))
        )
        assertTrue(routeLength(origin, optimizeRoute(origin, stops, false), false) < routeLength(origin, stops, false))
    }

    @Test fun wateringHandlesIntervalWeekdaySuspensionAndEnd() {
        val monday = LocalDate.of(2026, 12, 14)
        assertEquals(monday.plusDays(3), WaterRule(3).nextAfter(monday))
        assertEquals(monday.plusDays(2), WaterRule(1, setOf(DayOfWeek.WEDNESDAY)).nextAfter(monday))
        assertEquals(monday.plusDays(9), WaterRule(1, setOf(DayOfWeek.WEDNESDAY),
            suspendedUntil = monday.plusDays(3)).nextAfter(monday))
        assertNull(WaterRule(7, end = monday.plusDays(2)).nextAfter(monday))
        assertThrows(IllegalArgumentException::class.java) { WaterRule(0) }
    }

    @Test fun survivalUsesConfirmedLivingAndDead() {
        assertNull(survivalRate(0, 0))
        assertEquals(0.75, requireNotNull(survivalRate(3, 1)), 0.0)
        assertThrows(IllegalArgumentException::class.java) { survivalRate(-1, 0) }
    }
}
