package org.freeroots.core

import java.net.URI
import java.security.MessageDigest
import kotlin.math.sqrt

data class Taxon(
    val id: String, val scientific: String, val family: String, val genus: String,
    val synonyms: List<String>, val commonNames: List<String>, val distribution: Set<String>,
    val source: String, val license: String, val version: String
) {
    init {
        require(listOf(id, scientific, source, license, version).all(String::isNotBlank))
    }
}

data class BotanicalModelManifest(
    val id: String, val revision: String, val uri: URI, val bytes: Long, val sha256: String,
    val license: String, val format: String, val minimumMemoryBytes: Long, val preprocessing: String
) {
    init {
        require(listOf(id, revision, license, format, preprocessing).all(String::isNotBlank))
        require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null)
        require(bytes > 0 && minimumMemoryBytes > 0 && sha256.matches(Regex("[0-9a-f]{64}")))
    }

    fun verify(file: java.io.File): Boolean {
        if (!file.isFile || file.length() != bytes) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { stream ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == sha256
    }
}

interface BotanicalEncoder : AutoCloseable {
    val modelRevision: String
    val preprocessing: String
    fun encode(image: java.io.File): FloatArray
}

data class TaxonEmbedding(val taxon: Taxon, val vector: FloatArray)
data class IdentificationSuggestion(val taxon: Taxon, val similarity: Double)

class TaxonIndex(
    private val revision: String, private val preprocessing: String, entries: List<TaxonEmbedding>
) {
    private val entries = entries.map { TaxonEmbedding(it.taxon, normalized(it.vector)) }
    private val dimensions = this.entries.firstOrNull()?.vector?.size ?: 0

    init {
        require(revision.isNotBlank() && preprocessing.isNotBlank())
        require(this.entries.map { it.taxon.id }.distinct().size == this.entries.size)
        require(this.entries.all { it.vector.size == dimensions })
    }

    fun suggest(modelRevision: String, modelPreprocessing: String, images: List<FloatArray>,
        limit: Int = 5, region: String? = null): List<IdentificationSuggestion> {
        require(modelRevision == revision && modelPreprocessing == preprocessing)
        require(limit > 0 && images.isNotEmpty())
        if (entries.isEmpty()) return emptyList()
        val samples = images.map(::normalized)
        require(samples.all { it.size == dimensions })
        val mean = normalized(FloatArray(dimensions) { i -> samples.sumOf { it[i].toDouble() }.toFloat() })
        return entries.asSequence().map { entry ->
            val score = mean.indices.sumOf { mean[it].toDouble() * entry.vector[it] }
            IdentificationSuggestion(entry.taxon, score)
        }.sortedWith(compareByDescending<IdentificationSuggestion> { it.similarity }
            .thenByDescending { region != null && region in it.taxon.distribution }
            .thenBy { it.taxon.id }).take(limit).toList()
    }

    private fun normalized(vector: FloatArray): FloatArray {
        require(vector.isNotEmpty() && vector.all(Float::isFinite))
        val norm = sqrt(vector.sumOf { it.toDouble() * it })
        require(norm.isFinite() && norm > 0)
        return FloatArray(vector.size) { (vector[it] / norm).toFloat() }
    }
}
