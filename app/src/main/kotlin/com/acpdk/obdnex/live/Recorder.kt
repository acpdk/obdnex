package com.acpdk.obdnex.live

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.acpdk.obdnex.core.LiveRecording
import com.acpdk.obdnex.core.Reading
import com.acpdk.obdnex.core.RecordingWriter
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.data.History
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** When a recording began, by the wall clock and by the live screen's own clock. */
data class Capture(val since: Long, val begin: Double)

sealed interface Saved {
    data class Done(val id: Long) : Saved
    data object Failed : Saved
}

/**
 * Writes live readings to a file for as long as the person records, with the screen off or another app in front.
 * The history entry is made when the recording starts, so a recording cut short by the system is still listed.
 */
class Recorder(private val context: Context, private val history: History, private val scope: CoroutineScope) {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val _capture = MutableStateFlow<Capture?>(null)
    val capture = _capture.asStateFlow()
    private val _saved = MutableSharedFlow<Saved>(extraBufferCapacity = 1)
    val saved = _saved.asSharedFlow()
    private var writer: RecordingWriter? = null
    private var file: File? = null
    private var entry: Job? = null
    private var id: Long? = null

    fun start(begin: Double) {
        if (_capture.value != null) return
        val since = System.currentTimeMillis()
        val file = File(history.recordings, "$since.csv")
        val writer = runCatching { file.parentFile?.mkdirs(); RecordingWriter(file.bufferedWriter()) }.getOrElse {
            _saved.tryEmit(Saved.Failed)
            return
        }
        this.file = file
        this.writer = writer
        _capture.value = Capture(since, begin)
        entry = scope.launch { id = history.record(Analysis.Live(LiveRecording(emptyList()), file.name)) }
        ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))
    }

    fun write(seconds: Double, readings: List<Reading>) {
        val writer = writer ?: return
        val begin = _capture.value?.begin ?: return
        if (readings.isEmpty()) return
        scope.launch(io) { runCatching { writer.write(seconds - begin, readings) } }
    }

    fun stop() {
        val writer = writer ?: return
        val file = file ?: return
        val entry = entry
        this.writer = null
        this.file = null
        _capture.value = null
        context.stopService(Intent(context, RecordingService::class.java))
        scope.launch {
            val closed = withContext(io) { runCatching { writer.close() }.isSuccess }
            entry?.join()
            val id = id
            val live = Analysis.Live(history.full(Analysis.Live(LiveRecording(emptyList()), file.name)), file.name)
            _saved.emit(if (closed && id != null && runCatching { history.keep(id, live) }.isSuccess) Saved.Done(id) else Saved.Failed)
        }
    }
}
