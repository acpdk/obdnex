package app.obdmain.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.obdmain.R
import app.obdmain.data.Kind
import app.obdmain.data.Session
import app.obdmain.drive.result
import app.obdmain.ui.kit.DkIcons
import app.obdmain.ui.kit.Empty
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.Page
import app.obdmain.ui.kit.RowItem
import app.obdmain.ui.kit.SettingRow
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(onBack: () -> Unit, onSession: (Long) -> Unit) {
    val history = app().history
    val active by history.active.collectAsStateWithLifecycle()
    val sessions by history.sessions.collectAsStateWithLifecycle(emptyList())
    val profile by produceState<String?>(null, active) { value = active?.let { history.profile(it)?.name } }
    Page(stringResource(R.string.history), onBack) {
        item {
            Group(stringResource(R.string.profile)) {
                row { SettingRow(profile ?: stringResource(R.string.unsaved_analyses)) }
            }
        }
        if (sessions.isEmpty()) {
            item { Empty(stringResource(R.string.no_history_title), stringResource(R.string.no_history), icon = DkIcons.History) }
        } else {
            item {
                Group(stringResource(R.string.analyses)) {
                    sessions.forEach { session ->
                        row {
                            RowItem(
                                stringResource(session.kind.label),
                                sub = listOfNotNull(session.date(), session.summary(LocalResources.current)).joinToString("\n"),
                                leading = { FeatureIcon(session.kind.icon) },
                                onClick = { onSession(session.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

val Kind.label
    get() = when (this) {
        Kind.QuickScan -> R.string.quick_scan
        Kind.FullScan -> R.string.full_scan
        Kind.FreezeFrame -> R.string.freeze_frame
        Kind.Live -> R.string.live_data
        Kind.DriveTest -> R.string.drive_tests
    }

val Kind.icon
    get() = when (this) {
        Kind.QuickScan -> DkIcons.Gauge
        Kind.FullScan -> DkIcons.Command
        Kind.FreezeFrame -> DkIcons.Snow
        Kind.Live -> DkIcons.Pulse
        Kind.DriveTest -> DkIcons.Road
    }

fun Session.date(): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

fun Session.summary(resources: Resources): String? = listOfNotNull(
    verdict?.let { resources.getString(if (kind == Kind.DriveTest) it.result else it.title) },
    codes?.takeIf { kind != Kind.FreezeFrame }?.let { resources.getQuantityString(R.plurals.codes, it, it) },
).joinToString(" · ").ifEmpty { null }
