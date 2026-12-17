package org.freeroots.app.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.freeroots.app.data.ActivityPlan
import org.freeroots.app.data.AudioNote
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.Health
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.Photo
import org.freeroots.app.data.newId
import org.freeroots.app.data.recordCare
import java.io.File
import java.util.UUID

@Serializable
enum class AttachmentKind { PHOTO, AUDIO }

@Serializable
data class DraftAttachment(
    val id: String = newId(), val kind: AttachmentKind,
    val latitude: Double? = null, val longitude: Double? = null
)

@Serializable
data class JournalDraft(
    val id: String = newId(), val kind: EventKind = EventKind.NOTE, val timestamp: Long = System.currentTimeMillis(),
    val treeId: String? = null, val areaId: String? = null, val projectId: String? = null,
    val corrects: String? = null, val planId: String? = null, val groupId: String? = null,
    val clearMaintenance: Boolean = false, val notes: String = "", val title: String = "",
    val latitude: Double? = null, val longitude: Double? = null,
    val water: String = "", val amount: String = "", val amountUnit: String = "",
    val height: String = "", val diameter: String = "", val duration: String = "",
    val health: String = "", val units: String = "METRIC", val attachments: List<DraftAttachment> = emptyList()
)

class JournalDrafts(private val context: Context, private val database: InventoryDatabase) {
    private val prefs = context.getSharedPreferences("journal_drafts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val root = File(context.filesDir, "journal-drafts")
    private val photos = PhotoFiles(context, database)
    private val dao = database.inventory()

    private fun uuid(value: String): String {
        require(UUID.fromString(value).toString() == value)
        return value
    }

    private fun folder(id: String) = File(root, uuid(id)).apply { mkdirs() }

    fun file(draftId: String, attachment: DraftAttachment): File = File(folder(draftId),
        uuid(attachment.id) + if (attachment.kind == AttachmentKind.PHOTO) ".jpg" else ".m4a")

    fun thumbnail(draftId: String, attachment: DraftAttachment) = thumb(draftId, attachment)

    private fun thumb(draftId: String, attachment: DraftAttachment) = File(folder(draftId), "${uuid(attachment.id)}.thumb.jpg")

    fun save(draft: JournalDraft, synchronous: Boolean = false) {
        val edit = prefs.edit().putString(uuid(draft.id), json.encodeToString(draft))
        if (synchronous) check(edit.commit()) else edit.apply()
    }

    fun load(id: String): JournalDraft? = prefs.getString(uuid(id), null)?.let { json.decodeFromString<JournalDraft>(it) }

    fun list(): List<JournalDraft> = prefs.all.keys.mapNotNull { key ->
        runCatching { load(key) }.getOrNull()
    }.sortedByDescending(JournalDraft::timestamp)

    suspend fun stagePhoto(draftId: String, uri: Uri): DraftAttachment = withContext(Dispatchers.IO) {
        val attachment = DraftAttachment(kind = AttachmentKind.PHOTO)
        val image = file(draftId, attachment)
        val thumbnail = thumb(draftId, attachment)
        var prepared = false
        try {
            val point = photos.prepare(uri, image, thumbnail, context.getSharedPreferences("display", Context.MODE_PRIVATE)
                .getInt("photo_quality", 85))
            prepared = true
            attachment.copy(latitude = point?.latitude, longitude = point?.longitude)
        } finally {
            if (!prepared) {
                image.delete()
                thumbnail.delete()
            }
        }
    }

    fun remove(draftId: String, attachment: DraftAttachment) {
        file(draftId, attachment).delete()
        if (attachment.kind == AttachmentKind.PHOTO) thumb(draftId, attachment).delete()
    }

    suspend fun discard(draft: JournalDraft) = mutex.withLock {
        withContext(Dispatchers.IO) {
            cleanUnlinked(draft)
            forget(draft)
        }
    }

    private fun forget(draft: JournalDraft) {
        check(prefs.edit().remove(draft.id).commit())
        File(root, uuid(draft.id)).deleteRecursively()
    }

    private suspend fun cleanUnlinked(draft: JournalDraft) {
        for (attachment in draft.attachments) {
            when (attachment.kind) {
                AttachmentKind.PHOTO -> if (dao.photo(attachment.id) == null) {
                    photos.image(attachment.id).delete()
                    photos.thumbnail(attachment.id).delete()
                }
                AttachmentKind.AUDIO -> if (dao.audio(attachment.id) == null) {
                    audioFile(attachment.id).delete()
                }
            }
        }
    }

    private fun audioFile(id: String) = File(File(context.filesDir, "audio"), "${uuid(id)}.m4a")

    suspend fun recover() = mutex.withLock {
        if (recovered) return@withLock
        withContext(Dispatchers.IO) {
            val drafts = list()
            for (draft in drafts) {
                cleanUnlinked(draft)
                if (dao.event(draft.id) != null) {
                    forget(draft)
                } else {
                    val keep = draft.attachments.flatMap { listOf(file(draft.id, it), thumb(draft.id, it)) }.toSet()
                    File(root, draft.id).listFiles()?.filterNot { it in keep }?.forEach(File::delete)
                }
            }
            val ids = drafts.map(JournalDraft::id).toSet()
            root.listFiles()?.filter { it.isDirectory && it.name !in ids }?.forEach(File::deleteRecursively)
            recovered = true
        }
    }

    suspend fun commit(draft: JournalDraft, event: CareEvent, health: Health?, plan: ActivityPlan?, clearMaintenance: Boolean) =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                require(event.id == draft.id)
                save(draft, synchronous = true)
                try {
                    if (dao.event(event.id) == null) {
                        for (attachment in draft.attachments) {
                            val source = file(draft.id, attachment)
                            require(source.isFile && source.length() > 0)
                            when (attachment.kind) {
                                AttachmentKind.PHOTO -> {
                                    require(dao.photo(attachment.id) == null)
                                    val image = photos.image(attachment.id)
                                    image.parentFile?.mkdirs()
                                    source.copyTo(image, overwrite = false)
                                    thumb(draft.id, attachment).copyTo(photos.thumbnail(attachment.id), overwrite = false)
                                }
                                AttachmentKind.AUDIO -> {
                                    require(dao.audio(attachment.id) == null)
                                    val target = audioFile(attachment.id)
                                    target.parentFile?.mkdirs()
                                    source.copyTo(target, overwrite = false)
                                }
                            }
                        }
                        val photoRows = draft.attachments.filter { it.kind == AttachmentKind.PHOTO }.map {
                            Photo(id = it.id, treeId = event.treeId, areaId = event.areaId, eventId = event.id,
                                timestamp = event.timestamp, latitude = it.latitude, longitude = it.longitude)
                        }
                        val audioRows = draft.attachments.filter { it.kind == AttachmentKind.AUDIO }.map {
                            AudioNote(id = it.id, eventId = event.id, timestamp = event.timestamp)
                        }
                        database.recordCare(event, health, plan, clearMaintenance, photoRows, audioRows)
                    }
                } finally {
                    withContext(NonCancellable) {
                        cleanUnlinked(draft)
                        if (dao.event(event.id) != null) forget(draft)
                    }
                }
            }
        }

    companion object {
        private val mutex = Mutex()
        @Volatile private var recovered = false
    }
}
