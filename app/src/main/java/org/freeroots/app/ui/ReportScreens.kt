package org.freeroots.app.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.freeroots.app.R
import org.freeroots.app.data.newId
import org.freeroots.app.storage.FieldReports
import org.freeroots.app.storage.ReportKind
import org.freeroots.app.storage.ReportSelection
import java.io.File

private val ReportKind.label: Int get() = when (this) {
    ReportKind.PROJECT -> R.string.project
    ReportKind.AREA -> R.string.area
    ReportKind.JOURNAL -> R.string.journal
    ReportKind.MEASUREMENTS -> R.string.event_measurement
    ReportKind.STATISTICS -> R.string.stats
}

internal fun MainActivity.reportPicker(back: () -> Unit) {
    page(R.string.export_report, back)
    listOf(ReportKind.JOURNAL, ReportKind.MEASUREMENTS, ReportKind.STATISTICS).forEach { kind ->
        button(kind.label) { reportScreen(ReportSelection(kind)) { reportPicker(back) } }
    }
}

internal fun MainActivity.reportScreen(selection: ReportSelection, back: () -> Unit) {
    page(R.string.export_report, back)
    heading(getString(selection.kind.label))
    paragraph(getString(R.string.report_help))
    val formats = if (selection.kind in setOf(ReportKind.PROJECT, ReportKind.AREA)) listOf("JSON") else listOf("JSON", "CSV")
    val format = choices(R.string.format, formats)
    val location = check(R.string.include_coordinates)
    val notes = check(R.string.include_notes)
    fun write(uri: Uri, csv: Boolean, includeLocation: Boolean, includeNotes: Boolean) {
        act {
            FieldReports(this, model.database).export(uri, selection, csv, includeLocation, includeNotes)
            message(R.string.record_saved)
        }
    }
    fun filename() = "freeroots-${selection.kind.name.lowercase(java.util.Locale.ROOT)}.${formats[format.selectedItemPosition].lowercase(java.util.Locale.ROOT)}"
    button(R.string.export_create, primary = true) {
        val csv = formats[format.selectedItemPosition] == "CSV"
        val includeLocation = location.isChecked
        val includeNotes = notes.isChecked
        documentCallback = { uri -> write(uri, csv, includeLocation, includeNotes) }
        createDocument.launch(filename())
    }
    button(R.string.share) {
        val csv = formats[format.selectedItemPosition] == "CSV"
        val includeLocation = location.isChecked
        val includeNotes = notes.isChecked
        val extension = if (csv) "csv" else "json"
        act {
            val folder = File(cacheDir, "exports").apply { mkdirs() }
            val file = File(folder, "${newId()}.$extension")
            FieldReports(this, model.database).export(Uri.fromFile(file), selection, csv, includeLocation, includeNotes)
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = if (csv) "text/csv" else "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(contentResolver, getString(R.string.export_report), uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, getString(R.string.share)))
        }
    }
}
