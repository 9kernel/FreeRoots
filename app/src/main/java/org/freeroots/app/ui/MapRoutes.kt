package org.freeroots.app.ui

import android.content.Intent
import android.content.res.Configuration
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.freeroots.app.R
import org.freeroots.app.data.*
import org.freeroots.app.field.OfflineRegion
import org.freeroots.app.field.OfflineRegions
import org.freeroots.app.field.BRouterProvider
import org.freeroots.app.field.HttpsBRouterProvider
import org.freeroots.app.field.LocalMap
import org.freeroots.app.field.OpenFreeMap
import org.freeroots.app.field.TravelMode
import org.freeroots.app.settings
import org.freeroots.core.*
import org.freeroots.core.Stop
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.*
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Polygon
import java.time.LocalDate
import kotlin.math.roundToInt
import org.maplibre.geojson.Point as GeoPoint

internal val onlinePref = booleanPreferencesKey("online_maps")
internal val networkDisabledPref = booleanPreferencesKey("network_disabled")
private const val MAP_LIMIT = 2000

private fun MainActivity.dark() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
private fun Point.geo() = GeoPoint.fromLngLat(longitude, latitude)
private fun Point.latLng() = LatLng(latitude, longitude)

internal fun MainActivity.mapScreen(region: OfflineRegion? = null) {
    page(R.string.map)
    load {
        val prefs = settings.data.first()
        val online = region == null && prefs[networkDisabledPref] != true && prefs[onlinePref] == true
        val mapBox = stack()
        content.addView(mapBox)
        if (online || region?.imported == false) {
            val attribution = paragraph(getString(R.string.map_attribution), size = 13f)
            attribution.setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://openfreemap.org/quick_start/#attribution")))
            }
        }
        val controls = stack()
        content.addView(controls)
        val filters = stack().apply { visibility = android.view.View.GONE }
        content.addView(filters)
        val due = check(R.string.route_due, parent = filters)
        val health = choices(R.string.health, listOf(getString(R.string.all)) + Health.entries.map { getString(it.label) }, parent = filters)
        val query = input(R.string.search, parent = filters)
        val textBox = stack()
        content.addView(textBox)
        fun attach() {
            load {
                val filter = MapTreeFilter(query.value(), Health.entries.getOrNull(health.selectedItemPosition - 1), due.isChecked)
                val candidates = when {
                    query.value().isNotBlank() -> dao.search(filter.pattern, false, filter.health, null, null, true, MAP_LIMIT, 0)
                    due.isChecked -> dao.dueOnMap(today(), MAP_LIMIT)
                    else -> dao.mapped(MAP_LIMIT)
                }
                val records = candidates.filter(filter::matches)
                val areas = dao.areas()
                val route = model.routeShape.ifEmpty { listOfNotNull(model.routeOrigin) + model.routeIds.mapNotNull { dao.tree(it)?.point() } }
                mapBox.removeAllViews()
                activeMap?.apply { onPause(); onStop(); onDestroy() }
                renderMap(online, records, areas, route, mapBox, region, filter)
                textBox.removeAllViews()
                paragraph(getString(R.string.map_legend), textBox)
                if (!model.routeOnRoads && route.size > 1) paragraph(getString(R.string.routing_estimated), textBox)
                paragraph(getString(R.string.map_limit, MAP_LIMIT), textBox)
                button(R.string.map_text, textBox) {
                    page(R.string.map_text) { mapScreen() }
                    val list = content
                    var offset = 0
                    fun next() {
                        val page = records.drop(offset).take(50)
                        page.forEach { tree -> treeRow(tree, list) { treeDetails(tree.id) { mapScreen() } } }
                        offset += page.size
                        if (offset < records.size) {
                            val more = button(R.string.next_page, list) {}
                            more.setOnClickListener { list.removeView(more); next() }
                        }
                    }
                    next()
                }
            }
        }
        button(R.string.filters, controls) {
            filters.visibility = if (filters.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE
        }
        button(R.string.search_action, filters) { attach() }
        button(R.string.offline_regions, controls) {
            activeMap?.getMapAsync { map ->
                val bounds = map.projection.visibleRegion.latLngBounds
                val west = ((bounds.longitudeWest + 540) % 360) - 180
                val east = ((bounds.longitudeEast + 540) % 360) - 180
                val area = TileRegion(SearchBounds(bounds.latitudeSouth, bounds.latitudeNorth, west, east),
                    map.cameraPosition.zoom.toInt().coerceIn(0, 14), (map.cameraPosition.zoom.toInt() + 2).coerceIn(0, 14))
                offlineScreen(area)
            } ?: offlineScreen()
        }
        button(if (online) R.string.offline_map else R.string.online_map, controls) {
            fun switch() = act { settings.edit { it[onlinePref] = !online }; mapScreen() }
            if (prefs[networkDisabledPref] == true) settingsScreen()
            else if (online) switch() else confirm(R.string.maps_consent, R.string.online_map) { switch() }
        }
        button(R.string.current_position, controls) {
            locate { fix -> activeMap?.getMapAsync { it.animateCamera(CameraUpdateFactory.newLatLngZoom(fix.point().latLng(), 16.0)) } }
        }
        attach()
    }
}

private fun MainActivity.renderMap(online: Boolean, trees: List<Tree>, areas: List<PlantingArea>, route: List<Point>,
    parent: LinearLayout, region: OfflineRegion?, filter: MapTreeFilter) {
    MapLibre.getInstance(this)
    MapLibre.setConnected(online)
    val mapView = MapView(this)
    activeMap = mapView
    parent.addView(mapView, LinearLayout.LayoutParams(-1, dp(350)))
    mapView.onCreate(null)
    mapView.onStart()
    mapView.onResume()
    mapView.addOnDidFailLoadingMapListener { message(R.string.map_failed) }
    mapView.getMapAsync { map ->
        val center = region?.center() ?: model.lastPosition?.point() ?: trees.firstNotNullOfOrNull(Tree::point) ?: route.firstOrNull()
        map.moveCamera(CameraUpdateFactory.newLatLngZoom((center ?: Point(0.0, 0.0)).latLng(), region?.minZoom?.toDouble() ?: if (center == null) 1.2 else 14.0))
        val local = Style.Builder().fromJson(region?.let { OfflineRegions(this).style(it, dark()) } ?: LocalMap.localStyle(dark()))
        val builder = if (online) Style.Builder().fromUri(OpenFreeMap.style(dark())) else local
        val overlay = Style.OnStyleLoaded { style ->
            style.addInventoryLayers(trees, areas)
            bindTreeViewport(mapView, map, style, filter)
            style.addRouteLayer(route, model.routeOnRoads)
            bindMapTreeClicks(map)
        }
        if (online) {
            var fallback = false
            mapView.addOnDidFailLoadingMapListener {
                if (!fallback) {
                    fallback = true
                    map.setStyle(local, overlay)
                }
            }
        }
        map.setStyle(builder, overlay)
    }
}

private fun Style.addInventoryLayers(trees: List<Tree>, areas: List<PlantingArea>) {
    val shapes = areas.mapNotNull { area ->
        val boundary = runCatching { areaPoints(area.geometry) }.getOrNull().orEmpty().map { it.geo() }
        when {
            boundary.size >= 3 -> Feature.fromGeometry(Polygon.fromLngLats(listOf(boundary + boundary.first())))
            boundary.size == 1 -> Feature.fromGeometry(boundary.first())
            else -> null
        }
    }
    addSource(GeoJsonSource("areas", FeatureCollection.fromFeatures(shapes)))
    addLayer(FillLayer("area_fill", "areas").withProperties(fillColor("#588D53"), fillOpacity(0.29f)))
    addLayer(CircleLayer("area_points", "areas").withProperties(circleColor("#588D53"), circleRadius(7f)))
    addSource(GeoJsonSource("trees", treeFeatures(trees),
        GeoJsonOptions().withCluster(true).withClusterRadius(38).withClusterMaxZoom(16)))
    addLayer(CircleLayer("clusters", "trees").withFilter(has("point_count"))
        .withProperties(circleColor("#365E46"), circleRadius(14f), circleStrokeWidth(2f), circleStrokeColor("#FFFFFF")))
    addLayer(CircleLayer("due_ring", "trees").withFilter(all(not(has("point_count")), eq(get("due"), true)))
        .withProperties(circleColor("#096C9A"), circleRadius(14f)))
    addLayer(CircleLayer("tree_points", "trees").withFilter(not(has("point_count")))
        .withProperties(circleColor(toColor(get("color"))), circleRadius(toNumber(get("radius"))),
            circleStrokeWidth(2f), circleStrokeColor("#FFFFFF")))
}

private fun Style.addRouteLayer(route: List<Point>, onRoads: Boolean) {
    if (route.size <= 1) return
    addSource(GeoJsonSource("route", Feature.fromGeometry(LineString.fromLngLats(route.map { it.geo() }))))
    addLayerBelow(LineLayer("route_line", "route").withProperties(lineColor("#096C9A"), lineWidth(3f),
        lineDasharray(if (onRoads) arrayOf(1f, 0f) else arrayOf(1f, 2f))), "tree_points")
}

private fun MainActivity.bindMapTreeClicks(map: MapLibreMap) {
    map.addOnMapClickListener { point ->
        val pixel = map.projection.toScreenLocation(point)
        val tree = map.queryRenderedFeatures(pixel, "tree_points").firstOrNull()?.id()
        val cluster = map.queryRenderedFeatures(pixel, "clusters").isNotEmpty()
        if (tree != null) mapTreeActions(tree) { mapScreen() }
        else if (cluster) map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, map.cameraPosition.zoom + 2))
        tree != null || cluster
    }
}

internal fun MainActivity.pickPoint(initial: Point?, callback: (Point, android.location.Location?) -> Unit) {
    act {
        val prefs = settings.data.first()
        val online = prefs[networkDisabledPref] != true && prefs[onlinePref] == true
        MapLibre.getInstance(this)
        MapLibre.setConnected(online)
        val form = stack()
        paragraph(getString(R.string.point_help), form)
        val view = MapView(this)
        form.addView(view, LinearLayout.LayoutParams(-1, dp(390)))
        val dialog = MaterialAlertDialogBuilder(this).setTitle(R.string.choose_point).setView(form)
            .setNegativeButton(R.string.cancel, null).create()
        view.onCreate(null)
        dialog.setOnDismissListener { view.onPause(); view.onStop(); view.onDestroy() }
        dialog.show()
        view.onStart()
        view.onResume()
        view.getMapAsync { map ->
            val center = initial ?: model.lastPosition?.point()
            map.moveCamera(CameraUpdateFactory.newLatLngZoom((center ?: Point(0.0, 0.0)).latLng(), if (center == null) 1.1 else 15.0))
            map.setStyle(if (online) Style.Builder().fromUri(OpenFreeMap.style(dark())) else Style.Builder().fromJson(LocalMap.localStyle(dark())))
            map.addOnMapClickListener {
                callback(Point(it.latitude, it.longitude), null)
                dialog.dismiss()
                true
            }
        }
    }
}

internal fun MainActivity.nearbyScreen() {
    page(R.string.nearby) { treeList() }
    val radius = input(R.string.radius, 500, mode = DECIMAL)
    val actions = stack()
    content.addView(actions)
    val form = stack().apply { visibility = android.view.View.GONE }
    content.addView(form)
    val rows = stack()
    load {
        val all = getString(R.string.all)
        val projects = dao.projects()
        val areas = dao.areas()
        val due = check(R.string.route_due, parent = form)
        val species = input(R.string.species, parent = form)
        val health = choices(R.string.health, listOf(all) + Health.entries.map { getString(it.label) }, parent = form)
        val project = choices(R.string.project, listOf(all) + projects.map(Project::name), parent = form)
        val area = choices(R.string.area, listOf(all) + areas.map(PlantingArea::name), parent = form)
        fun results(fix: android.location.Location) = load {
            val distance = radius.decimal() ?: 500.0
            require(distance in 1.0..100_000.0)
            rows.removeAllViews()
            paragraph(getString(R.string.accuracy, count(fix.accuracy)), rows)
            val records = model.nearby(fix.point(), distance).filter { (tree, _) ->
                val now = today()
                (!due.isChecked || tree.nextWater?.let { it <= now } == true || tree.maintenance?.let { it <= now } == true) &&
                    (health.selectedItemPosition == 0 || health.selectedItemPosition - 1 == tree.health.ordinal) &&
                    (project.selectedItemPosition == 0 || projects[project.selectedItemPosition - 1].id == tree.projectId) &&
                    (area.selectedItemPosition == 0 || areas[area.selectedItemPosition - 1].id == tree.areaId) &&
                    (tree.scientific.contains(species.value(), true) || tree.common.contains(species.value(), true))
            }
            if (records.isEmpty()) paragraph(getString(R.string.empty_trees), rows)
            else button(R.string.routes, rows) { routeScreen(records.map { it.first.id }) }
            records.forEach { (tree, metres) ->
                button(getString(R.string.tree_summary, tree.name, distanceLabel(metres)), rows) {
                    treeDetails(tree.id) { nearbyScreen() }
                }
            }
        }
        button(R.string.gps, actions, true) { locate { results(it) } }
        button(R.string.search_action, actions) { model.lastPosition?.let { results(it) } ?: locate { results(it) } }
        button(R.string.filters, actions) {
            form.visibility = if (form.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE
        }
        content.addView(rows)
    }
}

internal fun MainActivity.compassScreen(tree: Tree, back: () -> Unit) {
    val destination = tree.point() ?: return
    page(R.string.navigation, back)
    heading(tree.name, size = 22f)
    paragraph(tree.reference)
    load {
        val photo = dao.photos(tree.id, null, null, 0).firstOrNull()
        if (photo != null) {
            val file = photoFiles.thumbnail(photo.id)
            val bitmap = withContext(Dispatchers.IO) {
                android.graphics.BitmapFactory.decodeFile(if (file.exists()) file.path else photoFiles.image(photo.id).path,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = if (file.exists()) 1 else 6 })
            }
            val image = android.widget.ImageView(this@compassScreen).apply {
                contentDescription = getString(R.string.photo)
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                setImageBitmap(bitmap)
            }
            content.addView(image, LinearLayout.LayoutParams(-1, dp(120)))
        }
    }
    val distance = paragraph("")
    val bearing = paragraph("")
    val relative = paragraph("")
    val accuracy = paragraph("")
    var azimuth: Double? = null
    var heading: Double? = null
    var declination = 0f
    fun updateRelative() {
        val angle = azimuth
        val phone = heading
        if (angle != null && phone != null) relative.text =
            getString(R.string.relative_bearing, count(((angle - phone - declination + 720) % 360).roundToInt() % 360))
    }
    fun display(fix: android.location.Location) {
        azimuth = fix.point().bearingTo(destination)
        declination = GeomagneticField(fix.latitude.toFloat(), fix.longitude.toFloat(), fix.altitude.toFloat(), fix.time).declination
        distance.text = distanceLabel(fix.point().distanceTo(destination))
        bearing.text = getString(R.string.bearing, count(requireNotNull(azimuth).roundToInt() % 360))
        accuracy.text = getString(R.string.accuracy, count(fix.accuracy))
        updateRelative()
    }
    model.lastPosition?.let(::display)
    val manager = getSystemService(SensorManager::class.java)
    val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    if (sensor == null) paragraph(getString(R.string.sensor_unavailable))
    else {
        val listener = object : SensorEventListener {
            private val matrix = FloatArray(9)
            private val orientation = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                heading = Math.toDegrees(orientation[0].toDouble())
                updateRelative()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val observer = object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onResume(owner: androidx.lifecycle.LifecycleOwner) {
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
            override fun onPause(owner: androidx.lifecycle.LifecycleOwner) { manager.unregisterListener(listener) }
        }
        lifecycle.addObserver(observer)
        screenCleanup = { manager.unregisterListener(listener); lifecycle.removeObserver(observer) }
    }
    paragraph(getString(R.string.compass_help))
    button(R.string.gps, primary = true) { locate(::display) }
    button(R.string.external_navigation) {
        val uri = Uri.parse("geo:${destination.latitude},${destination.longitude}?q=${destination.latitude},${destination.longitude}")
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        catch (error: android.content.ActivityNotFoundException) { message(R.string.no_navigation_app) }
    }
}

internal fun MainActivity.routeScreen(initial: List<String> = emptyList()) {
    if (model.routeIds.isNotEmpty()) {
        activeRoute()
        return
    }
    page(R.string.routes) { openTab(R.string.more) }
    var origin: Point? = model.lastPosition?.takeIf {
        android.os.SystemClock.elapsedRealtime() - it.elapsedRealtimeNanos / 1_000_000 < 120_000
    }?.point()
    val start = paragraph(origin?.let { getString(R.string.coordinates, coordinate(it.latitude), coordinate(it.longitude)) }
        ?: getString(R.string.no_position))
    fun from(point: Point) {
        origin = point
        start.text = getString(R.string.coordinates, coordinate(point.latitude), coordinate(point.longitude))
    }
    button(R.string.current_position) { locate { from(it.point()) } }
    button(R.string.choose_point) { pickPoint(origin) { point, _ -> from(point) } }
    button(R.string.saved_origins) {
        act {
            val saved = dao.routePoints()
            if (saved.isEmpty()) message(R.string.empty_items)
            else MaterialAlertDialogBuilder(this@routeScreen).setTitle(R.string.saved_origins)
                .setItems(saved.map(RoutePoint::label).toTypedArray()) { _, index -> from(saved[index].point()) }.show()
        }
    }
    fun savePoint(water: Boolean) {
        val point = origin
        if (point == null) {
            message(R.string.invalid_input)
            return
        }
        val form = stack()
        val name = input(R.string.name, parent = form)
        val notes = input(R.string.notes, parent = form, mode = NOTES)
        formDialog(if (water) R.string.new_water_point else R.string.new_origin, form) {
            require(name.value().isNotBlank())
            dao.save(RoutePoint(label = name.value(), latitude = point.latitude, longitude = point.longitude,
                water = water, notes = notes.value()))
            message(R.string.record_saved)
            true
        }
    }
    button(R.string.new_origin) { savePoint(false) }
    button(R.string.new_water_point) { savePoint(true) }
    val options = stack().apply { visibility = android.view.View.GONE }
    button(R.string.details) {
        options.visibility = if (options.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE
    }
    content.addView(options)
    val round = check(R.string.round_trip, parent = options)
    val mode = choices(R.string.mode, listOf(R.string.walking, R.string.cycling, R.string.driving).map(::getString), parent = options)
    val engine = choices(R.string.routing_engine, listOf(R.string.routing_estimated, R.string.routing_offline,
        R.string.routing_online).map(::getString), parent = options)
    val endpoint = input(R.string.routing_url, getSharedPreferences("display", MODE_PRIVATE_VALUE).getString("routing_endpoint", ""), options)
    endpoint.visibility = android.view.View.GONE
    (endpoint.parent.parent as android.view.View).visibility = android.view.View.GONE
    val strategy = choices(R.string.strategy, listOf(R.string.shortest, R.string.priority, R.string.custom_order).map(::getString), parent = options)
    val roadCosts = check(R.string.road_costs, parent = options)
    fun updateRoadOptions() {
        val available = engine.selectedItemPosition != 0 && strategy.selectedItemPosition == 0
        roadCosts.isEnabled = available
        if (!available) roadCosts.isChecked = false
        endpoint.visibility = if (engine.selectedItemPosition == 2) android.view.View.VISIBLE else android.view.View.GONE
        (endpoint.parent.parent as android.view.View).visibility = endpoint.visibility
    }
    val optionListener = object : android.widget.AdapterView.OnItemSelectedListener {
        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
            updateRoadOptions()
        }
    }
    engine.onItemSelectedListener = optionListener
    strategy.onItemSelectedListener = optionListener
    updateRoadOptions()
    val minutes = input(R.string.care_minutes, 5, options, DECIMAL)
    val capacity = input(R.string.water_capacity, parent = options, mode = DECIMAL)
    val selected = linkedSetOf<String>().apply { addAll(initial) }
    val summary = paragraph(getString(R.string.selected, selected.size))
    button(R.string.route_due) {
        act {
            selected.addAll(dao.dueOnMap(today(), 250).map(Tree::id))
            summary.text = getString(R.string.selected, selected.size)
        }
    }
    button(R.string.nearby) {
        fun selectNearby(point: Point) {
            act {
                selected.addAll(model.nearby(point, 5_000.0).map { it.first.id })
                summary.text = getString(R.string.selected, selected.size)
            }
        }
        val point = origin
        if (point == null) locate { fix -> from(fix.point()); selectNearby(fix.point()) }
        else selectNearby(point)
    }
    button(R.string.route_targets) {
        act {
            val trees = (initial.mapNotNull { dao.tree(it) } + dao.mapped(250)).distinctBy(Tree::id).filter { it.point() != null }
            val chosen = selected.toMutableSet()
            MaterialAlertDialogBuilder(this).setTitle(R.string.route_targets)
                .setMultiChoiceItems(trees.map(Tree::name).toTypedArray(), trees.map { it.id in chosen }.toBooleanArray()) { _, index, checked ->
                    if (checked) chosen.add(trees[index].id) else chosen.remove(trees[index].id)
                }.setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.done) { _, _ ->
                    selected.clear()
                    selected.addAll(chosen)
                    summary.text = getString(R.string.selected, selected.size)
                }.show()
        }
    }
    fun plan() {
        val point = origin
        if (point == null || selected.isEmpty()) {
            message(R.string.invalid_input)
        } else act {
            val trees = selected.mapNotNull { dao.tree(it) }.associateBy(Tree::id)
            val stops = trees.values.mapNotNull { tree -> tree.point()?.let { Stop(tree.id, it) } }
            require(stops.isNotEmpty())
            val initialOrder = when (strategy.selectedItemPosition) {
                1 -> stops.sortedBy { stop ->
                    val tree = trees.getValue(stop.id)
                    minOf(tree.maintenance ?: "9999", tree.nextWater ?: "9999")
                }
                2 -> stops
                else -> withContext(Dispatchers.Default) { optimizeRoute(point, stops, round.isChecked) }
            }
            val provider = when (engine.selectedItemPosition) {
                1 -> BRouterProvider(applicationContext)
                2 -> HttpsBRouterProvider(endpoint.value()).also {
                    require(settings.data.first()[networkDisabledPref] != true)
                    getSharedPreferences("display", MODE_PRIVATE_VALUE).edit().putString("routing_endpoint", endpoint.value()).apply()
                }
                else -> null
            }
            val travel = TravelMode.entries[mode.selectedItemPosition]
            val optimized = if (roadCosts.isChecked && provider != null)
                roadOptimization(point, stops, round.isChecked, provider, travel) else null
            val ordered = optimized?.stops ?: initialOrder
            val waypoints = listOf(point) + ordered.map(Stop::point) + if (round.isChecked) listOf(point) else emptyList()
            val real = if (roadCosts.isChecked) optimized?.shape.orEmpty() else if (provider == null) emptyList() else try {
                provider.path(waypoints, travel)
            } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
                emptyList()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                emptyList()
            }
            if (provider != null && real.isEmpty()) message(R.string.routing_fallback)
            val km = if (real.isNotEmpty()) real.zipWithNext { a, b -> a.distanceTo(b) }.sum() / 1000
                else routeLength(point, ordered, round.isChecked) / 1000
            val water = trees.values.sumOf { it.litres ?: 0.0 }
            val limit = capacity.decimal()
            val care = minutes.whole() ?: 0
            require(care in 0..1440 && (limit == null || limit.isFinite() && limit >= 0))
            val speed = TravelMode.entries[mode.selectedItemPosition].kilometricSpeed
            val lines = listOf(if (real.isNotEmpty()) getString(R.string.routing_real, ordered.size, count(km), getString(R.string.unit_km))
                else getString(R.string.tree_summary, getString(R.string.selected, ordered.size), distanceLabel(km * 1000)),
                getString(R.string.route_time, (km / speed * 60).roundToInt(), (care * ordered.size).toInt()),
                getString(R.string.stat_line, labelUnit(R.string.water_label, units().volume), count(units().volume.measure.fromBase(water)))) + (if (limit != null && water > limit)
                listOf(getString(R.string.capacity_exceeded)) else emptyList()) + ordered.map { trees.getValue(it.id).name }
            val dialog = MaterialAlertDialogBuilder(this).setTitle(R.string.routes).setMessage(lines.joinToString("\n"))
                .setNegativeButton(R.string.cancel, null)
            dialog.setPositiveButton(R.string.start_route) { _, _ ->
                    model.routeIds = ordered.map(Stop::id).toMutableList()
                    model.skippedIds.clear()
                    model.routeOrigin = point
                    model.routeShape = real.ifEmpty { waypoints }
                    model.routeOnRoads = real.isNotEmpty()
                    model.paused = false
                    model.preserveRoute()
                    activeRoute()
            }
            dialog.show()
        }
    }
    binding.primaryActions.visibility = android.view.View.VISIBLE
    button(R.string.plan_route, binding.primaryActions, primary = true) {
        if (engine.selectedItemPosition == 2)
            confirm(if (roadCosts.isChecked) R.string.road_costs_permission else R.string.routing_permission, R.string.plan_route, ::plan)
        else plan()
    }
}

private fun MainActivity.activeRoute() {
    page(R.string.routes)
    fun advance() {
        if (model.routeIds.isNotEmpty()) {
            model.routeIds.removeAt(0)
        }
        if (model.routeIds.isEmpty()) {
            message(R.string.route_finished)
        }
        model.preserveRoute()
        activeRoute()
    }
    load {
        val current = model.routeIds.firstOrNull()
        val tree = current?.let { dao.tree(it) }
        if (tree == null) {
            paragraph(getString(R.string.route_finished))
            button(R.string.plan_route) { model.routeIds.clear(); routeScreen() }
            return@load
        }
        heading(tree.name, size = 26f)
        paragraph(getString(R.string.selected, model.routeIds.size))
        button(if (model.paused) R.string.resume else R.string.pause) { model.paused = !model.paused; model.preserveRoute(); activeRoute() }
        if (!model.paused) {
            val status = paragraph("")
            button(R.string.gps) {
                locate { fix ->
                    val metres = fix.point().distanceTo(requireNotNull(tree.point()))
                    val near = if (fix.hasAccuracy() && fix.accuracy <= 25 && metres <= maxOf(12f, fix.accuracy)) {
                        getString(R.string.near_stop) + "\n"
                    } else ""
                    status.text = near + distanceLabel(metres) +
                        "\n" + getString(R.string.accuracy, count(fix.accuracy))
                }
            }
            button(R.string.navigation) { compassScreen(tree) { activeRoute() } }
            button(R.string.arrived) { eventEditor(tree, EventKind.INSPECTION) { activeRoute() } }
            button(R.string.event_watering, primary = true) { eventEditor(tree, EventKind.WATERING) { activeRoute() } }
            button(R.string.add_event) { eventEditor(tree) { activeRoute() } }
            button(R.string.take_photo) { launchCamera(tree.id, tree.areaId, { activeRoute() }) }
            button(R.string.stop_done) { eventEditor(tree, EventKind.INSPECTION, clearMaintenance = true) { advance() } }
            button(R.string.skip) { model.skippedIds.add(tree.id); advance() }
            button(R.string.adjourn) {
                val form = stack()
                val date = input(R.string.schedule_date, LocalDate.now().plusDays(1), form)
                formDialog(R.string.adjourn, form) {
                    val day = LocalDate.parse(date.value())
                    dao.rescheduleMaintenance(tree.id, day.toString())
                    advance()
                    true
                }
            }
        }
        if (model.routeShape.size >= 2) button(R.string.route_export) {
            val shape = model.routeShape
            val road = model.routeOnRoads
            documentCallback = { uri -> act { portable.exportRoute(uri, shape, road); message(R.string.record_saved) } }
            createDocument.launch("freeroots-route.gpx")
        }
        val water = dao.routePoints().filter(RoutePoint::water)
        if (water.isNotEmpty()) button(R.string.water_points) {
            MaterialAlertDialogBuilder(this@activeRoute).setTitle(R.string.water_points)
                .setItems(water.map(RoutePoint::label).toTypedArray()) { _, index ->
                    val supply = water[index]
                    compassScreen(Tree(name = supply.label, latitude = supply.latitude, longitude = supply.longitude,
                        reference = supply.notes)) { activeRoute() }
                }.show()
        }
        button(R.string.end_route) {
            model.routeIds.clear()
            model.routeOrigin = null
            model.routeShape = emptyList()
            model.preserveRoute()
            routeScreen()
        }
    }
}
