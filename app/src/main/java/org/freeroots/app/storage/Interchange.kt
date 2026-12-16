package org.freeroots.app.storage

import android.util.Xml
import kotlinx.serialization.json.*
import org.freeroots.app.data.Health
import org.freeroots.app.data.Tree
import org.freeroots.app.data.validate
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.LocalDate
import java.util.UUID

internal object Interchange {
    fun trees(format: ExportFormat, text: String): List<Tree> =
        when (format) {
            ExportFormat.CSV -> csvTrees(text.removePrefix("\uFEFF"))
            ExportFormat.GEOJSON -> geoJsonTrees(text)
            ExportFormat.GPX, ExportFormat.KML -> xmlTrees(text, format == ExportFormat.GPX)
            ExportFormat.JSON -> error("JSON inventory uses the snapshot schema")
        }.also { records -> records.forEach(::validate) }

    private fun create(id: String?, name: String?, scientific: String?, latitude: Double?, longitude: Double?, date: String?,
        notes: String?, health: String?): Tree {
        require((latitude == null) == (longitude == null))
        val label = name?.trim()?.takeIf(String::isNotBlank) ?: scientific?.trim()?.takeIf(String::isNotBlank)
            ?: requireNotNull(latitude?.let { "$it, $longitude" })
        val identity = id?.let { runCatching { UUID.fromString(it).toString() }.getOrNull() }
            ?: UUID.nameUUIDFromBytes(listOf(id.orEmpty(), label, scientific.orEmpty(), latitude, longitude, date.orEmpty())
                .joinToString("\u001F").toByteArray(Charsets.UTF_8)).toString()
        return Tree(id = identity, name = label, common = "", scientific = scientific.orEmpty(), latitude = latitude, longitude = longitude,
            date = date?.takeIf(String::isNotBlank)?.let { LocalDate.parse(it).toString() } ?: LocalDate.now().toString(),
            notes = notes.orEmpty(), health = Health.entries.firstOrNull { it.name.equals(health, true) } ?: Health.UNKNOWN)
    }

    private fun geoJsonTrees(text: String): List<Tree> {
        val root = Json.parseToJsonElement(text).jsonObject
        require(root.getValue("type").jsonPrimitive.content == "FeatureCollection")
        return root.getValue("features").jsonArray.mapNotNull { item ->
            val feature = item.jsonObject
            val properties = feature["properties"] as? JsonObject ?: JsonObject(emptyMap())
            fun value(name: String) = (properties[name] as? JsonPrimitive)?.contentOrNull
            val geometry = feature["geometry"] as? JsonObject
            val where = if (geometry == null) null else {
                if (geometry.getValue("type").jsonPrimitive.content != "Point") return@mapNotNull null
                geometry.getValue("coordinates").jsonArray
            }
            create((feature["id"] as? JsonPrimitive)?.contentOrNull, value("name"), value("scientific"),
                where?.get(1)?.jsonPrimitive?.double, where?.get(0)?.jsonPrimitive?.double,
                value("date"), value("notes"), value("health"))
        }
    }

    private fun csvTrees(text: String): List<Tree> {
        val rows = csvRows(text).iterator()
        require(rows.hasNext())
        val header = rows.next()
        require(header.toSet().size == header.size && "name" in header)
        return buildList {
            while (rows.hasNext()) {
                val row = rows.next()
                if (row.size == 1 && row[0].isBlank()) continue
                require(row.size == header.size)
                val fields = header.zip(row).toMap()
                fun decimal(name: String) = fields[name]?.takeIf(String::isNotBlank)?.toDouble()
                add(create(fields["id"], fields["name"], fields["scientific"], decimal("latitude"), decimal("longitude"),
                    fields["date"], fields["notes"], fields["health"]))
            }
        }
    }

    private fun csvRows(text: String): Sequence<List<String>> = sequence {
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var closed = false
        var index = 0
        fun end() {
            row.add(field.toString())
            field.clear()
            closed = false
        }
        while (index < text.length) {
            val character = text[index++]
            when {
                quoted && character == '"' && text.getOrNull(index) == '"' -> { field.append('"'); index++ }
                quoted && character == '"' -> { quoted = false; closed = true }
                quoted -> field.append(character)
                character == ',' -> end()
                character == '\r' || character == '\n' -> {
                    if (character == '\r' && text.getOrNull(index) == '\n') index++
                    end()
                    yield(row.toList())
                    row.clear()
                }
                character == '"' && field.isEmpty() && !closed -> quoted = true
                else -> { require(!closed && character != '"'); field.append(character) }
            }
        }
        require(!quoted)
        if (field.isNotEmpty() || row.isNotEmpty() || closed) {
            end()
            yield(row.toList())
        }
    }

    private data class Waypoint(var name: String? = null, var notes: String? = null, var latitude: Double? = null,
        var longitude: Double? = null, var nonPoint: Boolean = false)

    private fun xmlTrees(text: String, gpx: Boolean): List<Tree> = buildList {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(StringReader(text))
        }
        val container = if (gpx) "wpt" else "Placemark"
        var current: Waypoint? = null
        while (true) {
            val event = parser.nextToken()
            require(event != XmlPullParser.DOCDECL)
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.START_TAG && parser.depth == 1) require(parser.name == if (gpx) "gpx" else "kml")
            if (event == XmlPullParser.START_TAG) when (parser.name) {
                container -> {
                    current = if (gpx) Waypoint(latitude = parser.getAttributeValue(null, "lat").toDouble(),
                        longitude = parser.getAttributeValue(null, "lon").toDouble()) else Waypoint()
                }
                "name" -> if (current != null) current.name = parser.nextText()
                "desc", "description" -> if (current != null) current.notes = parser.nextText()
                "LineString", "Polygon", "MultiGeometry" -> if (current != null) current.nonPoint = true
                "coordinates" -> if (current != null && !current.nonPoint) {
                    val coordinates = parser.nextText().trim().split(',')
                    require(coordinates.size in 2..3)
                    current.longitude = coordinates[0].toDouble()
                    current.latitude = coordinates[1].toDouble()
                }
            }
            if (event == XmlPullParser.END_TAG && parser.name == container) {
                current?.takeIf { it.latitude != null && !it.nonPoint }?.let {
                    add(create(null, it.name, null, it.latitude, it.longitude, null, it.notes, null))
                }
                current = null
            }
        }
    }
}
