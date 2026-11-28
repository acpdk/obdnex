package com.acpdk.obdnex.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.R
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.data.Session
import com.acpdk.obdnex.data.analysis
import com.acpdk.obdnex.drive.driveTestReport
import com.acpdk.obdnex.live.shareCsv
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.ChooseSheet
import com.acpdk.obdnex.ui.kit.ConfirmSheet
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.MenuItem
import com.acpdk.obdnex.ui.kit.MenuSheet
import com.acpdk.obdnex.ui.kit.SectionTitle
import kotlinx.coroutines.launch

data class SavedAnalysis(val session: Session, val analysis: Analysis, val titles: Map<String, String>)

@Composable
fun SessionScreen(id: Long, onBack: () -> Unit, onCode: (String) -> Unit, onCompare: (Long) -> Unit) {
    val app = app()
    val state by produceState<Load<SavedAnalysis>>(Load.Loading, id) {
        val session = app.history.session(id)
        val analysis = session?.analysis
        value = if (session == null || analysis == null) Load.Failed else Load.Ready(SavedAnalysis(session, analysis, app.faults.titles(analysis.codes())))
    }
    val title = (state as? Load.Ready)?.value?.session?.kind?.label ?: R.string.history
    var tab by rememberSaveable { mutableStateOf(ScanTab.Faults) }
    ReadScreen(title, state, onBack, actions = { SessionActions(it, onBack, onCompare) }) { (session, analysis, titles) ->
        item { SectionTitle(session.date(), style = MaterialTheme.typography.headlineSmall) }
        when (analysis) {
            is Analysis.Quick -> quickScanReport(analysis.scan, titles, onCode, tab, { tab = it })
            is Analysis.Full -> fullScanReport(analysis.scan, titles, onCode, tab, { tab = it })
            is Analysis.Freeze -> freezeFrameReport(analysis.frames, titles, onCode)
            is Analysis.Live -> {
                item {
                    val navigate = LocalNavigate.current
                    DkButton(stringResource(R.string.view_charts), { navigate(RecordingRoute(session.id)) }, kind = BtnKind.Secondary, icon = DkIcons.Chart, block = true)
                }
                liveReport(analysis.recording)
            }
            is Analysis.Drive -> driveTestReport(analysis.result)
        }
    }
}

@Composable
private fun SessionActions(saved: SavedAnalysis, onBack: () -> Unit, onCompare: (Long) -> Unit) {
    val app = app()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles by app.history.profiles.collectAsStateWithLifecycle(emptyList())
    var menu by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val (session, analysis, titles) = saved
    IconBtn(DkIcons.More, stringResource(R.string.more), { menu = true })
    if (menu) {
        val compare = stringResource(R.string.compare_previous)
        val share = stringResource(R.string.share_report)
        val export = stringResource(R.string.export_csv)
        val failed = stringResource(R.string.export_failed)
        val toast = LocalToast.current
        val move = stringResource(R.string.move_to_profile)
        val delete = stringResource(R.string.delete_forever)
        MenuSheet(
            listOfNotNull(
                MenuItem(compare, DkIcons.History) { onCompare(session.id) }.takeIf { analysis is Analysis.Quick || analysis is Analysis.Full },
                MenuItem(share, DkIcons.Upload) { sharing = true }.takeIf { analysis is Analysis.Full },
                (analysis as? Analysis.Live)?.let { live -> MenuItem(export, DkIcons.Download) { scope.launch { shareCsv(context, app.history.full(live)).onFailure { toast.show(failed, error = true) } } } },
                MenuItem(move, DkIcons.Folder, separatorBefore = true) { moving = true }.takeIf { profiles.isNotEmpty() },
                MenuItem(delete, DkIcons.Trash, danger = true, separatorBefore = true) { deleting = true },
            ),
        ) { menu = false }
    }
    if (sharing && analysis is Analysis.Full) ShareReportSheet(Report(analysis.scan, titles)) { sharing = false }
    if (moving) {
        ChooseSheet(
            stringResource(R.string.move_to_profile),
            profiles.map { it.id to it.name },
            session.profileId,
            { profileId ->
                scope.launch {
                    app.history.move(session, profileId)
                    onBack()
                }
            },
            { moving = false },
        )
    }
    if (deleting) {
        ConfirmSheet(
            stringResource(R.string.delete_analysis),
            stringResource(R.string.delete_analysis_warning),
            stringResource(R.string.delete_forever),
            {
                scope.launch {
                    app.history.delete(session)
                    onBack()
                }
            },
            { deleting = false },
            danger = true,
        )
    }
}

fun Analysis.codes(): List<String> = when (this) {
    is Analysis.Quick -> scan.codes.map { it.code }
    is Analysis.Full -> scan.codes.map { it.code }
    is Analysis.Freeze -> frames.map { it.code }
    is Analysis.Live -> emptyList()
    is Analysis.Drive -> emptyList()
}
