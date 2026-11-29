package com.acpdk.obdnex.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.acpdk.obdnex.R
import com.acpdk.obdnex.connection.ConnectionState
import com.acpdk.obdnex.live.RecordingStrip
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.Bar
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.BtnSize
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.GridGroup
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.PageBody
import com.acpdk.obdnex.ui.kit.Panel
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.Tile
import com.acpdk.obdnex.ui.kit.Tone
import com.acpdk.obdnex.ui.kit.linkRow

enum class Feature(@StringRes val title: Int, @StringRes val summary: Int, val icon: ImageVector, val route: NavKey) {
    QuickScan(R.string.quick_scan, R.string.quick_scan_summary, DkIcons.Gauge, QuickScanRoute),
    FullScan(R.string.full_scan, R.string.full_scan_summary, DkIcons.Command, FullScanRoute),
    FreezeFrame(R.string.freeze_frame, R.string.freeze_frame_summary, DkIcons.Snow, FreezeFrameRoute),
    LiveData(R.string.live_data, R.string.live_data_summary, DkIcons.Pulse, LiveRoute),
    DriveTests(R.string.drive_tests, R.string.drive_tests_summary, DkIcons.Road, DriveTestsRoute),
    VehicleInfo(R.string.vehicle_info, R.string.vehicle_info_summary, DkIcons.Car, VehicleInfoRoute),
}

@Composable
fun HomeScreen(onOpen: (NavKey) -> Unit) {
    val app = app()
    val connection = app.connection
    val state by connection.state.collectAsStateWithLifecycle()
    val connected = state is ConnectionState.Connected
    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) { connection.connect() }
    val wanted = remember(connection) {
        (connection.permissions.toList() + listOfNotNull(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null)).toTypedArray()
    }
    val active by app.history.active.collectAsStateWithLifecycle()
    val profile by produceState<String?>(null, active) { value = active?.let { app.history.profile(it)?.name } }
    val invite by app.sharing.invite.collectAsStateWithLifecycle()
    val capture by app.recorder.capture.collectAsStateWithLifecycle()
    val recorded by app.history.recorded.collectAsStateWithLifecycle(emptyList())
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) ShareSheet({ asking = false })
    Column(Modifier.fillMaxSize().background(DkTheme.colors.bg)) {
        Bar(stringResource(R.string.app_name)) {
            IconBtn(DkIcons.History, stringResource(R.string.history), { onOpen(HistoryRoute) })
            IconBtn(DkIcons.Gear, stringResource(R.string.settings), { onOpen(SettingsRoute) })
        }
        PageBody {
            capture?.let { running ->
                item { RecordingStrip(running, { onOpen(LiveRoute) }, app.recorder::stop) }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
                    ConnectionBanner(state)
                    if (connected) {
                        DkButton(stringResource(R.string.disconnect), connection::disconnect, kind = BtnKind.Secondary, block = true)
                    } else {
                        DkButton(
                            stringResource(R.string.connect),
                            { permissions.launch(wanted) },
                            loading = state == ConnectionState.Connecting,
                            block = true,
                        )
                    }
                }
            }
            item {
                val name = profile ?: stringResource(R.string.no_profile)
                val summary = stringResource(R.string.no_profile_summary).takeIf { profile == null }
                val count = recorded.size
                Group(stringResource(R.string.profile)) {
                    linkRow(name, small = summary) {
                        onOpen(ProfilesRoute)
                    }
                    row {
                        RowItem(
                            stringResource(R.string.recordings),
                            sub = if (count == 0) stringResource(R.string.recordings_none_summary) else pluralStringResource(R.plurals.recordings_count, count, count),
                            leading = { FeatureIcon(DkIcons.Chart) },
                            onClick = { onOpen(RecordingsRoute) },
                        )
                    }
                }
            }
            if (invite) item { ShareInvite { asking = true } }
            item {
                GridGroup(stringResource(R.string.diagnosis), Feature.entries, hint = stringResource(R.string.connect_first).takeIf { !connected }) { feature, modifier ->
                    Tile(stringResource(feature.title), feature.icon, modifier, sub = stringResource(feature.summary), enabled = connected) { onOpen(feature.route) }
                }
            }
            item {
                Group(stringResource(R.string.offline)) {
                    row {
                        RowItem(
                            stringResource(R.string.code_lookup),
                            sub = stringResource(R.string.code_lookup_summary),
                            leading = { FeatureIcon(DkIcons.Search) },
                            onClick = { onOpen(CodeLookupRoute) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FeatureIcon(icon: ImageVector) = Icon(icon, null, Modifier.size(20.dp), tint = DkTheme.colors.accent)

@Composable
private fun ConnectionBanner(state: ConnectionState) = when (state) {
    ConnectionState.Idle -> Banner(stringResource(R.string.not_connected))
    ConnectionState.Connecting -> Banner(stringResource(R.string.connecting))
    is ConnectionState.Connected -> Banner(stringResource(R.string.connected_via, state.adapter), tone = Tone.Ok)
    ConnectionState.NotFound -> Banner(stringResource(R.string.adapter_not_found), tone = Tone.Warn)
    ConnectionState.Lost -> Banner(stringResource(R.string.connection_lost), tone = Tone.Danger)
}

@Composable
private fun ShareInvite(onMore: () -> Unit) {
    val sharing = app().sharing
    Panel {
        Column(Modifier.padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
            Text(stringResource(R.string.invite_title), style = MaterialTheme.typography.titleMedium, color = DkTheme.colors.text)
            Text(stringResource(R.string.invite_text), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                DkButton(stringResource(R.string.learn_more), onMore, kind = BtnKind.Secondary, size = BtnSize.Md)
                DkButton(stringResource(R.string.not_now), sharing::decline, kind = BtnKind.Ghost, size = BtnSize.Md)
            }
        }
    }
}

