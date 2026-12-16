package org.freeroots.app.ui

import org.freeroots.app.R
import org.freeroots.app.data.PhotoStation
import org.freeroots.app.data.PlantingArea
import org.freeroots.app.data.Project
import org.freeroots.app.data.newId
import org.freeroots.app.data.today
import org.freeroots.core.Point
import java.time.LocalDate

internal fun MainActivity.photoStationsScreen(
    projectId: String? = null, areaId: String? = null, back: () -> Unit = { dashboard() }
) {
    page(R.string.photo_stations, back)
    paragraph(getString(R.string.photo_station_help))
    button(R.string.create_photo_station, primary = true) {
        photoStationEditor(null, projectId, areaId) { photoStationsScreen(projectId, areaId, back) }
    }
    load {
        val stations = dao.photoStations().filter {
            (projectId == null || it.projectId == projectId) && (areaId == null || it.areaId == areaId)
        }
        if (stations.isEmpty()) paragraph(getString(R.string.empty_items))
        stations.forEach { station ->
            button(station.name) { photoStationDetails(station) { photoStationsScreen(projectId, areaId, back) } }
        }
    }
}

internal fun MainActivity.photoStationDetails(station: PhotoStation, back: () -> Unit) {
    page(R.string.photo_stations, back)
    heading(station.name)
    station.point()?.let { paragraph(getString(R.string.coordinates, coordinate(it.latitude), coordinate(it.longitude))) }
    station.bearing?.let { paragraph(getString(R.string.bearing, count(it))) }
    if (station.notes.isNotBlank()) paragraph(station.notes)
    station.nextDue?.let { paragraph(getString(R.string.photo_next_due) + " · " + dates(it)) }
    button(R.string.photos, primary = true) { galleryScreen(stationId = station.id) { reloadStation(station.id, back) } }
    button(R.string.edit) { photoStationEditor(station, station.projectId, station.areaId) { reloadStation(station.id, back) } }
    button(R.string.remove_photo_station) {
        confirm(R.string.photo_station_delete, R.string.remove_photo_station) {
            act { dao.deleteStation(station.id); back() }
        }
    }
}

private fun MainActivity.reloadStation(id: String, back: () -> Unit) {
    act { dao.photoStation(id)?.let { photoStationDetails(it, back) } ?: back() }
}

internal suspend fun MainActivity.photoStationAgenda(
    from: String?, until: String?, rows: android.widget.LinearLayout, index: Int
): Boolean {
    fun show(stations: List<PhotoStation>) {
        stations.forEach { station ->
            button(getString(R.string.tree_summary, station.name, dates(requireNotNull(station.nextDue))), rows) {
                photoStationDetails(station) { agendaScreen(index) }
            }
        }
    }
    val first = dao.photoStationsInRange(from, until, 0)
    show(first)
    fun more(offset: Int) {
        val next = button(R.string.next_page, rows) {}
        next.setOnClickListener {
            rows.removeView(next)
            load {
                val page = dao.photoStationsInRange(from, until, offset)
                show(page)
                if (page.size == 100) more(offset + page.size)
            }
        }
    }
    if (first.size == 100) more(first.size)
    return first.isNotEmpty()
}

private fun MainActivity.photoStationEditor(
    station: PhotoStation?, projectId: String?, areaId: String?, after: () -> Unit
) {
    act {
        val projects = dao.projects()
        val areas = dao.areas()
        val form = stack()
        val name = input(R.string.name, station?.name, form)
        val project = choices(R.string.project, listOf(getString(R.string.none)) + projects.map(Project::name),
            projects.indexOfFirst { it.id == projectId } + 1, form)
        val area = choices(R.string.area, listOf(getString(R.string.none)) + areas.map(PlantingArea::name),
            areas.indexOfFirst { it.id == areaId } + 1, form)
        val latitude = input(R.string.latitude, station?.latitude, form, DECIMAL)
        val longitude = input(R.string.longitude, station?.longitude, form, DECIMAL)
        button(R.string.gps, form) {
            locate { latitude.setText(it.latitude.toString()); longitude.setText(it.longitude.toString()) }
        }
        val bearing = input(R.string.photo_bearing, station?.bearing, form, DECIMAL)
        val interval = input(R.string.photo_interval, station?.intervalDays, form, DECIMAL)
        val due = input(R.string.photo_next_due, station?.nextDue, form)
        val notes = input(R.string.notes, station?.notes, form, NOTES)
        formDialog(if (station == null) R.string.create_photo_station else R.string.edit, form) {
            require(name.value().isNotBlank())
            val point = stationPoint(latitude, longitude, notes.value(), station == null)
            val direction = bearing.decimal()
            require(direction == null || direction.isFinite() && direction >= 0 && direction < 360)
            val days = interval.whole()
            require(days == null || days in 1..3650)
            val next = due.value().takeIf(String::isNotBlank)?.let { LocalDate.parse(it).toString() }
                ?: today().takeIf { days != null }
            val selectedProject = projects.getOrNull(project.selectedItemPosition - 1)
            val selectedArea = areas.getOrNull(area.selectedItemPosition - 1)
            require(selectedProject == null || selectedArea?.projectId == null || selectedArea.projectId == selectedProject.id)
            val record = PhotoStation(station?.id ?: newId(), name.value(), selectedProject?.id, selectedArea?.id,
                point?.latitude, point?.longitude, direction, days, next, notes.value())
            dao.save(record)
            after()
            true
        }
    }
}

private fun stationPoint(
    latitude: android.widget.EditText, longitude: android.widget.EditText, notes: String, isNew: Boolean
): Point? {
    val lat = latitude.decimal()
    val lon = longitude.decimal()
    require((lat == null) == (lon == null))
    require(!isNew || lat != null || notes.isNotBlank())
    return lat?.let { Point(it, requireNotNull(lon)) }
}
