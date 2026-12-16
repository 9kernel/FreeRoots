package org.freeroots.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PlantingSession(
    val template: Tree, val count: Int = 0, val lastId: String? = null, val pendingId: String? = null
)

class PlantingSessions(context: Context, private val dao: InventoryDao) {
    private val prefs = context.getSharedPreferences("planting_session", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun save(session: PlantingSession) {
        check(prefs.edit().putString("active", json.encodeToString(session)).commit())
    }

    suspend fun resume(): PlantingSession? {
        val session = prefs.getString("active", null)?.let { json.decodeFromString<PlantingSession>(it) } ?: return null
        val pending = session.pendingId ?: return session
        val resolved = if (dao.tree(pending) != null) session.copy(count = session.count + 1, lastId = pending, pendingId = null)
            else session.copy(pendingId = null)
        save(resolved)
        return resolved
    }

    fun end() {
        check(prefs.edit().remove("active").commit())
    }
}

fun Tree.sessionTemplate() = copy(id = newId(), sequence = 0, name = "", latitude = null, longitude = null,
    altitude = null, accuracy = null, reference = "", address = "")
