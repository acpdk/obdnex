package app.obdmain.ui

import androidx.compose.runtime.Composable
import app.obdmain.R
import app.obdmain.data.Analysis

@Composable
fun QuickScanScreen(onBack: () -> Unit, onCode: (String) -> Unit) {
    val app = app()
    val model = readViewModel {
        val scan = quickScan()
        app.record(Analysis.Quick(scan))
        Report(scan, app.faults.titles(scan.codes.map { it.code }))
    }
    ReadScreen(R.string.quick_scan, model, onBack) { (scan, titles) ->
        quickScanReport(scan, titles, onCode) { model.act { clearCodes() } }
    }
}
