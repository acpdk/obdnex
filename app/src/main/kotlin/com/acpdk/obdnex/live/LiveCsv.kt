package com.acpdk.obdnex.live

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.ui.shown
import com.acpdk.obdnex.ui.shownUnit
import java.io.File
import java.io.Writer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun shareCsv(context: Context, recording: LiveRecording) = runCatching {
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "reports/live.csv").apply {
            parentFile?.mkdirs()
            bufferedWriter().use { writeCsv(context, recording, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(CSV)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.export_csv)))
}

/** Writes the CSV to a file the person picked, such as one in Downloads. */
suspend fun saveCsv(context: Context, recording: LiveRecording, uri: Uri) = runCatching {
    withContext(Dispatchers.IO) {
        val out = checkNotNull(context.contentResolver.openOutputStream(uri))
        out.bufferedWriter().use { writeCsv(context, recording, it) }
    }
}

/** One row per moment any sensor was read, one column per sensor, blank where a sensor had no reading then. */
private fun writeCsv(context: Context, recording: LiveRecording, out: Writer) {
    val tracks = recording.tracks
    val header = listOf(context.getString(R.string.csv_seconds)) + tracks.map { it.sensor.name + if (it.sensor.shownUnit.isEmpty()) "" else " (${it.sensor.shownUnit})" }
    out.write(header.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
    val next = IntArray(tracks.size)
    while (true) {
        val time = tracks.indices.filter { next[it] < tracks[it].seconds.size }.minOfOrNull { tracks[it].seconds[next[it]] } ?: break
        out.write("\n")
        out.write("%.2f".format(Locale.ROOT, time))
        tracks.forEachIndexed { index, track ->
            out.write(",")
            if (next[index] < track.seconds.size && track.seconds[next[index]] == time) {
                out.write("%.3f".format(Locale.ROOT, track.sensor.shown(track.values[next[index]])))
                next[index]++
            }
        }
    }
}

const val CSV = "text/csv"
