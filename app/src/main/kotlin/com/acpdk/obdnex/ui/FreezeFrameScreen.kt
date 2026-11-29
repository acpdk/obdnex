package com.acpdk.obdnex.ui

import androidx.compose.runtime.Composable
import com.acpdk.obdnex.R
import com.acpdk.obdnex.data.Analysis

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
