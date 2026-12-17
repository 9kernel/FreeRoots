package org.freeroots.app.ui

import android.Manifest
import android.app.ActivityManager
import android.os.Build
import android.text.InputType
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.edit
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.first
import org.freeroots.app.R
import org.freeroots.app.settings
import org.freeroots.app.storage.ExportFormat
import java.time.Instant
import java.util.Locale

internal fun MainActivity.backupScreen() {
    page(R.string.backup) { dashboard() }
    paragraph(getString(R.string.restore_explain))
    val photos = check(R.string.backup_photos, true)
    val audio = check(R.string.backup_audio, true)
    val password = input(R.string.password, mode = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    button(R.string.backup_create, primary = true) {
        val secret = password.text?.toString()?.takeIf(String::isNotEmpty)?.toCharArray()
        val includePhotos = photos.isChecked
        val includeAudio = audio.isChecked
        documentCallback = { uri ->
            act {
                portable.backup(uri, includePhotos, secret, includeAudio)
                settings.edit { it[lastBackupPref] = Instant.now().toEpochMilli() }
                message(R.string.record_saved)
                backupScreen()
            }
        }
        createDocument.launch(if (secret == null) "freeroots-backup.zip" else "freeroots-backup.fre")
    }
    button(R.string.backup_restore) {
        val secret = password.text?.toString()?.takeIf(String::isNotEmpty)?.toCharArray()
        documentCallback = { uri ->
            act(R.string.restore_failed) {
                val (inserted, existing) = portable.restore(uri, secret)
                toast(getString(R.string.restore_summary, inserted, existing))
                backupScreen()
            }
        }
        openDocument.launch(arrayOf("*/*"))
    }
    load {
        val last = settings.data.first()[lastBackupPref]
        paragraph(last?.let { getString(R.string.last_backup, datetime(it)) } ?: getString(R.string.backup_never))
    }
}

internal fun MainActivity.exportScreen(ids: Set<String>? = null, returnTo: () -> Unit = { dashboard() }) {
    page(if (ids == null) R.string.interchange else R.string.export, returnTo)
    if (ids == null) button(R.string.export_report) { reportPicker { exportScreen(returnTo = returnTo) } }
    val format = choices(R.string.format, ExportFormat.entries.map(ExportFormat::name))
    val coordinates = check(R.string.include_coordinates)
    val notes = check(R.string.include_notes)
    button(R.string.export_create, primary = true) {
        val selection = ExportFormat.entries[format.selectedItemPosition]
        val includeCoordinates = coordinates.isChecked
        val includeNotes = notes.isChecked
        documentCallback = { uri ->
            act {
                portable.export(uri, selection, includeCoordinates, includeNotes, ids)
                message(R.string.record_saved)
            }
        }
        createDocument.launch("freeroots.${selection.extension}")
    }
    button(R.string.share) {
        val chosen = ExportFormat.entries[format.selectedItemPosition]
        act {
            val folder = java.io.File(cacheDir, "exports").apply { mkdirs() }
            val file = java.io.File(folder, "${org.freeroots.app.data.newId()}.${chosen.extension}")
            portable.export(android.net.Uri.fromFile(file), chosen, coordinates.isChecked, notes.isChecked, ids)
            val uri = androidx.core.content.FileProvider.getUriForFile(this@exportScreen, "$packageName.files", file)
            startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newUri(contentResolver, getString(R.string.export), uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, getString(R.string.share)))
        }
    }
    if (ids == null) button(R.string.import_data) {
        val selected = ExportFormat.entries[format.selectedItemPosition]
        documentCallback = { uri ->
            act(R.string.import_failed) {
                val (added, existing) = portable.import(uri, selected)
                toast(getString(R.string.restore_summary, added, existing))
            }
        }
        openDocument.launch(arrayOf("*/*"))
    }

}

internal fun MainActivity.settingsScreen() {
    page(R.string.settings) { dashboard() }
    button(R.string.language) { languagePicker { tag ->
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag.orEmpty()))
    } }
    button(R.string.privacy_policy) {
        act {
            if (settings.data.first()[networkDisabledPref] == true) {
                message(R.string.privacy_offline_notice)
            } else {
                val intent = android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://9kernel.github.io/FreeRoots/privacy.html")
                ).addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                try { startActivity(intent) }
                catch (error: android.content.ActivityNotFoundException) {
                    android.util.Log.w("FreeRoots", "No browser available", error)
                    message(R.string.operation_failed)
                }
            }
        }
    }
    button(R.string.microphone_behavior) { microphoneSettings() }
    paragraph(getString(R.string.speech_unavailable))
    button(R.string.speech_language) { languagePicker { tag ->
        getSharedPreferences("display", MODE_PRIVATE_VALUE).edit().putString("speech_language", tag).apply()
    } }
    button(R.string.theme) {
        val themes = listOf(R.string.system_default, R.string.theme_light, R.string.theme_dark).map(::getString)
        MaterialAlertDialogBuilder(this).setTitle(R.string.theme).setItems(themes.toTypedArray()) { _, index ->
            val mode = listOf(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)[index]
            getSharedPreferences("display", MODE_PRIVATE_VALUE).edit().putInt("night_mode", mode).apply()
            AppCompatDelegate.setDefaultNightMode(mode)
        }.show()
    }
    val prefs = getSharedPreferences("display", MODE_PRIVATE_VALUE)
    button(R.string.quick_water_values) { quickWaterSettings() }
    button(R.string.reminder_preferences) { reminderSettings() }
    button(R.string.units) {
        val labels = listOf(R.string.metric, R.string.us_units, R.string.imperial).map(::getString)
        MaterialAlertDialogBuilder(this).setTitle(R.string.units).setSingleChoiceItems(labels.toTypedArray(), units().ordinal) { dialog, index ->
            prefs.edit().putInt("units", index).apply()
            dialog.dismiss()
        }.setNegativeButton(R.string.cancel, null).show()
    }
    val backupReminder = check(R.string.backup_reminder, prefs.getBoolean("backup_reminder", false))
    backupReminder.setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("backup_reminder", checked).apply() }
    button(R.string.photo_quality) {
        val form = stack()
        val quality = input(R.string.photo_quality, prefs.getInt("photo_quality", 85), form, DECIMAL)
        formDialog(R.string.photo_quality, form) {
            val value = quality.whole()
            require(value != null && value in 35..100)
            prefs.edit().putInt("photo_quality", value.toInt()).apply()
            true
        }
    }
    if (Build.VERSION.SDK_INT >= 33) button(R.string.enable_reminders) { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    else button(R.string.enable_reminders) {
        startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
    }
    paragraph(getString(R.string.local_only))
    load {
        val current = settings.data.first()
        val maps = check(R.string.network, current[onlinePref] == true && current[networkDisabledPref] != true)
        maps.setOnCheckedChangeListener { _, checked -> act {
            settings.edit { it[onlinePref] = checked; if (checked) it[networkDisabledPref] = false }
        } }
        val offline = check(R.string.offline_mode, current[networkDisabledPref] == true)
        offline.setOnCheckedChangeListener { _, checked -> act {
            settings.edit { it[networkDisabledPref] = checked; if (checked) it[onlinePref] = false }
            if (checked) maps.isChecked = false
        } }
        button(R.string.erase) {
            confirm(R.string.erase_confirm, R.string.erase) { getSystemService(ActivityManager::class.java).clearApplicationUserData() }
        }
    }
}

internal fun MainActivity.quickWaterAmounts(): List<Double> =
    getSharedPreferences("display", MODE_PRIVATE_VALUE).getString("quick_water_litres", null)
        ?.split(',')?.mapNotNull(String::toDoubleOrNull)?.filter { it.isFinite() && it > 0 }?.take(4)
        ?.takeIf { it.isNotEmpty() } ?: listOf(1.0, 2.0, 5.0, 10.0)

private fun MainActivity.quickWaterSettings() {
    val unit = units().volume
    val form = stack()
    val values = quickWaterAmounts()
    val fields = (0 until 4).map { index ->
        input(R.string.amount, unit.display(values.getOrNull(index)), form, DECIMAL, labelUnit(R.string.water_label, unit))
    }
    formDialog(R.string.quick_water_values, form) {
        val litres = fields.mapNotNull { unit.read(it.decimal()) }
        require(litres.isNotEmpty() && litres.all { it.isFinite() && it > 0 } && litres.distinct().size == litres.size)
        getSharedPreferences("display", MODE_PRIVATE_VALUE).edit().putString("quick_water_litres", litres.joinToString(",")).apply()
        true
    }
}

private fun MainActivity.reminderSettings() {
    val prefs = getSharedPreferences("display", MODE_PRIVATE_VALUE)
    val form = stack()
    val types = listOf(R.string.reminder_water, R.string.reminder_maintenance, R.string.reminder_plans, R.string.reminder_photos)
        .zip(listOf("reminder_water", "reminder_maintenance", "reminder_plans", "reminder_photos"))
        .map { (label, key) -> key to check(label, prefs.getBoolean(key, true), form) }
    val time = TimeField(this, R.string.reminder_time, prefs.getString("reminder_time", null)
        ?.let(java.time.LocalTime::parse) ?: java.time.LocalTime.of(8, 0), form, false)
    val silence = dateField(R.string.reminder_silence, prefs.getString("reminder_silence", null), form, true)
    formDialog(R.string.reminder_preferences, form) {
        prefs.edit().apply {
            types.forEach { (key, box) -> putBoolean(key, box.isChecked) }
            putString("reminder_time", time.value().toString())
            putString("reminder_silence", silence.value().ifBlank { null })
        }.apply()
        true
    }
}

internal fun MainActivity.helpScreen() {
    page(R.string.help) { dashboard() }
    button(R.string.getting_started) { gettingStarted { helpScreen() } }
    paragraph(getString(R.string.about_text))
    paragraph(getString(R.string.education))
    paragraph(getString(R.string.compass_help))
    paragraph(getString(R.string.restore_explain))
}

internal fun MainActivity.gettingStarted(returnTo: () -> Unit = { dashboard() }) {
    page(R.string.getting_started) { returnTo() }
    paragraph(getString(R.string.dashboard_subtitle))
    paragraph(getString(R.string.about_text))
    subheading(R.string.trees)
    paragraph(getString(R.string.education))
    button(R.string.add_tree, primary = true) { treeEditor(returnTo = { dashboard() }) }
    subheading(R.string.backup)
    paragraph(getString(R.string.restore_explain))
    button(R.string.backup) { backupScreen() }
    button(R.string.home) { dashboard() }
}


internal fun MainActivity.languagePicker(selected: (String?) -> Unit) {
    val tags = resources.getStringArray(R.array.supported_languages)
    val labels = tags.map { tag ->
        val locale = Locale.forLanguageTag(tag)
        locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }
    val form = stack()
    val query = input(R.string.language_search, parent = form)
    val list = stack()
    form.addView(list)
    val scroll = android.widget.ScrollView(this).apply { addView(form) }
    val dialog = MaterialAlertDialogBuilder(this).setTitle(R.string.language).setView(scroll)
        .setNegativeButton(R.string.cancel, null).create()
    fun render() {
        list.removeAllViews()
        val filter = query.value()
        if (getString(R.string.system_default).contains(filter, ignoreCase = true)) {
            button(R.string.system_default, list) { dialog.dismiss(); selected(null) }
        }
        tags.forEachIndexed { index, tag ->
            if (labels[index].contains(filter, ignoreCase = true) || tag.contains(filter, ignoreCase = true)) {
                button(labels[index], list) { dialog.dismiss(); selected(tag) }
            }
        }
    }
    query.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = render()
        override fun afterTextChanged(s: android.text.Editable?) = Unit
    })
    render()
    dialog.show()
}
