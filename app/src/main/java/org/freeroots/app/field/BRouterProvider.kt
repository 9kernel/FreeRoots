package org.freeroots.app.field

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import btools.routingapp.IBRouterService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import org.freeroots.core.Point
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class BRouterProvider(private val context: Context) : RoutingProvider {
    override suspend fun path(points: List<Point>, mode: TravelMode): List<Point> = withContext(Dispatchers.IO) {
        val intent = Intent().setClassName("btools.routingapp", "btools.routingapp.BRouterService")
        var connection: ServiceConnection? = null
        try {
            val service = withTimeout(4_000L) {
                suspendCancellableCoroutine { continuation ->
                    val client = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName, service: IBinder) {
                            if (continuation.isActive) continuation.resume(IBRouterService.Stub.asInterface(service))
                        }
                        override fun onServiceDisconnected(name: ComponentName) = Unit
                        override fun onNullBinding(name: ComponentName) {
                            if (continuation.isActive) continuation.resumeWithException(IOException("BRouter unavailable"))
                        }
                    }
                    if (context.bindService(intent, client, Context.BIND_AUTO_CREATE)) connection = client
                    else continuation.resumeWithException(IOException("BRouter unavailable"))
                }
            }
            val params = Bundle().apply {
                putString("lonlats", points.lonlats())
                putString("trackFormat", "json")
                putString("maxRunningTime", "12")
                putString("v", mode.vehicle)
                putString("fast", "1")
            }
            decodeRoute(service.getTrackFromParams(params) ?: throw IOException("No route"))
        } finally {
            connection?.let(context::unbindService)
        }
    }
}

class HttpsBRouterProvider(endpoint: String) : RoutingProvider {
    private val endpoint = URI(endpoint).also { uri ->
        require(uri.scheme == "https" && uri.host != null && uri.rawUserInfo == null && uri.query == null && uri.fragment == null)
    }

    override suspend fun path(points: List<Point>, mode: TravelMode): List<Point> = withContext(Dispatchers.IO) {
        val profile = when (mode) {
            TravelMode.WALKING -> "trekking-steps"
            TravelMode.CYCLING -> "trekking"
            TravelMode.DRIVING -> "car-fast"
        }
        val query = "lonlats=${points.lonlats()}&profile=$profile&alternativeidx=0&format=geojson"
        val request = URI(endpoint.scheme, null, endpoint.host, endpoint.port, endpoint.path, query, null).toURL()
        val connection = request.openConnection() as HttpURLConnection
        connection.connectTimeout = 7_000
        connection.readTimeout = 12_000
        connection.instanceFollowRedirects = false
        try {
            require(connection.responseCode == 200)
            require(connection.contentLength <= 4_000_000)
            val text = connection.inputStream.bufferedReader().use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(8_192)
                while (true) {
                    val size = reader.read(buffer)
                    if (size < 0) break
                    require(result.length + size <= 4_000_000)
                    result.append(buffer, 0, size)
                }
                result.toString()
            }
            decodeRoute(text)
        } finally { connection.disconnect() }
    }
}

private val TravelMode.vehicle get() = when (this) {
    TravelMode.WALKING -> "foot"
    TravelMode.CYCLING -> "bicycle"
    TravelMode.DRIVING -> "motorcar"
}

private fun List<Point>.lonlats() = joinToString("|") { "${it.longitude},${it.latitude}" }

internal fun decodeRoute(text: String): List<Point> {
    val root = Json.parseToJsonElement(text).jsonObject
    return root.getValue("features").jsonArray.flatMap { item ->
        val feature = item.jsonObject
        val geometry = feature.getValue("geometry").jsonObject
        if (geometry["type"]?.jsonPrimitive?.content != "LineString") emptyList()
        else geometry.getValue("coordinates").jsonArray.map {
            val coordinate = it.jsonArray
            require(coordinate.size >= 2)
            Point(coordinate[1].jsonPrimitive.double, coordinate[0].jsonPrimitive.double)
        }
    }.also { require(it.size in 2..80_000) }
}
