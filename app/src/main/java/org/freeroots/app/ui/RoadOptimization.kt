package org.freeroots.app.ui

import android.widget.ProgressBar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.freeroots.app.R
import org.freeroots.app.field.RoutingProvider
import org.freeroots.app.field.TravelMode
import org.freeroots.core.Point
import org.freeroots.core.RoadRoute
import org.freeroots.core.Stop
import org.freeroots.core.optimizeRoadRoute

internal suspend fun MainActivity.roadOptimization(
    origin: Point, stops: List<Stop>, roundTrip: Boolean, provider: RoutingProvider, mode: TravelMode
): RoadRoute? {
    val job = currentCoroutineContext()[Job]
    val dialog = MaterialAlertDialogBuilder(this).setMessage(R.string.road_costs_progress)
        .setView(ProgressBar(this))
        .setNegativeButton(R.string.cancel) { _, _ -> job?.cancel() }.create()
    dialog.setOnCancelListener { job?.cancel() }
    dialog.show()
    return try {
        withTimeoutOrNull(120_000L) {
            withContext(Dispatchers.Default) {
                optimizeRoadRoute(origin, stops, roundTrip) { points ->
                    try {
                        provider.path(points, mode)
                    } catch (error: TimeoutCancellationException) {
                        unavailableRoute(error)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: java.io.IOException) {
                        unavailableRoute(error)
                    } catch (error: android.os.RemoteException) {
                        unavailableRoute(error)
                    } catch (error: IllegalArgumentException) {
                        unavailableRoute(error)
                    } catch (error: NoSuchElementException) {
                        unavailableRoute(error)
                    } catch (error: IllegalStateException) {
                        unavailableRoute(error)
                    } catch (error: SecurityException) {
                        unavailableRoute(error)
                    }
                }
            }
        }
    } finally {
        dialog.dismiss()
    }
}

private fun unavailableRoute(error: Exception): List<Point>? {
    android.util.Log.w("FreeRoots", "Routing provider failed: ${error.javaClass.simpleName}")
    return null
}
