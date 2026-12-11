package com.acpdk.obdnex.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.FullScan
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.ui.kit.ConfirmSheet
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.IconBtn

@Composable
fun FullScanScreen(onBack: () -> Unit, onCode: (String) -> Unit) {
    val app = app()
    val model = readViewModel {
        val scan = fullScan(app.knownModules(), it)
        app.history.record(Analysis.Full(scan))
        Report(scan, app.faults.titles(scan.codes.map { it.code }))
    }
    var tab by rememberSaveable { mutableStateOf(ScanTab.Faults) }
    ReadScreen(R.string.full_scan, model, onBack, actions = { ShareReport(it) }) { (scan, titles) ->
        fullScanReport(scan, titles, onCode, tab, { tab = it }) { model.clear(scan.codes.mapNotNull { it.module }) }
    }
    ClearResult(model) { it.codes }
}

@Composable
fun ShareReport(report: Report<FullScan>) {
    var asking by rememberSaveable { mutableStateOf(false) }
    IconBtn(DkIcons.Upload, stringResource(R.string.share_report), { asking = true })
    if (asking) ShareReportSheet(report) { asking = false }
}

@Composable
fun ShareReportSheet(report: Report<FullScan>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val failed = stringResource(R.string.export_failed)
    ConfirmSheet(
        stringResource(R.string.share_report_title),
        stringResource(R.string.share_report_vin),
        stringResource(R.string.share),
        { shareReport(context, report).onFailure { toast.show(failed, error = true) } },
        onDismiss,
    )
}
