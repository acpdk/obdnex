package app.obdmain.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.obdmain.BuildConfig
import app.obdmain.R
import app.obdmain.ui.kit.Banner
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.DkTheme
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.Page
import app.obdmain.ui.kit.SettingRow
import app.obdmain.ui.kit.Tone
import app.obdmain.ui.kit.linkRow
import app.obdmain.ui.kit.switchRow
import app.obdmain.ui.kit.valueRow
import kotlinx.coroutines.launch

@Composable
fun SharedDataScreen(onBack: () -> Unit) {
    val sharing = app().sharing
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val enabled by sharing.enabled.collectAsStateWithLifecycle()
    val pending by sharing.pending.collectAsStateWithLifecycle(0)
    val last by produceState<String?>(null, pending) { value = sharing.lastBatch() }
    Page(stringResource(R.string.shared_data), onBack) {
        item { Banner(stringResource(if (enabled) R.string.sharing_on else R.string.sharing_off), tone = if (enabled) Tone.Ok else Tone.Plain) }
        item {
            val share = stringResource(R.string.share_anonymous)
            val hint = stringResource(R.string.share_withdraw)
            Group(stringResource(R.string.sharing)) {
                switchRow(share, enabled, {
                    sharing.enable(it)
                    if (!it) scope.launch { sharing.forget() }
                }, hint)
            }
        }
        item {
            val waiting = stringResource(R.string.waiting_to_send)
            Group(stringResource(R.string.what_is_sent), hint = stringResource(R.string.never_sent)) {
                row { SettingRow(stringResource(R.string.sent_vehicle)) }
                row { SettingRow(stringResource(R.string.sent_results)) }
                valueRow(waiting, pending.toString(), mono = true)
            }
        }
        item { Group(stringResource(R.string.why_title)) { row { SettingRow(stringResource(R.string.why_text)) } } }
        item {
            val policy = stringResource(R.string.privacy_policy)
            Group(stringResource(R.string.details_title)) {
                row { SettingRow(stringResource(R.string.legal_basis), small = stringResource(R.string.legal_basis_text)) }
                if (BuildConfig.CONTACT.isNotBlank()) row { SettingRow(stringResource(R.string.responsible), small = BuildConfig.CONTACT) }
                row { SettingRow(stringResource(R.string.where_it_goes), small = stringResource(R.string.where_it_goes_text)) }
                row { SettingRow(stringResource(R.string.how_it_is_used), small = stringResource(R.string.how_it_is_used_text)) }
                row { SettingRow(stringResource(R.string.how_long), small = stringResource(R.string.how_long_text)) }
                row { SettingRow(stringResource(R.string.deleting), small = stringResource(R.string.deleting_text)) }
                row { SettingRow(stringResource(R.string.answers_download), small = stringResource(R.string.answers_download_text)) }
                if (BuildConfig.PRIVACY.isNotBlank()) linkRow(policy) { uri.openUri(BuildConfig.PRIVACY) }
            }
        }
        item {
            Group(stringResource(R.string.last_sent)) {
                row {
                    Text(
                        last ?: stringResource(R.string.nothing_sent),
                        Modifier.padding(DkSpace.s4),
                        style = if (last == null) MaterialTheme.typography.bodyMedium else DkTheme.type.mono,
                        color = DkTheme.colors.text,
                    )
                }
            }
        }
    }
}
