package app.obdmain.ui

import androidx.compose.runtime.Composable
import app.obdmain.R
import app.obdmain.data.Analysis

@Composable
fun FreezeFrameScreen(onBack: () -> Unit, onCode: (String) -> Unit) {
    val app = app()
    val model = readViewModel {
        val frames = freezeFrames()
        if (frames.isNotEmpty()) app.history.record(Analysis.Freeze(frames))
        Report(frames, app.faults.titles(frames.map { it.code }))
    }
    ReadScreen(R.string.freeze_frame, model, onBack) { (frames, titles) -> freezeFrameReport(frames, titles, onCode) }
}
