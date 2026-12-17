package org.freeroots.app.ui

import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import android.widget.TextView
import android.widget.LinearLayout
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.freeroots.core.Stop
import org.freeroots.core.fieldVisitOrder
import kotlinx.coroutines.flow.first
import org.freeroots.app.R
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.MappedTree
import org.freeroots.app.data.Tree
import org.freeroots.app.data.TreeGroup
import org.freeroots.app.data.addTreeGroupMembers
import org.freeroots.app.data.validate
import org.freeroots.app.field.LocalMap
import org.freeroots.app.field.OfflineRegion
import org.freeroots.app.field.OfflineRegions
import org.freeroots.app.field.OpenFreeMap
import org.freeroots.app.settings
import org.freeroots.core.Point
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point as GeoPoint
import org.maplibre.android.offline.OfflineRegion as NativeRegion
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

private const val VISIBLE_LIMIT = 2000

private fun MainActivity.isDarkMap() =
    resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES

private fun Point.toMapLocation() = LatLng(latitude, longitude)
private fun Point.userFeature() = Feature.fromGeometry(GeoPoint.fromLngLat(longitude, latitude))

private data class MapSelection(val name: String, val ids: MutableSet<String> = linkedSetOf())

internal fun MainActivity.mapScreen(region: OfflineRegion? = null, native: NativeRegion? = selectedNativeMap) =
    renderFieldMap(region, native, null)

private fun MainActivity.renderFieldMap(region: OfflineRegion?, native: NativeRegion?, selection: MapSelection?) {
    selectedNativeMap = native
    page(R.string.map)
    load {
        MapLibre.getInstance(this)
        val prefs = settings.data.first()
        val online = region == null && native == null && prefs[networkDisabledPref] != true && prefs[onlinePref] == true
        if (openPreferredMap(online, region, native, selection)) return@load
        val trees = fieldMapTrees(selection)
        val group = trees.group
        val selectionCount = mapGroupSelector(region, native, selection, group, trees.groups)
        val needsBaseMap = !online && native == null && region == null
        if (needsBaseMap) mapAvailabilityNotice(prefs[networkDisabledPref] == true)
        val box = stack()
        content.addView(box)
        val mapView = MapView(this@renderFieldMap,
            MapLibreMapOptions.createFromAttributes(this@renderFieldMap).textureMode(true))
        activeMap = mapView
        box.addView(mapView, LinearLayout.LayoutParams(-1, dp(400)).apply { topMargin = dp(8) })
        mapView.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        mapView.onCreate(null)
        mapView.onStart()
        mapView.onResume()
        val attribution = fieldLabel(getString(R.string.map_attribution))
        attribution.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://openfreemap.org/quick_start/#attribution")))
        }
        configureFieldMap(mapView, region, native, online, group, trees.initialTrees, trees.labels, selection, selectionCount)
        addFieldMapControls(mapView, region, native, online, prefs[networkDisabledPref] == true, needsBaseMap, group, selection)
        val firstVisit = prefs[onlinePref] == null && prefs[networkDisabledPref] != true
        if (firstVisit && needsBaseMap) enableOnlineMap()
    }
}

private data class FieldMapTrees(
    val groups: List<TreeGroup>, val group: TreeGroup?, val initialTrees: List<Tree>, val labels: Map<String, Long>
)

private suspend fun MainActivity.openPreferredMap(
    online: Boolean, region: OfflineRegion?, native: NativeRegion?, selection: MapSelection?
): Boolean {
    if (online || selection != null) return false
    if (region != null || native != null) return false
    val saved = preferredOfflineMap() ?: return false
    renderFieldMap(null, saved, null)
    return true
}

private suspend fun MainActivity.fieldMapTrees(selection: MapSelection?): FieldMapTrees {
    val groups = dao.treeGroups()
    if (groups.none { it.id == selectedMapGroup }) selectedMapGroup = null
    val group = if (selection == null) groups.find { it.id == selectedMapGroup } else null
    val initialTrees = dao.mappedForGroup(group?.id, VISIBLE_LIMIT).map(MappedTree::positioned)
    val labels = if (group == null) emptyMap() else {
        val stops = dao.groupMapStops(group.id).map { Stop(it.id, Point(it.latitude, it.longitude)) }
        val origin = model.lastPosition?.point() ?: stops.firstOrNull()?.point
        val ordered = if (origin == null) emptyList() else withContext(Dispatchers.Default) {
            fieldVisitOrder(origin, stops)
        }
        ordered.mapIndexed { index, stop -> stop.id to (index + 1).toLong() }.toMap()
    }
    return FieldMapTrees(groups, group, initialTrees, labels)
}

private fun MainActivity.mapAvailabilityNotice(networkDisabled: Boolean) {
    fieldLabel(getString(R.string.map_offline_help))
    button(R.string.online_map, primary = true) {
        if (networkDisabled) settingsScreen() else enableOnlineMap()
    }
}

private fun MainActivity.mapGroupSelector(
    region: OfflineRegion?, native: NativeRegion?, selection: MapSelection?, group: TreeGroup?, groups: List<TreeGroup>
): TextView? {
    return if (selection != null) {
        val panel = fieldCard()
        heading(selection.name, panel, 20f)
        fieldLabel(getString(R.string.map_select_help), panel)
        val count = paragraph(getString(R.string.selected, selection.ids.size), panel)
        button(R.string.map_save_group, panel, primary = true) {
            if (selection.ids.isNotEmpty()) act {
                val saved = TreeGroup(name = selection.name)
                validate(saved)
                model.database.withTransaction {
                    dao.save(saved)
                    model.database.addTreeGroupMembers(saved.id, selection.ids)
                }
                selectedMapGroup = saved.id
                renderFieldMap(region, native, null)
            }
        }
        button(R.string.cancel, panel) { renderFieldMap(region, native, null) }
        count
    } else {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        content.addView(row)
        button(R.string.map_group, row) { chooseMapGroup(groups, region, native) }
            .layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
        button(R.string.create_tree_group, row) { createMapGroup(region, native) }
            .layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) }
        fieldLabel(group?.name ?: getString(R.string.map_all_trees))
        if (group != null) fieldLabel(getString(R.string.map_group_order))
        if (group != null) button(R.string.add_group_members) {
            groupMemberPicker(group) { renderFieldMap(region, native, null) }
        }
        null
    }
}

@Suppress("CyclomaticComplexMethod") // MapLibre lifecycle callbacks share the same map state.
private fun MainActivity.configureFieldMap(
    mapView: MapView, region: OfflineRegion?, native: NativeRegion?, online: Boolean, group: TreeGroup?,
    initialTrees: List<Tree>, labels: Map<String, Long>, selection: MapSelection?, selectionCount: TextView?
) {
    val localStyle = Style.Builder().fromJson(region?.let { OfflineRegions(this).style(it, isDarkMap()) }
        ?: LocalMap.localStyle(isDarkMap()))
    val savedDefinition = native?.definition as? OfflineTilePyramidRegionDefinition
    val styleUrl = savedDefinition?.styleURL ?: OpenFreeMap.style(isDarkMap())
    MapLibre.setConnected(online)
    mapView.getMapAsync { map ->
        val center = mapViewport ?: initialTrees.firstOrNull()?.point()?.takeIf { group != null }?.let { it to 15.0 }
            ?: savedDefinition?.bounds?.center?.let { Point(it.latitude, it.longitude) to 15.0 }
            ?: region?.center()?.let { it to region.minZoom.toDouble() }
            ?: model.lastPosition?.point()?.let { it to 16.0 }
            ?: initialTrees.firstOrNull()?.point()?.let { it to 15.0 }
        map.moveCamera(CameraUpdateFactory.newLatLngZoom((center?.first ?: Point(0.0, 0.0)).toMapLocation(), center?.second ?: 1.2))
        val overlay = Style.OnStyleLoaded { style ->
            val source = GeoJsonSource("trees", treeFeatures(emptyList(), labels))
            style.addSource(source)
            style.addLayer(SymbolLayer("tree_points", "trees").withProperties(
                iconImage(get("marker")), iconAllowOverlap(false), iconIgnorePlacement(false)))
            val position = model.lastPosition?.point()
            style.addSource(GeoJsonSource("user", FeatureCollection.fromFeatures(listOfNotNull(position?.userFeature()))))
            style.addLayer(CircleLayer("user_position", "user").withProperties(
                circleRadius(8f), circleColor("#2177C8"), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)))
            val markers = NumberedMarkers(style)
            var visibleTrees: List<Tree> = emptyList()
            fun showMarkers() {
                val selected = selection?.ids.orEmpty()
                markers.update(visibleTrees, labels, selected)
                source.setGeoJson(treeFeatures(visibleTrees, labels, selected))
            }
            var pending: Job? = null
            fun refresh() {
                if (activeMap !== mapView) return
                val camera = map.cameraPosition
                camera.target?.let {
                    val longitude = ((it.longitude + 540) % 360) - 180
                    mapViewport = Point(it.latitude.coerceIn(-90.0, 90.0), longitude) to camera.zoom
                }
                val bounds = map.projection.visibleRegion.latLngBounds
                val fullWorld = bounds.longitudeEast - bounds.longitudeWest >= 360
                fun wrap(value: Double) = ((value + 540) % 360) - 180
                val west = if (fullWorld) -180.0 else wrap(bounds.longitudeWest)
                val east = if (fullWorld) 180.0 else wrap(bounds.longitudeEast)
                pending?.cancel()
                pending = load {
                    val trees = dao.mappedInBounds(bounds.latitudeSouth.coerceAtLeast(-90.0),
                        bounds.latitudeNorth.coerceAtMost(90.0), west, east, group?.id, VISIBLE_LIMIT)
                        .map(MappedTree::positioned)
                    if (activeMap === mapView) {
                        visibleTrees = trees
                        showMarkers()
                    }
                }
            }
            map.addOnCameraIdleListener { refresh() }
            map.addOnMapClickListener { point ->
                val id = map.queryRenderedFeatures(map.projection.toScreenLocation(point), "tree_points").firstOrNull()?.id()
                if (id != null) {
                    if (selection == null) mapNote(id)
                    else {
                        if (!selection.ids.remove(id)) selection.ids.add(id)
                        selectionCount?.text = getString(R.string.selected, selection.ids.size)
                        showMarkers()
                    }
                }
                id != null
            }
            refresh()
        }
        val builder = if (online || savedDefinition != null) Style.Builder().fromUri(styleUrl) else localStyle
        var fallback = false
        mapView.addOnDidFailLoadingMapListener {
            if (!fallback && (online || savedDefinition != null)) {
                fallback = true
                map.setStyle(Style.Builder().fromJson(LocalMap.localStyle(isDarkMap())), overlay)
                message(R.string.map_failed)
            }
        }
        map.setStyle(builder, overlay)
    }
}

private fun MainActivity.addFieldMapControls(
    mapView: MapView, region: OfflineRegion?, native: NativeRegion?, online: Boolean, networkDisabled: Boolean,
    needsBaseMap: Boolean, group: TreeGroup?, selection: MapSelection?
) {
    val controls = fieldCard()
    button(R.string.current_position, controls) {
        locate { fix ->
            val point = fix.point()
            mapViewport = point to 16.0
            renderFieldMap(region, native, selection)
        }
    }
    button(R.string.map_download, controls) { downloadVisibleMap(mapView, online, networkDisabled) }
    button(R.string.map_saved, controls) { savedMapScreen() }
    expandSection(R.string.more, controls) { extra ->
        button(R.string.nearby, extra) { nearbyScreen() }
        button(R.string.routes, extra) { routeScreen() }
    }
    if (group != null) {
        button(R.string.group_water_record, controls) { recordTreeGroupScreen(group) { renderFieldMap(region, native, selection) } }
        button(R.string.quick_note, controls) { recordTreeGroupNote(group) { } }
    }
    if (!needsBaseMap) button(if (online) R.string.offline_map else R.string.online_map, controls) {
        if (networkDisabled) settingsScreen()
        else if (online) act {
            settings.edit { it[onlinePref] = false }
            selectedNativeMap = null
            savedMapScreen()
        } else enableOnlineMap()
    }
    if (online || native != null || region != null) {
        button(R.string.map_text, controls) {
            page(R.string.map_text) { mapScreen(region, native) }
            val rows = content
            var offset = 0
            fun append() {
                load {
                    val trees = dao.mappedForGroup(group?.id, 50, offset).map(MappedTree::positioned)
                    trees.forEach { tree -> treeRow(tree, rows) { treeDetails(tree.id) { mapScreen(region, native) } } }
                    offset += trees.size
                    if (trees.size == 50) {
                        val more = button(R.string.next_page, rows) {}
                        more.setOnClickListener { rows.removeView(more); append() }
                    }
                }
            }
            append()
        }
    }
}

internal fun MainActivity.enableOnlineMap() {
    MaterialAlertDialogBuilder(this).setMessage(R.string.maps_consent)
        .setNegativeButton(R.string.cancel) { _, _ -> act { settings.edit { it[onlinePref] = false } } }
        .setPositiveButton(R.string.online_map) { _, _ -> act {
            settings.edit { it[onlinePref] = true }
            selectedNativeMap = null
            mapScreen()
        } }.show()
}

private fun MainActivity.chooseMapGroup(groups: List<TreeGroup>, region: OfflineRegion?, native: NativeRegion?) {
    val labels = listOf(getString(R.string.map_all_trees)) + groups.map(TreeGroup::name)
    MaterialAlertDialogBuilder(this).setTitle(R.string.map_group)
        .setSingleChoiceItems(labels.toTypedArray(), groups.indexOfFirst { it.id == selectedMapGroup } + 1) { dialog, index ->
            selectedMapGroup = groups.getOrNull(index - 1)?.id
            mapViewport = null
            dialog.dismiss()
            mapScreen(region, native)
        }.setNegativeButton(R.string.cancel, null).show()
}

private fun MainActivity.createMapGroup(region: OfflineRegion?, native: NativeRegion?) {
    val form = stack()
    val name = input(R.string.name, parent = form)
    formDialog(R.string.create_tree_group, form) {
        require(name.value().isNotBlank())
        renderFieldMap(region, native, MapSelection(name.value()))
        true
    }
}

private fun MainActivity.mapNote(id: String) {
    act {
        val tree = dao.tree(id) ?: return@act
        val form = stack()
        paragraph(getString(R.string.map_pin_note), form)
        val notes = input(R.string.notes, parent = form, mode = NOTES)
        formDialog(R.string.quick_note, form) {
            require(notes.value().isNotBlank())
            model.record(CareEvent(treeId = id, kind = EventKind.NOTE, notes = notes.value()))
            message(R.string.record_saved)
            true
        }
    }
}
