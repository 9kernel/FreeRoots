package org.freeroots.app.ui

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import org.freeroots.app.R
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.Health
import org.freeroots.app.data.Tree
import org.freeroots.app.data.today
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

internal data class MapTreeFilter(val query: String, val health: Health?, val due: Boolean) {
    val pattern get() = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    fun matches(tree: Tree): Boolean {
        val matchesText = listOf(tree.name, tree.common, tree.scientific, tree.tags).any { it.contains(query, true) }
        return tree.point() != null && matchesText && (health == null || health == tree.health) && (!due || tree.isDue())
    }
}

private fun Tree.isDue(): Boolean {
    val date = today()
    val waterDue = nextWater?.let { it <= date } == true && (waterSuspendedUntil == null || waterSuspendedUntil <= date)
    return waterDue || maintenance?.let { it <= date } == true
}

internal fun treeFeatures(trees: List<Tree>): FeatureCollection {
    val features = trees.mapNotNull { tree ->
        val point = tree.point() ?: return@mapNotNull null
        Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude), null, tree.id).apply {
            val color = when (tree.health) {
                Health.DEAD, Health.REMOVED -> "#A24732"
                Health.ALIVE -> "#397347"
                else -> "#8C6931"
            }
            val radius = when (tree.health) {
                Health.DEAD, Health.REMOVED -> 11f
                Health.UNKNOWN, Health.MISSING -> 6f
                else -> 8f
            }
            addStringProperty("color", color)
            addNumberProperty("radius", radius)
            addBooleanProperty("due", tree.isDue())
        }
    }
    return FeatureCollection.fromFeatures(features)
}

internal fun MainActivity.bindTreeViewport(view: MapView, map: MapLibreMap, style: Style, filter: MapTreeFilter) {
    var pending: Job? = null
    fun refresh() {
        if (activeMap !== view) return
        val bounds = map.projection.visibleRegion.latLngBounds
        val fullWorld = bounds.longitudeEast - bounds.longitudeWest >= 360
        fun wrap(value: Double) = ((value + 540) % 360) - 180
        val west = if (fullWorld) -180.0 else wrap(bounds.longitudeWest)
        val east = if (fullWorld) 180.0 else wrap(bounds.longitudeEast)
        pending?.cancel()
        pending = load {
            val trees = dao.spatialFiltered(bounds.latitudeSouth.coerceAtLeast(-90.0), bounds.latitudeNorth.coerceAtMost(90.0),
                west, east, filter.pattern, filter.health, filter.due, today(), 2000)
            if (activeMap === view) style.getSourceAs<GeoJsonSource>("trees")?.setGeoJson(treeFeatures(trees))
        }
    }
    map.addOnCameraIdleListener { refresh() }
    refresh()
}

internal fun MainActivity.mapTreeActions(id: String, back: () -> Unit) {
    act {
        val tree = dao.tree(id) ?: return@act
        val labels = listOf(R.string.details, R.string.event_watering, R.string.quick_note, R.string.take_photo)
        MaterialAlertDialogBuilder(this).setTitle(tree.name).setItems(labels.map(::getString).toTypedArray()) { _, index ->
            when (index) {
                0 -> treeDetails(id, back)
                1 -> eventEditor(tree, EventKind.WATERING, after = back)
                2 -> eventEditor(tree, EventKind.NOTE, after = back)
                3 -> eventEditor(tree, EventKind.PHOTO, after = back)
            }
        }.setNegativeButton(R.string.cancel, null).show()
    }
}
