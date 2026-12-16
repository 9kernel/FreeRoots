package org.freeroots.core

import org.junit.Assert.*
import org.junit.Test

class TileAndUnitsTest {
    @Test fun spansDatelineWithoutRepeatingTiles() {
        val tiles = TileRegion(SearchBounds(-0.01, 0.01, 179.99, -179.99), 0, 2).tiles().toList()
        assertEquals(tiles.size, tiles.toSet().size)
        assertEquals(Tile(0, 0, 0), tiles.first())
        assertTrue(tiles.any { it.zoom == 2 && it.x == 3 })
        assertTrue(tiles.any { it.zoom == 2 && it.x == 0 })
        assertThrows(IllegalArgumentException::class.java) { TileRegion(SearchBounds(-1.0, 1.0, 0.0, 1.0), 8, 15) }
    }

    @Test fun wholeWorldAndInvalidTileBounds() {
        assertEquals(1, TileRegion(SearchBounds(-60.0, 60.0, 75.0, -75.0), 0, 0).tiles().count())
        assertEquals(16, TileRegion(SearchBounds(-85.0, 85.0, -180.0, 180.0), 2, 2).tiles().count())
        assertThrows(IllegalArgumentException::class.java) {
            TileRegion(SearchBounds(91.0, 92.0, 0.0, 1.0), 0, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TileRegion(SearchBounds(-30.0, 20.0, -181.0, 1.0), 0, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TileRegion(SearchBounds(-30.0, 20.0, 0.0, 181.0), 0, 1)
        }
    }

    @Test fun conversionRoundTripsAndHandlesTemperatureOffsets() {
        Measure.entries.forEach { assertEquals(20.0, it.toBase(it.fromBase(20.0)), 1e-10) }
        assertEquals(0.0, Measure.FAHRENHEIT.toBase(32.0), 0.001)
        assertEquals(3.785411784, Measure.US_GALLON.toBase(1.0), 1e-9)
        assertEquals(4.54609, Measure.IMPERIAL_GALLON.toBase(1.0), 1e-9)
        assertEquals(2.54, Measure.INCH.toBase(1.0), 1e-9)
    }
}
