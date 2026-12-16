package org.freeroots.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

class RoadRouteTest {
    private fun <T> immediate(block: suspend () -> T): T {
        var outcome: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<T>) { outcome = result }
        })
        return requireNotNull(outcome).getOrThrow()
    }

    @Test fun usesProviderDistancesAndRespectsRequestBudget() {
        val origin = Point(0.0, 0.0)
        val stops = listOf(Stop("A", Point(0.0, 0.01)), Stop("B", Point(0.0, 0.02)), Stop("C", Point(0.0, 0.03)))
        var calls = 0
        val result = immediate {
            optimizeRoadRoute(origin, stops, true, 4) { points ->
                calls++
                assertEquals(origin, points.last())
                if (points[1] == stops[0].point) listOf(origin, Point(1.0, 1.0)) + points.drop(1) else points
            }
        }
        assertNotNull(result)
        assertNotEquals(stops[0], result!!.stops.first())
        assertEquals(stops.toSet(), result.stops.toSet())
        assertTrue(calls <= 4)
        assertEquals(calls, result.evaluations)
    }

    @Test fun unavailableProviderLeavesNoRoadRoute() {
        val origin = Point(0.0, 0.0)
        assertNull(immediate { optimizeRoadRoute(origin, listOf(Stop("A", Point(0.0, 1.0))), false) { null } })
    }
}
