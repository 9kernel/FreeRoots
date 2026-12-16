package org.freeroots.app.storage

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.freeroots.app.data.ActivityPlan
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.PhotoStation
import org.freeroots.app.data.PlantingArea
import org.freeroots.app.data.PlantingBatch
import org.freeroots.app.data.Project
import org.freeroots.app.data.Tree
import java.io.File
import java.io.IOException
import java.io.Writer
import java.time.Instant

@Serializable
enum class ReportKind { PROJECT, AREA, JOURNAL, MEASUREMENTS, STATISTICS }

@Serializable
data class ReportSelection(
    val kind: ReportKind, val project: String? = null, val area: String? = null, val tree: String? = null
) {
    init {
        require(listOfNotNull(project, area, tree).size <= 1)
        require(kind != ReportKind.PROJECT || project != null)
        require(kind != ReportKind.AREA || area != null)
    }
}

@Serializable
data class ReportStatistics(
    val trees: Long, val species: Int, val waterLitres: Double, val measurements: Long, val careMinutes: Double,
    val health: Map<String, Long>, val plantingMonths: Map<String, Long>, val care: Map<String, Long>
)

class FieldReports(private val context: Context, private val database: InventoryDatabase) {
    private val dao = database.inventory()
    private val json = Json { encodeDefaults = true }

    suspend fun export(uri: Uri, selection: ReportSelection, csv: Boolean, location: Boolean, notes: Boolean) =
        withContext(Dispatchers.IO) {
            require(!csv || selection.kind !in setOf(ReportKind.PROJECT, ReportKind.AREA))
            val stage = File.createTempFile("field-report", if (csv) ".csv" else ".json", context.cacheDir)
            try {
                stage.bufferedWriter().use { writer ->
                    database.withTransaction {
                        if (csv) writeCsv(writer, selection, location, notes)
                        else writeJson(writer, selection, location, notes)
                    }
                }
                val target = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                target.use { output -> stage.inputStream().use { it.copyTo(output) } }
            } finally {
                stage.delete()
            }
        }

    private fun clean(tree: Tree, location: Boolean, notes: Boolean) = tree.copy(
        latitude = tree.latitude.takeIf { location }, longitude = tree.longitude.takeIf { location },
        altitude = tree.altitude.takeIf { location }, accuracy = tree.accuracy.takeIf { location },
        address = tree.address.takeIf { location }.orEmpty(), reference = tree.reference.takeIf { location }.orEmpty(),
        notes = tree.notes.takeIf { notes }.orEmpty())

    private fun clean(event: CareEvent, location: Boolean, notes: Boolean) = event.copy(
        latitude = event.latitude.takeIf { location }, longitude = event.longitude.takeIf { location },
        notes = event.notes.takeIf { notes }.orEmpty(), title = event.title.takeIf { notes }.orEmpty())

    private suspend fun writeJson(writer: Writer, selection: ReportSelection, location: Boolean, notes: Boolean) {
        writer.write("{\"format\":\"freeroots-report\",\"version\":1,\"kind\":")
        writer.write(json.encodeToString(selection.kind.name))
        writer.write(",\"generatedAt\":")
        writer.write(json.encodeToString(Instant.now().toString()))
        writer.write(",\"scope\":")
        writer.write(json.encodeToString(selection))
        writer.write(",\"includesLocation\":$location,\"includesNotes\":$notes")
        when (selection.kind) {
            ReportKind.PROJECT, ReportKind.AREA -> writeOrganization(writer, selection, location, notes)
            ReportKind.JOURNAL, ReportKind.MEASUREMENTS -> {
                writer.write(",\"events\":")
                writePages<CareEvent>(writer, { last -> events(selection, last) }) { clean(it, location, notes) }
            }
            ReportKind.STATISTICS -> {
                writer.write(",\"statistics\":")
                writer.write(json.encodeToString(statistics(selection)))
            }
        }
        writer.write("}")
    }

    private suspend fun writeOrganization(writer: Writer, selection: ReportSelection, location: Boolean, notes: Boolean) {
        val allAreas = dao.areas()
        val areaIds = areaScope(allAreas, selection)
        val projectId = selection.project ?: allAreas.firstOrNull { it.id == selection.area }?.projectId
        val project = dao.projects().firstOrNull { it.id == projectId }
        require(selection.project == null || project != null)
        require(selection.area == null || allAreas.any { it.id == selection.area })
        val cleanedProject = project?.copy(description = project.description.takeIf { notes }.orEmpty())
        writer.write(",\"project\":")
        writer.write(json.encodeToString(cleanedProject))
        val areas = allAreas.filter { it.id in areaIds }.map {
            it.copy(geometry = it.geometry.takeIf { location }.orEmpty(), notes = it.notes.takeIf { notes }.orEmpty())
        }
        writer.write(",\"areas\":")
        writer.write(json.encodeToString(areas))
        val batches = dao.allBatches().filter { it.areaId in areaIds }
        writer.write(",\"batches\":")
        writer.write(json.encodeToString(batches))
        val stations = dao.photoStations().filter { it.areaId in areaIds || selection.project != null && it.projectId == selection.project }
            .map { clean(it, location, notes) }
        writer.write(",\"photoPoints\":")
        writer.write(json.encodeToString(stations))
        writer.write(",\"trees\":")
        writePages<Tree>(writer, { last -> trees(selection, last) }) { clean(it, location, notes) }
        writer.write(",\"events\":")
        writePages<CareEvent>(writer, { last -> events(selection, last) }) { clean(it, location, notes) }
        writer.write(",\"plans\":")
        writePages<ActivityPlan>(writer, { last ->
            dao.reportPlans(selection.project, selection.area, selection.tree, last?.date, last?.id)
        }) {
            it.copy(notes = it.notes.takeIf { notes }.orEmpty(), title = it.title.takeIf { notes }.orEmpty())
        }
    }

    private fun clean(station: PhotoStation, location: Boolean, notes: Boolean) = station.copy(
        latitude = station.latitude.takeIf { location }, longitude = station.longitude.takeIf { location },
        bearing = station.bearing.takeIf { location }, notes = station.notes.takeIf { notes }.orEmpty())

    private fun areaScope(areas: List<PlantingArea>, selection: ReportSelection): Set<String> {
        val children = areas.groupBy(PlantingArea::parentId)
        val queue = ArrayDeque(areas.filter { it.id == selection.area || selection.project != null && it.projectId == selection.project })
        val result = mutableSetOf<String>()
        while (queue.isNotEmpty()) {
            val area = queue.removeFirst()
            if (result.add(area.id)) queue.addAll(children[area.id].orEmpty())
        }
        return result
    }

    private suspend fun trees(selection: ReportSelection, last: Tree?) =
        dao.reportTrees(selection.project, selection.area, selection.tree, last?.id)

    private suspend fun events(selection: ReportSelection, last: CareEvent?, currentOnly: Boolean = false) =
        dao.reportEvents(selection.project, selection.area, selection.tree, selection.kind == ReportKind.MEASUREMENTS,
            currentOnly, last?.timestamp, last?.id)

    private suspend inline fun <reified T> writePages(
        writer: Writer, fetch: suspend (T?) -> List<T>, transform: (T) -> T
    ) {
        writer.write("[")
        var last: T? = null
        while (true) {
            val page = fetch(last)
            page.forEachIndexed { index, item ->
                if (last != null || index > 0) writer.write(",")
                writer.write(json.encodeToString(transform(item)))
            }
            if (page.size < 250) break
            last = page.last()
        }
        writer.write("]")
    }

    private suspend fun statistics(selection: ReportSelection): ReportStatistics {
        val health = mutableMapOf<String, Long>()
        val months = mutableMapOf<String, Long>()
        val care = mutableMapOf<String, Long>()
        val species = mutableSetOf<String>()
        var count = 0L
        var lastTree: Tree? = null
        while (true) {
            val page = trees(selection, lastTree)
            page.filterNot(Tree::archived).forEach { tree ->
                count++
                health.increment(tree.health.name)
                months.increment(tree.date.take(7))
                tree.scientific.trim().takeIf(String::isNotBlank)
                    ?.lowercase(java.util.Locale.ROOT)?.let(species::add)
            }
            if (page.size < 250) break
            lastTree = page.last()
        }
        var water = 0.0
        var careMinutes = 0.0
        var measurements = 0L
        var lastEvent: CareEvent? = null
        while (true) {
            val page = events(selection, lastEvent, currentOnly = true)
            for (event in page) {
                care.increment(event.kind.name)
                if (event.kind == EventKind.WATERING) water += event.amount ?: 0.0
                careMinutes += event.durationMinutes ?: 0.0
                if (event.heightCm != null || event.diameterCm != null) measurements++
            }
            if (page.size < 250) break
            lastEvent = page.last()
        }
        return ReportStatistics(count, species.size, water, measurements, careMinutes, health.toSortedMap(), months.toSortedMap(), care.toSortedMap())
    }

    private suspend fun writeCsv(writer: Writer, selection: ReportSelection, location: Boolean, notes: Boolean) {
        if (selection.kind == ReportKind.STATISTICS) {
            val stats = statistics(selection)
            writer.write("category,label,value\n")
            fun row(category: String, label: String, value: Number) = csvRow(writer, listOf(category, label, value))
            row("total", "trees", stats.trees)
            row("total", "species", stats.species)
            row("total", "water_litres", stats.waterLitres)
            row("total", "measurements", stats.measurements)
            row("total", "care_minutes", stats.careMinutes)
            stats.health.forEach { (label, value) -> row("health", label, value) }
            stats.plantingMonths.forEach { (label, value) -> row("planting_month", label, value) }
            stats.care.forEach { (label, value) -> row("care", label, value) }
            return
        }
        writer.write("id,treeId,areaId,kind,timestamp,amount,heightCm,diameterCm,corrects,latitude,longitude,notes,title,durationMinutes\n")
        var last: CareEvent? = null
        while (true) {
            val page = events(selection, last)
            page.forEach { event ->
                val item = clean(event, location, notes)
                csvRow(writer, listOf(item.id, item.treeId, item.areaId, item.kind.name, Instant.ofEpochMilli(item.timestamp).toString(),
                    item.amount, item.heightCm, item.diameterCm, item.corrects, item.latitude, item.longitude, item.notes,
                    item.title, item.durationMinutes))
            }
            if (page.size < 250) break
            last = page.last()
        }
    }
}

private fun MutableMap<String, Long>.increment(key: String) { this[key] = (this[key] ?: 0) + 1 }

private fun csvRow(writer: Writer, values: List<Any?>) {
    writer.write(values.joinToString(",") { value ->
        var text = value?.toString().orEmpty()
        if (value is String && text.trimStart().firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) text = "'$text"
        "\"" + text.replace("\"", "\"\"") + "\""
    })
    writer.write("\n")
}
