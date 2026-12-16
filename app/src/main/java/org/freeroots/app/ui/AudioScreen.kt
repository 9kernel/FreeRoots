package org.freeroots.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.freeroots.app.R
import org.freeroots.app.data.AudioNote
import java.io.File

internal fun MainActivity.audioScreen(eventId: String, back: () -> Unit) {
    page(R.string.audio, back)
    button(R.string.audio_record, primary = true) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            recordAudio(eventId, back)
        } else {
            microphoneCallback = { recordAudio(eventId, back) }
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    load {
        val notes = dao.audioNotes(eventId)
        if (notes.isEmpty()) paragraph(getString(R.string.empty_items))
        notes.forEach { note ->
            heading(datetime(note.timestamp), size = 18f)
            button(R.string.audio_play) {
                val player = MediaPlayer()
                try {
                    player.setDataSource(audioFile(note.id).path)
                    player.prepare()
                    val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this@audioScreen)
                        .setTitle(R.string.audio_play).setMessage(datetime(note.timestamp))
                        .setPositiveButton(R.string.close, null).create()
                    dialog.setOnDismissListener { player.release() }
                    player.setOnCompletionListener { dialog.dismiss() }
                    dialog.show()
                    player.start()
                } catch (error: Exception) {
                    player.release()
                    message(R.string.operation_failed)
                }
            }
            button(R.string.audio_delete) {
                confirm(R.string.audio_delete, R.string.audio_delete) {
                    act {
                        dao.removeAudio(note.id)
                        withContext(Dispatchers.IO) { audioFile(note.id).delete() }
                        audioScreen(eventId, back)
                    }
                }
            }
        }
    }
}

private fun MainActivity.audioFile(id: String) = File(File(filesDir, "audio"), "$id.m4a")

@Suppress("DEPRECATION")
private fun MainActivity.recordAudio(eventId: String, back: () -> Unit) {
    val item = AudioNote(eventId = eventId)
    val temp = File.createTempFile("recording-", ".m4a", cacheDir)
    val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
    var resolved = false
    try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioEncodingBitRate(48_000)
        recorder.setAudioSamplingRate(22_050)
        recorder.setMaxDuration(120_000)
        recorder.setOutputFile(temp.path)
        recorder.prepare()
        recorder.start()
    } catch (error: Exception) {
        recorder.release()
        temp.delete()
        message(R.string.operation_failed)
        return
    }
    val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
        .setTitle(R.string.audio_record).setMessage(R.string.audio_recording)
        .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.audio_stop, null).create()
    fun finish(save: Boolean) {
        if (resolved) return
        resolved = true
        val valid = runCatching { recorder.stop() }.isSuccess
        recorder.release()
        if (save && valid) {
            act {
                try {
                    withContext(Dispatchers.IO) {
                        val target = audioFile(item.id)
                        target.parentFile?.mkdirs()
                        try {
                            model.database.withTransaction {
                                temp.copyTo(target)
                                dao.add(item)
                            }
                        } catch (error: Exception) {
                            target.delete()
                            throw error
                        }
                    }
                    audioScreen(eventId, back)
                } finally { temp.delete() }
            }
        } else {
            temp.delete()
            if (save) message(R.string.operation_failed)
        }
        dialog.dismiss()
    }
    val observer = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) { finish(false) }
    }
    lifecycle.addObserver(observer)
    dialog.setOnDismissListener { lifecycle.removeObserver(observer); finish(false) }
    recorder.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) finish(true) }
    dialog.show()
    dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener { finish(true) }
}

internal fun MainActivity.requestDraftAudio(draftId: String) {
    val record = { recordDraftAudio(draftId) }
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) record()
    else {
        microphoneCallback = record
        microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
    }
}

@Suppress("DEPRECATION")
private fun MainActivity.recordDraftAudio(draftId: String) {
    val attachment = org.freeroots.app.storage.DraftAttachment(kind = org.freeroots.app.storage.AttachmentKind.AUDIO)
    val target = drafts.file(draftId, attachment)
    val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
    var resolved = false
    try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioEncodingBitRate(48_000)
        recorder.setAudioSamplingRate(22_050)
        recorder.setMaxDuration(120_000)
        recorder.setOutputFile(target.path)
        recorder.prepare()
        recorder.start()
    } catch (error: Exception) {
        recorder.release()
        target.delete()
        message(R.string.operation_failed)
        return
    }
    val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
        .setTitle(R.string.audio_record).setMessage(R.string.audio_recording)
        .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.audio_stop, null).create()
    fun finish(save: Boolean) {
        if (resolved) return
        resolved = true
        val valid = runCatching { recorder.stop() }.isSuccess
        recorder.release()
        val validFile = valid && target.length() in 1..8_000_000
        val attached = save && validFile && attachDraftRecording(draftId, attachment)
        if (!attached) {
            target.delete()
            if (save && !valid) message(R.string.operation_failed)
        }
        dialog.dismiss()
    }
    val observer = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) { finish(true) }
    }
    lifecycle.addObserver(observer)
    dialog.setOnDismissListener { lifecycle.removeObserver(observer); finish(false) }
    recorder.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) finish(true) }
    dialog.show()
    dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener { finish(true) }
}

private fun MainActivity.attachDraftRecording(draftId: String, attachment: org.freeroots.app.storage.DraftAttachment): Boolean {
    val draft = drafts.load(draftId) ?: return false
    if (draft.attachments.size >= 12) return false
    drafts.save(draft.copy(attachments = draft.attachments + attachment), synchronous = true)
    if (activeDraftId == draftId) draftRefresh?.invoke()
    return true
}

internal fun MainActivity.playDraftAudio(file: File) {
    val player = MediaPlayer()
    val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
        .setTitle(R.string.audio_play).setNegativeButton(R.string.close, null).create()
    dialog.setOnDismissListener { player.release() }
    player.setOnCompletionListener { dialog.dismiss() }
    player.setOnErrorListener { _, _, _ -> dialog.dismiss(); message(R.string.operation_failed); true }
    try {
        player.setDataSource(file.path)
        player.setOnPreparedListener { it.start() }
        dialog.show()
        player.prepareAsync()
    } catch (error: Exception) {
        if (dialog.isShowing) dialog.dismiss() else player.release()
        message(R.string.operation_failed)
    }
}
