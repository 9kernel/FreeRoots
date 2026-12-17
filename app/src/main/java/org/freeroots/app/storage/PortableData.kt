package org.freeroots.app.storage

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import org.freeroots.app.data.*
import org.freeroots.core.Point
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class InventorySnapshot(
    val version: Int = 5, val trees: List<Tree>, val projects: List<Project>, val areas: List<PlantingArea>,
    val batches: List<PlantingBatch>, val species: List<Species>, val events: List<CareEvent>,
    val plans: List<ActivityPlan>, val photos: List<Photo>, val routePoints: List<RoutePoint> = emptyList(),
    val audio: List<AudioNote> = emptyList(), val stations: List<PhotoStation> = emptyList(),
    val stationPhotos: List<StationPhoto> = emptyList(), val groups: List<TreeGroup> = emptyList(),
    val groupMembers: List<TreeGroupMember> = emptyList()
)

enum class ExportFormat(val extension: String) { JSON("json"), CSV("csv"), GEOJSON("geojson"), KML("kml"), GPX("gpx") }

class PortableData(private val context: Context, private val database: InventoryDatabase) {
    private val json = Json { encodeDefaults = true }
    private val dao = database.inventory()
    private val photos = PhotoFiles(context, database)

    private fun audioFile(id: String) = File(File(context.filesDir, "audio"), "$id.m4a")

    private suspend fun snapshot(includePhotos: Boolean, includeAudio: Boolean = false) = database.withTransaction {
        InventorySnapshot(trees = dao.allTrees(), projects = dao.projects(), areas = dao.areas(),
            batches = dao.allBatches(), species = dao.allSpecies(), events = dao.allEvents(), plans = dao.allPlans(),
            photos = if (includePhotos) dao.allPhotos() else emptyList(), routePoints = dao.routePoints(),
            audio = if (includeAudio) dao.allAudio() else emptyList(), stations = dao.photoStations(),
            stationPhotos = if (includePhotos) dao.allStationPhotos() else emptyList(),
            groups = dao.allTreeGroups(), groupMembers = dao.allGroupMembers())
    }

    suspend fun backup(uri: Uri, includePhotos: Boolean, password: CharArray?, includeAudio: Boolean = true) = withContext(Dispatchers.IO) {
        val data = snapshot(includePhotos, includeAudio)
        val stage = File.createTempFile("snapshot", ".zip", context.cacheDir)
        try {
            val inventory = json.encodeToString(data).toByteArray(Charsets.UTF_8)
            require(inventory.size <= MAX_INVENTORY_BYTES)
            val mediaFiles = data.photos.map { "photos/${it.id}.jpg" to photos.image(it.id) } +
                data.audio.map { "audio/${it.id}.m4a" to audioFile(it.id) }
            require(mediaFiles.size + 3 <= MAX_ENTRIES)
            require(mediaFiles.all { (name, file) ->
                file.isFile && file.length() in 1..if (name.startsWith("photos/")) MAX_IMAGE_BYTES else MAX_AUDIO_BYTES
            })
            require(inventory.size + mediaFiles.sumOf { it.second.length() } <= ARCHIVE_LIMIT - 16_004_096)
            val sums = linkedMapOf<String, String>()
            ZipOutputStream(stage.outputStream().buffered()).use { zip ->
                fun write(name: String, stream: InputStream) {
                    val sha = MessageDigest.getInstance("SHA-256")
                    zip.putNextEntry(ZipEntry(name))
                    stream.use { java.security.DigestInputStream(it, sha).copyTo(zip) }
                    zip.closeEntry()
                    sums[name] = sha.digest().toHex()
                }
                write("manifest.json", """{"format":"freeroots","version":1}""".byteInputStream())
                write("database/inventory.json", inventory.inputStream())
                mediaFiles.forEach { (name, file) -> write(name, file.inputStream()) }
                zip.putNextEntry(ZipEntry("checksums.json"))
                zip.write(json.encodeToString(sums).toByteArray())
                zip.closeEntry()
            }
            require(password == null || stage.length() <= CRYPTO_LIMIT)
            output(uri).use { target ->
                stage.inputStream().use { source ->
                    if (password == null) source.copyTo(target) else crypt(source, target, password, true)
                }
            }
        } finally {
            stage.delete()
            password?.fill('\u0000')
        }
    }

    suspend fun restore(uri: Uri, password: CharArray?): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val staging = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "restore").toFile()
        try {
            val entries = linkedMapOf<String, File>()
            input(uri).buffered().use { raw ->
                raw.mark(MAGIC.size)
                val encrypted = raw.readNBytesCompat(MAGIC.size).contentEquals(MAGIC)
                raw.reset()
                if (encrypted) {
                    require(password != null)
                    val plain = File(staging, "decoded")
                    plain.outputStream().use { crypt(raw, it, password, false) }
                    plain.inputStream().use { unzip(it, staging, entries) }
                    plain.delete()
                } else {
                    unzip(raw, staging, entries)
                }
            }
            val manifest = json.parseToJsonElement(entries.getValue("manifest.json").readText())
            require(manifest == json.parseToJsonElement("""{"format":"freeroots","version":1}"""))
            val hashes = json.decodeFromString<Map<String, String>>(entries.getValue("checksums.json").readText())
            require(hashes.keys == entries.keys - "checksums.json")
            hashes.forEach { (name, hash) ->
                val digest = MessageDigest.getInstance("SHA-256")
                entries.getValue(name).inputStream().use { stream ->
                    java.security.DigestInputStream(stream, digest).copyTo(Discard)
                }
                require(hash == digest.digest().toHex())
            }
            val data = json.decodeFromString<InventorySnapshot>(entries.getValue("database/inventory.json").readText())
            require(entries.keys.filter { it.startsWith("photos/") }.toSet() == data.photos.map { "photos/${it.id}.jpg" }.toSet())
            require(entries.keys.filter { it.startsWith("audio/") }.toSet() == data.audio.map { "audio/${it.id}.m4a" }.toSet())
            merge(data, entries)
        } finally {
            staging.deleteRecursively()
            password?.fill('\u0000')
        }
    }

    private fun unzip(source: InputStream, staging: File, entries: MutableMap<String, File>) {
        var totalBytes = 0L
        ZipInputStream(source.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && entries.size < MAX_ENTRIES && entry.name !in entries)
                val limit = when {
                    entry.name == "manifest.json" -> 4096L
                    entry.name == "checksums.json" -> 16_000_000L
                    entry.name == "database/inventory.json" -> MAX_INVENTORY_BYTES
                    PHOTO_PATH.matches(entry.name) -> MAX_IMAGE_BYTES
                    AUDIO_PATH.matches(entry.name) -> MAX_AUDIO_BYTES
                    else -> throw IOException("Unexpected archive entry")
                }
                val target = File(staging, "item-${entries.size}")
                val count = target.outputStream().use { copyBounded(zip, it, limit) }
                totalBytes += count
                require(totalBytes <= ARCHIVE_LIMIT)
                entries[entry.name] = target
                zip.closeEntry()
            }
        }
    }

    private suspend fun merge(data: InventorySnapshot, entries: Map<String, File>): Pair<Int, Int> {
        require(data.version in 1..5)
        require(data.version >= 4 || data.groups.isEmpty() && data.groupMembers.isEmpty() &&
            data.events.all { it.groupId == null && it.projectId == null && it.planId == null } &&
            data.trees.all { it.recordType == TreeRecordType.PLANTED })
        data.groups.forEach(::validate)
        require(data.groupMembers.distinct().size == data.groupMembers.size)
        data.groupMembers.forEach { member ->
            require(UUID.fromString(member.groupId).toString() == member.groupId)
            require(UUID.fromString(member.treeId).toString() == member.treeId)
        }
        require(data.version != 1 || data.stations.isEmpty() && data.stationPhotos.isEmpty())
        require(data.version >= 3 || data.events.all { it.title.isEmpty() && it.durationMinutes == null } &&
            data.plans.all { it.title.isEmpty() && it.repeatDays == null && it.seriesId == null })
        val ids = listOf(data.trees.map(Tree::id), data.projects.map(Project::id), data.areas.map(PlantingArea::id),
            data.batches.map(PlantingBatch::id), data.species.map(Species::id), data.events.map(CareEvent::id),
            data.plans.map(ActivityPlan::id), data.photos.map(Photo::id), data.routePoints.map(RoutePoint::id),
            data.audio.map(AudioNote::id), data.stations.map(PhotoStation::id), data.stationPhotos.map(StationPhoto::photoId),
            data.groups.map(TreeGroup::id))
        ids.forEach { list ->
            require(list.size == list.toSet().size)
            list.forEach { require(UUID.fromString(it).toString() == it) }
        }
        data.trees.forEach(::validate)
        data.plans.forEach {
            LocalDate.parse(it.date)
            require(it.title.length <= 500 && (it.repeatDays == null || it.repeatDays in 1..3650))
            it.seriesId?.let { id -> require(UUID.fromString(id).toString() == id) }
        }
        data.events.forEach { event ->
            require((event.latitude == null) == (event.longitude == null))
            if (event.latitude != null) Point(event.latitude, requireNotNull(event.longitude))
            require(event.title.length <= 500)
            require(listOfNotNull(event.amount, event.heightCm, event.diameterCm, event.durationMinutes).all { it.isFinite() && it >= 0 })
        }
        data.routePoints.forEach { it.point(); require(it.label.isNotBlank()) }
        data.stations.forEach { station ->
            require(station.name.isNotBlank() && (station.latitude == null) == (station.longitude == null))
            station.point()
            require(station.bearing == null || station.bearing.isFinite() && station.bearing >= 0 && station.bearing < 360)
            require(station.intervalDays == null || station.intervalDays in 1..3650)
            require(station.intervalDays == null || station.nextDue != null)
            station.nextDue?.let(LocalDate::parse)
        }
        data.photos.forEach {
            require((it.latitude == null) == (it.longitude == null))
            require(data.version >= 5 || it.latitude == null)
            it.point()
        }
        val photoIds = data.photos.map(Photo::id).toSet()
        val stationIds = data.stations.map(PhotoStation::id).toSet()
        require(data.stationPhotos.all { it.photoId in photoIds && it.stationId in stationIds })
        data.batches.forEach { require(it.count > 0 && (it.survivors == null || it.survivors in 0..it.count)) }
        val newFiles = mutableListOf<File>()
        try {
            return database.withTransaction {
                dao.mergeProjects(data.projects)
                // A single insert statement uses SQLite's statement-level foreign key checks.
                // Room batches individual statements, so parents must precede children.
                val children = data.areas.groupBy(PlantingArea::parentId)
                val imported = data.areas.map(PlantingArea::id).toHashSet()
                val queue = ArrayDeque(data.areas.filter { it.parentId !in imported })
                var areas = 0
                while (queue.isNotEmpty()) {
                    val area = queue.removeFirst()
                    dao.mergeAreas(listOf(area))
                    queue.addAll(children[area.id].orEmpty())
                    areas++
                }
                require(areas == data.areas.size)
                dao.mergeBatches(data.batches)
                dao.mergeSpecies(data.species)
                dao.mergeRoutePoints(data.routePoints)
                dao.mergeStations(data.stations)
                var sequence = dao.nextSequence()
                val importedTrees = data.trees.map { tree ->
                    if (tree.sequence > 0) tree else tree.copy(sequence = sequence++)
                }
                val inserted = dao.mergeTrees(importedTrees).count { it != -1L }
                dao.mergeGroups(data.groups)
                dao.mergeGroupMembers(data.groupMembers)
                dao.mergePlans(data.plans)
                dao.mergeEvents(data.events)
                val existing = dao.photoIds().toHashSet()
                for (item in data.photos) {
                    if (item.id in existing) continue
                    val file = entries.getValue("photos/${item.id}.jpg")
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, options)
                    require(options.outMimeType == "image/jpeg" && options.outWidth in 1..4096 && options.outHeight in 1..4096)
                    val target = photos.image(item.id)
                    target.parentFile?.mkdirs()
                    newFiles.add(target)
                    file.copyTo(target, overwrite = true)
                    newFiles.add(photos.thumbnail(item.id))
                    photos.recreateThumbnail(item.id)
                    dao.add(item)
                }
                val existingAudio = dao.allAudio().map(AudioNote::id).toHashSet()
                for (note in data.audio) {
                    if (note.id in existingAudio) continue
                    val source = entries.getValue("audio/${note.id}.m4a")
                    val header = source.inputStream().use { it.readNBytesCompat(8) }
                    require(header.size == 8 && header.copyOfRange(4, 8).decodeToString() == "ftyp")
                    val target = audioFile(note.id)
                    target.parentFile?.mkdirs()
                    newFiles.add(target)
                    source.copyTo(target, overwrite = true)
                    dao.add(note)
                }
                dao.mergeStationPhotos(data.stationPhotos)
                inserted to (data.trees.size - inserted)
            }
        } catch (error: Exception) {
            newFiles.forEach(File::delete)
            throw error
        }
    }

    suspend fun import(uri: Uri, format: ExportFormat): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val text = input(uri).use { stream ->
            val bytes = java.io.ByteArrayOutputStream()
            copyBounded(stream, bytes, 32_000_000)
            bytes.toString("UTF-8")
        }
        val snapshot = if (format == ExportFormat.JSON) {
            json.decodeFromString<InventorySnapshot>(text).also { require(it.photos.isEmpty() && it.audio.isEmpty()) }
        } else {
            InventorySnapshot(trees = Interchange.trees(format, text).distinctBy(Tree::id),
                projects = emptyList(), areas = emptyList(), batches = emptyList(), species = emptyList(),
                events = emptyList(), plans = emptyList(), photos = emptyList())
        }
        merge(snapshot, emptyMap())
    }

    suspend fun export(uri: Uri, format: ExportFormat, includeLocation: Boolean, includeNotes: Boolean,
        treeIds: Set<String>? = null) = withContext(Dispatchers.IO) {
        val data = snapshot(false)
        val trees = data.trees.filter { treeIds == null || it.id in treeIds }.map {
            it.copy(latitude = it.latitude.takeIf { _ -> includeLocation }, longitude = it.longitude.takeIf { _ -> includeLocation },
                altitude = it.altitude.takeIf { _ -> includeLocation }, accuracy = it.accuracy.takeIf { _ -> includeLocation },
                address = it.address.takeIf { _ -> includeLocation }.orEmpty(), reference = it.reference.takeIf { _ -> includeLocation }.orEmpty(),
                notes = it.notes.takeIf { _ -> includeNotes }.orEmpty())
        }
        output(uri).bufferedWriter().use { writer ->
            when (format) {
                ExportFormat.JSON -> {
                    val events = data.events.filter { treeIds == null || it.treeId in treeIds }.map {
                        it.copy(latitude = it.latitude.takeIf { _ -> includeLocation }, longitude = it.longitude.takeIf { _ -> includeLocation },
                            notes = it.notes.takeIf { _ -> includeNotes }.orEmpty(),
                            title = it.title.takeIf { _ -> includeNotes }.orEmpty())
                    }
                    val members = data.groupMembers.filter { treeIds == null || it.treeId in treeIds }
                    val groups = data.groups.filter { treeIds == null || members.any { member -> member.groupId == it.id } }
                        .map { it.copy(notes = it.notes.takeIf { _ -> includeNotes }.orEmpty()) }
                    val groupIds = groups.map(TreeGroup::id).toSet()
                    writer.write(json.encodeToString(data.copy(groups = groups, groupMembers = members,
                        trees = if (treeIds == null) trees else trees.map { it.copy(areaId = null, batchId = null) },
                        events = if (treeIds == null) events else events.map { it.copy(areaId = null, projectId = null,
                            groupId = it.groupId.takeIf { id -> id in groupIds }) },
                        projects = data.projects.filter { treeIds == null || trees.any { tree -> tree.projectId == it.id } }
                            .map { it.copy(description = it.description.takeIf { _ -> includeNotes }.orEmpty()) },
                        areas = data.areas.filter { treeIds == null }.map { it.copy(geometry = it.geometry.takeIf { _ -> includeLocation }.orEmpty(),
                            notes = it.notes.takeIf { _ -> includeNotes }.orEmpty()) },
                        plans = data.plans.filter { treeIds == null || it.treeId in treeIds }
                            .map { it.copy(notes = it.notes.takeIf { _ -> includeNotes }.orEmpty(),
                                title = it.title.takeIf { _ -> includeNotes }.orEmpty()) },
                        species = data.species.filter { treeIds == null }, batches = data.batches.filter { treeIds == null },
                        routePoints = if (treeIds != null || !includeLocation) emptyList() else data.routePoints.map {
                            it.copy(notes = it.notes.takeIf { _ -> includeNotes }.orEmpty())
                        },
                        stations = if (treeIds != null) emptyList() else data.stations.map { station ->
                            station.copy(latitude = station.latitude.takeIf { includeLocation },
                                longitude = station.longitude.takeIf { includeLocation },
                                bearing = station.bearing.takeIf { includeLocation },
                                notes = station.notes.takeIf { includeNotes }.orEmpty())
                        })))
                }
                ExportFormat.CSV -> {
                    writer.appendLine("id,name,scientific,date,health,latitude,longitude,notes")
                    trees.forEach { t -> writer.appendLine(listOf(t.id, t.name, t.scientific, t.date, t.health, t.latitude, t.longitude, t.notes)
                        .joinToString(",") { csv(it?.toString().orEmpty()) }) }
                }
                ExportFormat.GEOJSON -> writer.write(buildJsonObject {
                    put("type", "FeatureCollection")
                    put("features", buildJsonArray {
                        for (tree in trees) add(buildJsonObject {
                            put("type", "Feature")
                            put("id", tree.id)
                            val point = tree.point()
                            put("geometry", if (point == null) kotlinx.serialization.json.JsonNull else buildJsonObject {
                                put("type", "Point")
                                put("coordinates", buildJsonArray { add(point.longitude); add(point.latitude) })
                            })
                            put("properties", buildJsonObject { put("name", tree.name); put("scientific", tree.scientific)
                                put("health", tree.health.name); put("date", tree.date); put("notes", tree.notes) })
                        })
                    })
                }.toString())
                ExportFormat.KML, ExportFormat.GPX -> writeXml(writer, format, trees)
            }
        }
    }

    suspend fun exportRoute(uri: Uri, waypoints: List<Point>, routed: Boolean) = withContext(Dispatchers.IO) {
        require(waypoints.size >= 2)
        output(uri).bufferedWriter().use { writer ->
            val serializer = android.util.Xml.newSerializer()
            serializer.setOutput(writer)
            serializer.startDocument("UTF-8", true)
            val ns = "http://www.topografix.com/GPX/1/1"
            serializer.setPrefix("", ns)
            serializer.startTag(ns, "gpx").attribute(null, "version", "1.1").attribute(null, "creator", "FreeRoots")
            val line = if (routed) "trk" else "rte"
            serializer.startTag(ns, line)
            if (routed) serializer.startTag(ns, "trkseg")
            val endpoint = if (routed) "trkpt" else "rtept"
            for (point in waypoints) {
                serializer.startTag(ns, endpoint).attribute(null, "lat", point.latitude.toString())
                    .attribute(null, "lon", point.longitude.toString()).endTag(ns, endpoint)
            }
            if (routed) serializer.endTag(ns, "trkseg")
            serializer.endTag(ns, line).endTag(ns, "gpx").endDocument()
        }
    }

    private fun writeXml(writer: java.io.Writer, format: ExportFormat, trees: List<Tree>) {
        val xml = android.util.Xml.newSerializer()
        val kml = format == ExportFormat.KML
        val root = if (kml) "kml" else "gpx"
        val namespace = if (kml) "http://www.opengis.net/kml/2.2" else "http://www.topografix.com/GPX/1/1"
        xml.setOutput(writer)
        xml.startDocument("UTF-8", true)
        xml.setPrefix("", namespace)
        xml.startTag(namespace, root)
        if (kml) xml.startTag(namespace, "Document") else xml.attribute(null, "version", "1.1").attribute(null, "creator", "FreeRoots")
        fun tag(name: String, value: String) { xml.startTag(namespace, name).text(value).endTag(namespace, name) }
        for (tree in trees) {
            val p = tree.point() ?: continue
            val item = if (kml) "Placemark" else "wpt"
            xml.startTag(namespace, item)
            if (!kml) xml.attribute(null, "lat", p.latitude.toString()).attribute(null, "lon", p.longitude.toString())
            tag("name", tree.name)
            if (tree.notes.isNotBlank()) tag(if (kml) "description" else "desc", tree.notes)
            if (kml) {
                xml.startTag(namespace, "Point")
                tag("coordinates", "${p.longitude},${p.latitude}")
                xml.endTag(namespace, "Point")
            }
            xml.endTag(namespace, item)
        }
        if (kml) xml.endTag(namespace, "Document")
        xml.endTag(namespace, root).endDocument()
    }

    private fun csv(text: String): String {
        val safe = if (text.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r') && text.toDoubleOrNull() == null) "'$text" else text
        return "\"${safe.replace("\"", "\"\"")}\""
    }

    private fun input(uri: Uri) = context.contentResolver.openInputStream(uri) ?: throw IOException()
    private fun output(uri: Uri) = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()

    companion object {
        private val AUDIO_PATH = Regex("audio/[a-f0-9-]{36}\\.m4a")
        private val PHOTO_PATH = Regex("photos/[a-f0-9-]{36}\\.jpg")
        private val MAGIC = byteArrayOf(70, 82, 69, 49)
        private const val MAX_ENTRIES = 100_004
        private const val MAX_INVENTORY_BYTES = 96_000_000L
        private const val MAX_IMAGE_BYTES = 12_000_000L
        private const val MAX_AUDIO_BYTES = 8_000_000L
        private const val ARCHIVE_LIMIT = 4_000_000_000L
        private const val CRYPTO_LIMIT = 64_000_000L

        private fun crypt(source: InputStream, target: OutputStream, password: CharArray, encrypt: Boolean) {
            val salt = ByteArray(16)
            val nonce = ByteArray(12)
            if (encrypt) {
                SecureRandom().apply { nextBytes(salt); nextBytes(nonce) }
                target.write(MAGIC + salt + nonce)
            } else {
                require(source.readNBytesCompat(MAGIC.size).contentEquals(MAGIC))
                require(source.readNBytesCompat(salt.size).also { it.copyInto(salt) }.size == salt.size)
                require(source.readNBytesCompat(nonce.size).also { it.copyInto(nonce) }.size == nonce.size)
            }
            val spec = PBEKeySpec(password, salt, 600_000, 256)
            val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
                finally { spec.clearPassword() }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            try { cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"),
                GCMParameterSpec(128, nonce)) } finally { key.fill(0) }
            cipher.updateAAD(MAGIC + salt + nonce)
            val buffer = ByteArray(32 * 1024)
            var total = 0L
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                total += read
                require(total <= CRYPTO_LIMIT + if (encrypt) 0 else 16)
                cipher.update(buffer, 0, read)?.let(target::write)
            }
            target.write(cipher.doFinal())
        }

        private fun copyBounded(source: InputStream, target: OutputStream, limit: Long): Long {
            val buffer = ByteArray(32 * 1024)
            var total = 0L
            while (true) {
                val read = source.read(buffer)
                if (read < 0) return total
                total += read
                require(total <= limit)
                target.write(buffer, 0, read)
            }
        }
    }
}

private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

private fun InputStream.readNBytesCompat(size: Int): ByteArray {
    val bytes = ByteArray(size)
    var length = 0
    while (length < size) {
        val read = read(bytes, length, size - length)
        if (read < 0) break
        length += read
    }
    return bytes.copyOf(length)
}

private object Discard : OutputStream() {
    override fun write(b: Int) = Unit
    override fun write(b: ByteArray, off: Int, len: Int) = Unit
}
