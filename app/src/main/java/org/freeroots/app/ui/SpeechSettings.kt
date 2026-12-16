package org.freeroots.app.ui

import android.widget.ArrayAdapter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.freeroots.app.R
import org.freeroots.app.speech.MicrophoneMode

internal fun MainActivity.microphoneSettings() {
    val labels = listOf(R.string.ask_always, R.string.record_audio_mode, R.string.transcribe_mode,
        R.string.record_transcribe_mode).map(::getString)
    val prefs = getSharedPreferences("display", android.content.Context.MODE_PRIVATE)
    val selected = prefs.getInt("microphone_mode", MicrophoneMode.ASK.ordinal)
        .coerceIn(MicrophoneMode.ASK.ordinal, MicrophoneMode.AUDIO.ordinal)
    val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_single_choice, labels) {
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = position <= MicrophoneMode.AUDIO.ordinal
    }
    MaterialAlertDialogBuilder(this).setTitle(R.string.microphone_behavior)
        .setSingleChoiceItems(adapter, selected) { dialog, index ->
            prefs.edit().putInt("microphone_mode", index).apply()
            dialog.dismiss()
        }.setNegativeButton(R.string.cancel, null).show()
}
