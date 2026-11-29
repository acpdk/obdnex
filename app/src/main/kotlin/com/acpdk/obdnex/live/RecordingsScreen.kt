package com.acpdk.obdnex.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.R
import com.acpdk.obdnex.data.Kind
import com.acpdk.obdnex.ui.FeatureIcon
import com.acpdk.obdnex.ui.LocalNavigate
import com.acpdk.obdnex.ui.ProfilesRoute
import com.acpdk.obdnex.ui.app
import com.acpdk.obdnex.ui.date
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.Empty
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.linkRow

/** Every recording of the active vehicle, newest first, each opening on its time line. */
@Composable
fun RecordingsScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val app = app()
    val history = app.history
    val navigate = LocalNavigate.current
    val active by history.active.collectAsStateWithLifecycle()
    val recorded by history.recorded.collectAsStateWithLifecycle(emptyList())
    val profile by produceState<String?>(null, active) { value = active?.let { history.profile(it)?.name } }
    Page(stringResource(R.string.recordings), onBack) {
        item {
            val noProfile = stringResource(R.string.no_profile)
            Group(stringResource(R.string.profile), hint = stringResource(R.string.recordings_profile_hint)) {
                linkRow(profile ?: noProfile) { navigate(ProfilesRoute) }
            }
        }
        if (recorded.isEmpty()) {
            item { Empty(stringResource(R.string.recordings_none_title), stringResource(R.string.recordings_none), icon = DkIcons.Record) }
        } else {
            val (made, automatic) = recorded.partition { it.kind == Kind.Recording }
            if (made.isNotEmpty()) {
                item {
                    Group(stringResource(R.string.recordings), hint = stringResource(R.string.recordings_hint)) {
                        made.forEach { session ->
                            row {
                                RowItem(
                                    session.date(),
                                    sub = stringResource(R.string.recording),
                                    leading = { FeatureIcon(DkIcons.Record) },
                                    onClick = { onOpen(session.id) },
                                )
                            }
                        }
                    }
                }
            }
            if (automatic.isNotEmpty()) {
                item {
                    Group(stringResource(R.string.live_sessions), hint = stringResource(R.string.live_sessions_hint)) {
                        automatic.forEach { session ->
                            row {
                                RowItem(
                                    session.date(),
                                    sub = stringResource(R.string.live_data),
                                    leading = { FeatureIcon(DkIcons.Pulse) },
                                    onClick = { onOpen(session.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
