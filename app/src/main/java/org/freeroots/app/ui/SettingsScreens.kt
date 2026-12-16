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
    button(R.string.language) {
        val tags = resources.getStringArray(R.array.supported_languages)
        val choices = listOf(getString(R.string.system_default)) + tags.map {
            val locale = Locale.forLanguageTag(it)
            locale.getDisplayName(locale).replaceFirstChar { character -> character.titlecase(locale) }
        }
        MaterialAlertDialogBuilder(this).setTitle(R.string.language).setItems(choices.toTypedArray()) { _, index ->
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags.getOrNull(index - 1).orEmpty()))
        }.show()
    }
    button(R.string.theme) {
        val themes = listOf(R.string.system_default, R.string.theme_light, R.string.theme_dark).map(::getString)
        MaterialAlertDialogBuilder(this).setTitle(R.string.theme).setItems(themes.toTypedArray()) { _, index ->
            val mode = listOf(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)[index]
            getSharedPreferences("display", MODE_PRIVATE_VALUE).edit().putInt("night_mode", mode).apply()
            AppCompatDelegate.setDefaultNightMode(mode)
        }.show()
    }
    val prefs = getSharedPreferences("display", MODE_PRIVATE_VALUE)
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
