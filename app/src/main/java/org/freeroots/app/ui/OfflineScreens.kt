package org.freeroots.app.ui

import androidx.datastore.preferences.core.edit
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.freeroots.app.R
import org.freeroots.app.field.OfflineRegion
import org.freeroots.app.field.OfflineRegions
import org.freeroots.app.settings
import org.freeroots.core.TileRegion

internal fun MainActivity.offlineScreen(visible: TileRegion? = null) {
    page(R.string.offline_regions) { mapScreen() }
    paragraph(getString(R.string.offline_region_notice))
    val library = OfflineRegions(this)
    if (visible != null) button(R.string.download_visible, primary = true) { downloadRegion(visible) }
    button(R.string.import_map) {
        documentCallback = { uri ->
            val form = stack()
            val name = input(R.string.region_name, parent = form)
            formDialog(R.string.import_map, form) {
                require(name.value().isNotBlank())
                act {
                    library.import(name.value(), uri)
                    offlineScreen(visible)
                }
                true
            }
        }
        openDocument.launch(arrayOf("*/*"))
    }
    load {
        val regions = library.list()
        if (regions.isEmpty()) paragraph(getString(R.string.empty_items))
        regions.forEach { region ->
            button(region.name) { mapScreen(region) }
            paragraph(getString(R.string.saved_size, count(region.bytes / 1_000_000.0)))
            if (!region.imported) button(R.string.region_update) { downloadRegion(region.area(), region) }
            button(R.string.region_delete) {
                confirm(R.string.region_delete_confirm, R.string.region_delete) {
                    act { library.delete(region); offlineScreen(visible) }
                }
            }
        }
    }
}

private fun MainActivity.downloadRegion(area: TileRegion, replace: OfflineRegion? = null) {
    val form = stack()
    val name = input(R.string.region_name, replace?.name, form)
    val min = input(R.string.min_zoom, area.minZoom, form, DECIMAL)
    val max = input(R.string.max_zoom, area.maxZoom, form, DECIMAL)
    val estimate = paragraph("", form)
    fun chosen(): TileRegion = TileRegion(area.bounds, requireNotNull(min.whole()).toInt(), requireNotNull(max.whole()).toInt())
    fun estimate(): Int {
        val tiles = chosen().tiles().take(OfflineRegions.MAX_TILES + 1).count()
        estimate.text = getString(R.string.download_estimate, tiles, count((tiles * 0.035).coerceAtMost(50.0)))
        return tiles
    }
    estimate()
    button(R.string.search_action, form) { runCatching { estimate() }.onFailure { message(R.string.invalid_input) } }
    formDialog(R.string.download_region, form, R.string.download_region) {
        require(name.value().isNotBlank() && estimate() in 1..OfflineRegions.MAX_TILES)
        val region = chosen()
        val title = name.value()
        act {
            val prefs = settings.data.first()
            if (prefs[networkDisabledPref] == true) settingsScreen()
            else if (prefs[onlinePref] == true) beginDownload(title, region, replace)
            else confirm(R.string.maps_consent, R.string.online_map) {
                act { settings.edit { it[onlinePref] = true }; beginDownload(title, region, replace) }
            }
        }
        true
    }
}

private fun MainActivity.beginDownload(name: String, area: TileRegion, replace: OfflineRegion?) {
    val dialog = MaterialAlertDialogBuilder(this).setTitle(R.string.download_region)
        .setMessage(R.string.download_start).setNegativeButton(R.string.cancel, null).create()
    dialog.show()
    val job = lifecycleScope.launch {
        try {
            OfflineRegions(this@beginDownload).download(name, area, replace) { done, total ->
                withContext(Dispatchers.Main) { dialog.setMessage(getString(R.string.download_progress, done, total)) }
            }
            dialog.setOnDismissListener(null)
            dialog.dismiss()
            offlineScreen(area)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.w("FreeRoots", "Offline region failed: ${error.javaClass.simpleName}")
            dialog.dismiss()
            message(R.string.operation_failed)
        }
    }
    dialog.setOnDismissListener { job.cancel() }
}
