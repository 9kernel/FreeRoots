package org.freeroots.app.ui

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.first
import org.freeroots.app.settings
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.freeroots.app.R
import org.freeroots.app.field.OpenFreeMap
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.floor

private val lastNativeMap = longPreferencesKey("last_native_map")

private suspend fun MainActivity.nativeMaps(): List<OfflineRegion> = suspendCancellableCoroutine { continuation ->
    MapLibre.getInstance(this)
    OfflineManager.getInstance(this).listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
        override fun onList(offlineRegions: Array<OfflineRegion>?) {
            if (continuation.isActive) continuation.resume(offlineRegions?.toList().orEmpty())
        }
        override fun onError(error: String) {
            if (continuation.isActive) continuation.resumeWithException(IllegalStateException(error))
        }
    })
}

internal suspend fun MainActivity.preferredOfflineMap(): OfflineRegion? {
    val preferred = settings.data.first()[lastNativeMap]
    val available = try { nativeMaps() }
        catch (error: CancellationException) { throw error }
        catch (error: IllegalStateException) {
            android.util.Log.w("FreeRoots", "Offline map list unavailable", error)
            emptyList()
        }
    val regions = available.sortedWith(compareByDescending<OfflineRegion> { it.id == preferred }.thenByDescending { it.id })
    for (region in regions) {
        val complete = suspendCancellableCoroutine { continuation ->
            region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                override fun onStatus(status: OfflineRegionStatus?) {
                    if (continuation.isActive) continuation.resume(status?.isComplete == true)
                }
                override fun onError(error: String?) {
                    if (continuation.isActive) continuation.resume(false)
                }
            })
        }
        if (complete) return region
    }
    return null
}

private fun OfflineRegion.name(): String = runCatching {
    JSONObject(metadata.toString(Charsets.UTF_8)).getString("name")
}.getOrDefault(id.toString())

internal fun MainActivity.downloadVisibleMap(view: MapView, online: Boolean, networkDisabled: Boolean) {
    if (networkDisabled) { settingsScreen(); return }
    if (!online) { enableOnlineMap(); return }
    view.getMapAsync { map ->
        val zoom = floor(map.cameraPosition.zoom).toInt()
        if (zoom < 8) { message(R.string.map_zoom_help); return@getMapAsync }
        val visible = map.projection.visibleRegion.latLngBounds
        fun wrap(value: Double) = ((value + 540) % 360) - 180
        val west = wrap(visible.longitudeWest)
        val east = wrap(visible.longitudeEast)
        val bounds = LatLngBounds.from(visible.latitudeNorth, east, visible.latitudeSouth, west)
        val dark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val form = stack()
        val name = input(R.string.region_name, dates(org.freeroots.app.data.today()), form)
        paragraph(getString(R.string.map_download_help), form)
        formDialog(R.string.map_download, form, R.string.download_region) {
            require(name.value().isNotBlank())
            val definition = OfflineTilePyramidRegionDefinition(OpenFreeMap.style(dark), bounds,
                (zoom - 1).coerceAtLeast(0).toDouble(), (zoom + 2).coerceAtMost(18).coerceAtLeast(zoom).toDouble(),
                resources.displayMetrics.density)
            val metadata = JSONObject().put("name", name.value()).toString().toByteArray(Charsets.UTF_8)
            OfflineManager.getInstance(this).createOfflineRegion(definition, metadata,
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) { if (!isDestroyed) downloadNativeRegion(offlineRegion) }
                    override fun onError(error: String) { if (!isDestroyed) message(R.string.operation_failed) }
                })
            true
        }
    }
}

private fun MainActivity.downloadNativeRegion(region: OfflineRegion) {
    MapLibre.setConnected(true)
    val dialog = MaterialAlertDialogBuilder(this).setTitle(R.string.map_download)
        .setMessage(R.string.download_start).setNegativeButton(R.string.cancel, null).create()
    val observer = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) { region.setDownloadState(OfflineRegion.STATE_INACTIVE) }
    }
    lifecycle.addObserver(observer)
    var completed = false
    dialog.setOnDismissListener {
        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
        lifecycle.removeObserver(observer)
        if (completed && !isFinishing && !isDestroyed) message(R.string.map_download_complete)
    }
    dialog.show()
    region.setObserver(object : OfflineRegion.OfflineRegionObserver {
        override fun onStatusChanged(status: OfflineRegionStatus) {
            if (!dialog.isShowing) return
            if (status.isComplete) {
                completed = true
                dialog.dismiss()
            } else {
                val percent = if (status.requiredResourceCount > 0)
                    (100 * status.completedResourceCount / status.requiredResourceCount).coerceIn(0, 99).toInt() else 0
                dialog.setMessage(getString(R.string.map_download_progress, percent))
            }
        }
        override fun onError(error: OfflineRegionError) {
            if (dialog.isShowing) { dialog.dismiss(); message(R.string.operation_failed) }
        }
        override fun mapboxTileCountLimitExceeded(limit: Long) {
            if (dialog.isShowing) { dialog.dismiss(); message(R.string.operation_failed) }
        }
    })
    region.setDownloadState(OfflineRegion.STATE_ACTIVE)
}

internal fun MainActivity.savedMapScreen() {
    page(R.string.map_saved) { mapScreen() }
    button(R.string.offline_regions) { offlineScreen() }
    load {
        val regions = nativeMaps()
        if (regions.isEmpty()) fieldLabel(getString(R.string.map_offline_help))
        regions.forEach { region ->
            val card = fieldCard()
            heading(region.name(), card, 20f)
            region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                override fun onStatus(status: OfflineRegionStatus?) {
                    if (status == null) { message(R.string.operation_failed); return }
                    if (status.isComplete) button(R.string.map, card, primary = true) {
                        mapViewport = null
                        act { settings.edit { it[lastNativeMap] = region.id }; mapScreen(native = region) }
                    } else button(R.string.map_resume, card) {
                        act {
                            val prefs = settings.data.first()
                            if (prefs[networkDisabledPref] == true) settingsScreen()
                            else if (prefs[onlinePref] == true) downloadNativeRegion(region)
                            else confirm(R.string.maps_consent, R.string.online_map) {
                                act {
                                    settings.edit { it[onlinePref] = true }
                                    downloadNativeRegion(region)
                                }
                            }
                        }
                    }
                }
                override fun onError(error: String?) { message(R.string.operation_failed) }
            })
            button(R.string.region_delete, card) {
                confirm(R.string.region_delete_confirm, R.string.region_delete) {
                    region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() { savedMapScreen() }
                        override fun onError(error: String) { message(R.string.operation_failed) }
                    })
                }
            }
        }
    }
}
