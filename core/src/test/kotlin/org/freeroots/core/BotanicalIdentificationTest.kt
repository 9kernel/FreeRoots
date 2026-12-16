package org.freeroots.core

import org.junit.Assert.*
import org.junit.Test

class BotanicalIdentificationTest {
    private fun taxon(id: String, region: String) = Taxon(id, id, "Family", "Genus", emptyList(),
        emptyList(), setOf(region), "test", "test", "1")

    @Test fun ranksNormalizedImagesWithoutExcludingOtherRegions() {
        val index = TaxonIndex("r1", "crop", listOf(
            TaxonEmbedding(taxon("a", "south"), floatArrayOf(2f, 0f)),
            TaxonEmbedding(taxon("b", "north"), floatArrayOf(0f, 3f))))
        val results = index.suggest("r1", "crop", listOf(floatArrayOf(3f, 0f), floatArrayOf(1f, 0f)), region = "north")
        assertEquals(listOf("a", "b"), results.map { it.taxon.id })
        assertEquals(1.0, results.first().similarity, 1e-6)
        assertThrows(IllegalArgumentException::class.java) { index.suggest("r2", "crop", listOf(floatArrayOf(1f, 0f))) }
        assertThrows(IllegalArgumentException::class.java) { index.suggest("r1", "crop", listOf(floatArrayOf(0f, 0f))) }
        assertThrows(IllegalArgumentException::class.java) { index.suggest("r1", "crop", listOf(floatArrayOf(Float.NaN))) }
    }

    @Test fun rejectsDuplicateTaxaAndMismatchedDimensions() {
        val entry = TaxonEmbedding(taxon("a", "south"), floatArrayOf(1f))
        assertThrows(IllegalArgumentException::class.java) { TaxonIndex("r", "p", listOf(entry, entry)) }
        assertThrows(IllegalArgumentException::class.java) {
            TaxonIndex("r", "p", listOf(entry, TaxonEmbedding(taxon("b", "north"), floatArrayOf(1f, 2f))))
        }
    }
}
