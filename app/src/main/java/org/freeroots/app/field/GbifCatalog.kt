package org.freeroots.app.field

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import org.freeroots.app.data.Species
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

object GbifCatalog {
    suspend fun suggest(name: String): List<Species> = withContext(Dispatchers.IO) {
        require(name.length in 2..120)
        val query = "q=" + java.net.URLEncoder.encode(name, "UTF-8") + "&higherTaxonKey=6&limit=15"
        val url = URI("https", "api.gbif.org", "/v1/species/suggest", null).toASCIIString() + "?" + query
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "FreeRoots-Android/0.1")
        try {
            require(connection.responseCode == 200)
            val output = StringBuilder()
            connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(8192)
                while (true) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    require(output.length + read <= 200_000)
                    output.append(buffer, 0, read)
                }
            }
            Json.parseToJsonElement(output.toString()).jsonArray.mapNotNull { entry ->
                val item = entry.jsonObject
                fun value(key: String) = item[key]?.jsonPrimitive?.contentOrNull.orEmpty()
                val taxon = value("key").takeIf(String::isNotBlank) ?: return@mapNotNull null
                val scientific = value("canonicalName").ifBlank { value("scientificName") }.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                Species(id = UUID.nameUUIDFromBytes("GBIF:$taxon".toByteArray()).toString(), scientific = scientific,
                    common = "", family = value("family"), genus = value("genus"), source = "GBIF:$taxon")
            }
        } finally { connection.disconnect() }
    }
}
