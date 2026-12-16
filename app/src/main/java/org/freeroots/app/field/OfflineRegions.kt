package org.freeroots.app.field

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.freeroots.app.data.newId
import org.freeroots.core.Point
import org.freeroots.core.SearchBounds
import org.freeroots.core.TileRegion
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

@Serializable
data class OfflineRegion(val id: String, val name: String, val south: Double, val north: Double, val west: Double, val east: Double,
    val minZoom: Int, val maxZoom: Int, val bytes: Long, val imported: Boolean) {
    fun area() = TileRegion(SearchBounds(south, north, west, east), minZoom, maxZoom)
    fun center() = Point((south + north) / 2, if (west <= east) (west + east) / 2 else ((west + east) / 2 + 360) % 360 - 180)
}

class OfflineRegions(context: Context) {
    private val root = File(context.filesDir, "regions")
    private val resolver = context.contentResolver
    private fun file(id: String) = File(File(root, id), "map.mbtiles")

    suspend fun list(): List<OfflineRegion> = withContext(Dispatchers.IO) {
        root.listFiles().orEmpty().mapNotNull { directory ->
            runCatching { Json.decodeFromString<OfflineRegion>(File(directory, "region.json").readText()) }
                .getOrNull()?.takeIf { it.id == directory.name && file(it.id).isFile }
        }.sortedBy(OfflineRegion::name)
    }

    suspend fun delete(region: OfflineRegion) = withContext(Dispatchers.IO) {
        sharedLock.withLock { File(root, region.id).deleteRecursively() }
    }

    suspend fun download(name: String, area: TileRegion, replace: OfflineRegion? = null,
        progress: suspend (Int, Int) -> Unit): OfflineRegion = withContext(Dispatchers.IO) {
        sharedLock.withLock {
            val tiles = area.tiles().take(MAX_TILES + 1).toList()
            require(tiles.size in 1..MAX_TILES && name.isNotBlank())
            val template = styleUrl()
            val id = newId()
            val folder = File(root, id).apply { mkdirs() }
            try {
                val dbFile = file(id)
                var total = 0L
                SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { database ->
                    database.execSQL("CREATE TABLE metadata(name TEXT PRIMARY KEY, value TEXT)")
                    database.execSQL("CREATE TABLE tiles(zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB, PRIMARY KEY(zoom_level,tile_column,tile_row))")
                    database.execSQL("INSERT INTO metadata VALUES('name', ?),('format','pbf'),('minzoom',?),('maxzoom',?),('bounds',?)",
                        arrayOf(name, area.minZoom.toString(), area.maxZoom.toString(),
                            with(area.bounds) { "$west,$south,$east,$north" }))
                    database.beginTransaction()
                    try {
                        for ((index, tile) in tiles.withIndex()) {
                            ensureActive()
                            val url = template.replace("{z}", tile.zoom.toString()).replace("{x}", tile.x.toString())
                                .replace("{y}", tile.y.toString())
                            val entry = request(url, minOf(MAX_BYTES - total, 3_000_000).toInt())
                            total += entry.size
                            if (entry.isNotEmpty()) database.execSQL("INSERT INTO tiles VALUES (?, ?, ?, ?)",
                                arrayOf(tile.zoom, tile.x, (1 shl tile.zoom) - 1 - tile.y, entry))
                            progress(index + 1, tiles.size)
                        }
                        database.setTransactionSuccessful()
                    } finally {
                        database.endTransaction()
                    }
                }
                val region = with(area.bounds) { OfflineRegion(id, name, south, north, west, east, area.minZoom, area.maxZoom, dbFile.length(), false) }
                File(folder, "region.json").writeText(Json.encodeToString(region))
                if (replace != null) File(root, replace.id).deleteRecursively()
                region
            } catch (error: Exception) {
                folder.deleteRecursively()
                throw error
            }
        }
    }

    suspend fun import(name: String, uri: Uri): OfflineRegion = withContext(Dispatchers.IO) {
        sharedLock.withLock {
            val id = newId()
            val folder = File(root, id).apply { mkdirs() }
            try {
                val target = file(id)
                resolver.openInputStream(uri)?.use { source ->
                    target.outputStream().use { output ->
                        var total = 0L
                        val buffer = ByteArray(32_768)
                        while (true) {
                            ensureActive()
                            val size = source.read(buffer)
                            if (size < 0) break
                            total += size
                            require(total <= 200_000_000)
                            output.write(buffer, 0, size)
                        }
                    }
                } ?: error("File unavailable")
                val metadata = SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
                    database.rawQuery("SELECT name, value FROM metadata WHERE name IN ('format','bounds','minzoom','maxzoom')", null).use {
                        buildMap { while (it.moveToNext()) put(it.getString(0), it.getString(1)) }
                    }.also {
                        database.rawQuery("SELECT zoom_level, tile_column, tile_row, length(tile_data) FROM tiles LIMIT 1", null)
                            .use { tile -> require(tile.moveToFirst() && tile.getLong(3) in 1..10_000_000) }
                    }
                }
                require(metadata["format"] in setOf("png", "jpg", "jpeg", "webp"))
                val bounds = metadata["bounds"]?.split(',')?.map(String::toDouble) ?: listOf(-180.0, -85.0, 180.0, 85.0)
                require(bounds.size == 4)
                val region = OfflineRegion(id, name.take(200), bounds[1], bounds[3], bounds[0], bounds[2],
                    metadata["minzoom"]?.toIntOrNull() ?: 0, metadata["maxzoom"]?.toIntOrNull() ?: 18, target.length(), true)
                require(region.south in -90.0..90.0 && region.north in region.south..90.0 &&
                    region.west in -180.0..180.0 && region.east in -180.0..180.0 &&
                    region.minZoom in 0..22 && region.maxZoom in region.minZoom..22)
                File(folder, "region.json").writeText(Json.encodeToString(region))
                region
            } catch (error: Exception) {
                folder.deleteRecursively()
                throw error
            }
        }
    }

    fun style(region: OfflineRegion, dark: Boolean): String {
        val uri = JsonPrimitive("mbtiles://${file(region.id).absolutePath}")
        val paper = if (dark) "#203128" else "#eee8d7"
        val background = """{"id":"paper","type":"background","paint":{"background-color":"$paper"}}"""
        val raster = if (region.imported) "raster" else "vector"
        val overlay = if (region.imported) """{"id":"tiles","type":"raster","source":"region"}""" else {
            val water = if (dark) "#32566b" else "#A3C8D5"
            val land = if (dark) "#2d4634" else "#C4D5AE"
            val roads = if (dark) "#B3AD95" else "#867962"
            """{"id":"land","type":"fill","source":"region","source-layer":"landcover","paint":{"fill-color":"$land"}},
               {"id":"water","type":"fill","source":"region","source-layer":"water","paint":{"fill-color":"$water"}},
               {"id":"road","type":"line","source":"region","source-layer":"transportation","paint":{"line-color":"$roads","line-width":1}}"""
        }
        return """{"version":8,"sources":{"region":{"type":"$raster","url":$uri,"tileSize":256}},"layers":[$background,$overlay]}"""
    }

    private fun styleUrl(): String {
        val metadata = Json.parseToJsonElement(request("https://tiles.openfreemap.org/planet", 200_000).decodeToString()).jsonObject
        val template = metadata.getValue("tiles").jsonArray.first().jsonPrimitive.content
        val prefix = "https://tiles.openfreemap.org/planet/"
        val suffix = "/{z}/{x}/{y}.pbf"
        require(template.startsWith(prefix) && template.endsWith(suffix))
        require(VERSION.matches(template.removePrefix(prefix).removeSuffix(suffix)))
        return template
    }

    private fun request(url: String, limit: Int): ByteArray {
        require(limit > 0)
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "FreeRoots-Android/0.1 (org.freeroots.app)")
        connection.setRequestProperty("Accept-Encoding", "gzip")
        try {
            if (connection.responseCode in listOf(204, 404)) return byteArrayOf()
            require(connection.responseCode == 200)
            val headerGzip = connection.contentEncoding.equals("gzip", true)
            return connection.inputStream.use { stream ->
                if (url.endsWith("/planet") && headerGzip) GZIPInputStream(stream).use { read(it, limit) }
                else read(stream, limit)
            }
        } finally { connection.disconnect() }
    }

    private fun read(input: InputStream, limit: Int): ByteArray {
        val bytes = input.readBytesBounded(limit)
        return bytes
    }

    companion object {
        const val MAX_TILES = 3000
        private const val MAX_BYTES = 50_000_000L
        private val sharedLock = Mutex()
        private val VERSION = Regex("[A-Za-z0-9_-]+")
    }
}

private fun InputStream.readBytesBounded(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16_384)
    while (true) {
        val read = read(buffer, 0, minOf(buffer.size, limit - output.size() + 1))
        if (read < 0) return output.toByteArray()
        require(output.size() + read <= limit)
        output.write(buffer, 0, read)
    }
}
