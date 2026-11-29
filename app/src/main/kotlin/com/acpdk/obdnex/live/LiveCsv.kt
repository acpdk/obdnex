package com.acpdk.obdnex.live

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.ui.shown
import com.acpdk.obdnex.ui.shownUnit
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun shareCsv(context: Context, recording: LiveRecording) = runCatching {
    val file = withContext(Dispatchers.IO) { writeCsv(context, recording) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.export_csv)))
}

private fun writeCsv(context: Context, recording: LiveRecording): File {
    val sensors = recording.tracks.map { it.sensor }
    val columns = recording.tracks.map { track -> track.seconds.zip(track.values).toMap() }
    val times = columns.flatMap { it.keys }.distinct().sorted()
    val header = (listOf(context.getString(R.string.csv_seconds)) + sensors.map { it.name + if (it.shownUnit.isEmpty()) "" else " (${it.shownUnit})" })
        .joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" }
    val rows = times.map { time ->
        (listOf("%.2f".format(Locale.ROOT, time)) + columns.map { column -> column[time]?.let { "%.3f".format(Locale.ROOT, sensors[columns.indexOf(column)].shown(it)) }.orEmpty() }).joinToString(",")
    }
    val file = File(context.cacheDir, "reports/live.csv").apply { parentFile?.mkdirs() }
    file.writeText((listOf(header) + rows).joinToString("\n"))
    return file
}
