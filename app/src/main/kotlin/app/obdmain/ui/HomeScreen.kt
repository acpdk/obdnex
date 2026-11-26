package app.obdmain.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.content.edit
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import app.obdmain.R
import app.obdmain.connection.ConnectionState
import app.obdmain.ui.kit.Banner
import app.obdmain.ui.kit.Bar
import app.obdmain.ui.kit.BtnKind
import app.obdmain.ui.kit.BtnSize
import app.obdmain.ui.kit.DkButton
import app.obdmain.ui.kit.DkIcons
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.DkTheme
import app.obdmain.ui.kit.GridGroup
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.IconBtn
import app.obdmain.ui.kit.PageBody
import app.obdmain.ui.kit.Panel
import app.obdmain.ui.kit.RowItem
import app.obdmain.ui.kit.Tile
import app.obdmain.ui.kit.Tone
import app.obdmain.ui.kit.linkRow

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
    val active by app.history.active.collectAsStateWithLifecycle()
    val profile by produceState<String?>(null, active) { value = active?.let { app.history.profile(it)?.name } }
    val invite by app.sharing.invite.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf(false) }
    val newsletter = rememberNewsletter()
    if (asking) ShareSheet({ asking = false })
    Column(Modifier.fillMaxSize().background(DkTheme.colors.bg)) {
        Bar(stringResource(R.string.app_name)) {
            IconBtn(DkIcons.History, stringResource(R.string.history), { onOpen(HistoryRoute) })
            IconBtn(DkIcons.Gear, stringResource(R.string.settings), { onOpen(SettingsRoute) })
        }
        PageBody {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
                    ConnectionBanner(state)
                    if (connected) {
                        DkButton(stringResource(R.string.disconnect), connection::disconnect, kind = BtnKind.Secondary, block = true)
                    } else {
                        DkButton(
                            stringResource(R.string.connect),
                            { permissions.launch(connection.permissions) },
                            loading = state == ConnectionState.Connecting,
                            block = true,
                        )
                    }
                }
            }
            item {
                val name = profile ?: stringResource(R.string.no_profile)
                val summary = stringResource(R.string.no_profile_summary).takeIf { profile == null }
                Group(stringResource(R.string.profile)) {
                    linkRow(name, small = summary) {
                        onOpen(ProfilesRoute)
                    }
                }
            }
            if (invite) item { ShareInvite { asking = true } } else if (newsletter.shown) item { NewsletterInvite(newsletter) }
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

class Newsletter(private val preferences: SharedPreferences, analyses: Int) {
    var shown by mutableStateOf(analyses >= NEWSLETTER_AFTER && !preferences.getBoolean(DISMISSED, false))
        private set

    fun dismiss() {
        preferences.edit { putBoolean(DISMISSED, true) }
        shown = false
    }

    private companion object {
        const val DISMISSED = "dismissed"
    }
}

@Composable
private fun rememberNewsletter(): Newsletter {
    val context = LocalContext.current
    val sessions by app().history.sessions.collectAsStateWithLifecycle(emptyList())
    return remember(sessions.size >= NEWSLETTER_AFTER) { Newsletter(context.getSharedPreferences(NEWSLETTER_PREFERENCES, Context.MODE_PRIVATE), sessions.size) }
}

@Composable
private fun NewsletterInvite(newsletter: Newsletter) {
    val uri = LocalUriHandler.current
    Panel {
        Column(Modifier.padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
            Text(stringResource(R.string.newsletter_title), style = MaterialTheme.typography.titleMedium, color = DkTheme.colors.text)
            Text(stringResource(R.string.newsletter_invite), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                DkButton(stringResource(R.string.subscribe), {
                    newsletter.dismiss()
                    uri.openUri(NEWSLETTER)
                }, kind = BtnKind.Secondary, size = BtnSize.Md)
                DkButton(stringResource(R.string.not_now), newsletter::dismiss, kind = BtnKind.Ghost, size = BtnSize.Md)
            }
        }
    }
}

const val NEWSLETTER_PREFERENCES = "newsletter"
private const val NEWSLETTER_AFTER = 3
