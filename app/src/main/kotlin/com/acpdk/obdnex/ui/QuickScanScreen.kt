package com.acpdk.obdnex.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.acpdk.obdnex.R
import com.acpdk.obdnex.data.Analysis

@Composable
fun QuickScanScreen(onBack: () -> Unit, onCode: (String) -> Unit) {
    val app = app()
    val model = readViewModel {
        val scan = quickScan(it)
        app.history.record(Analysis.Quick(scan))
        Report(scan, app.faults.titles(scan.codes.map { it.code }))
    }
    var tab by rememberSaveable { mutableStateOf(ScanTab.Faults) }
    ReadScreen(R.string.quick_scan, model, onBack) { (scan, titles) ->
        quickScanReport(scan, titles, onCode, tab, { tab = it }) { model.clear(emptyList()) }
    }
    ClearResult(model) { it.codes }
}
