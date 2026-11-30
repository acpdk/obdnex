package com.acpdk.obdnex.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.acpdk.obdnex.BuildConfig
import com.acpdk.obdnex.R
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.Panel
import com.acpdk.obdnex.ui.kit.SealIcon
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.linkRow

data class Release(val version: String, @StringRes val changes: List<Int>)

val RELEASES = listOf(
    Release(
        "0.1.0",
        listOf(
            R.string.change_scans,
            R.string.change_codes,
            R.string.change_live,
            R.string.change_derived,
            R.string.change_manufacturer,
            R.string.change_drive,
            R.string.change_profiles,
            R.string.change_units,
            R.string.change_adapters,
            R.string.change_sharing,
        ),
    ),
)

private data class Notice(@StringRes val name: Int, @StringRes val license: Int, val url: String)

private val NOTICES = listOf(
    Notice(R.string.notice_faults, R.string.license_cc0, "https://github.com/foerbsnavi/OBDex"),
    Notice(R.string.notice_sensors, R.string.license_cc_by_sa, "https://github.com/OBDb/SAEJ1979"),
    Notice(R.string.notice_vehicles, R.string.license_cc_by_sa, "https://github.com/OBDb"),
    Notice(R.string.notice_vpic, R.string.license_public_domain, "https://vpic.nhtsa.dot.gov"),
    Notice(R.string.notice_vin, R.string.license_cc_by_sa, "https://en.wikibooks.org/wiki/Vehicle_Identification_Numbers_(VIN_codes)"),
    Notice(R.string.notice_usb, R.string.license_mit, "https://github.com/mik3y/usb-serial-for-android"),
    Notice(R.string.notice_jetpack, R.string.license_apache, "https://www.apache.org/licenses/LICENSE-2.0"),
    Notice(R.string.notice_fonts, R.string.license_ofl, "https://openfontlicense.org"),
)

@Composable
fun AboutScreen(onBack: () -> Unit, onShared: () -> Unit, onSupporters: () -> Unit) {
    val uri = LocalUriHandler.current
    val resources = LocalResources.current
    val sharing = app().sharing
    Page(stringResource(R.string.about), onBack) {
        item { Header() }
        RELEASES.forEachIndexed { index, release ->
            item {
                Group(if (index == 0) stringResource(R.string.whats_new) else null) {
                    row {
                        Column(Modifier.fillMaxWidth().padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                            Text(stringResource(R.string.release_title, release.version), style = MaterialTheme.typography.titleSmall, color = DkTheme.colors.text)
                            release.changes.forEach { change ->
                                Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                                    Text(stringResource(R.string.bullet), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.accent)
                                    Text(stringResource(change), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Group(stringResource(R.string.maker), hint = stringResource(R.string.maker_hint)) {
                linkRow(resources.getString(R.string.supporters), small = resources.getString(R.string.supporters_row)) { onSupporters() }
                linkRow(resources.getString(R.string.website), value = WEBSITE_NAME) { uri.openUri(WEBSITE) }
            }
        }
        item {
            Group(stringResource(R.string.privacy)) {
                if (BuildConfig.PRIVACY.isNotBlank()) linkRow(resources.getString(R.string.privacy_policy)) { uri.openUri(BuildConfig.PRIVACY) }
                if (sharing.available) linkRow(resources.getString(R.string.shared_data), onClick = onShared)
                if (BuildConfig.CONTACT.isNotBlank()) row { SettingRow(stringResource(R.string.contact), small = BuildConfig.CONTACT) }
                row { SettingRow(stringResource(R.string.privacy_summary)) }
            }
        }
        item {
            Group(stringResource(R.string.licenses), hint = stringResource(R.string.copyright)) {
                linkRow(resources.getString(R.string.notice_app), small = resources.getString(R.string.license_mit)) { uri.openUri(MIT) }
                NOTICES.forEach { notice ->
                    linkRow(resources.getString(notice.name), small = resources.getString(notice.license)) { uri.openUri(notice.url) }
                }
            }
        }
    }
}

@Composable
private fun Header() = Panel {
    Row(Modifier.padding(DkSpace.s4), horizontalArrangement = Arrangement.spacedBy(DkSpace.s4), verticalAlignment = Alignment.CenterVertically) {
        SealIcon(DkIcons.Gauge, size = DkSpace.s7)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = DkTheme.colors.text)
            Text(
                stringResource(R.string.version_build, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = DkTheme.type.mono,
                color = DkTheme.colors.textMuted,
            )
            Text(stringResource(R.string.about_tagline), style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)
        }
    }
}

private const val MIT = "https://opensource.org/license/mit"
private const val WEBSITE_NAME = "acpdk.com"
const val WEBSITE = "https://acpdk.com/?utm_source=obdnex"
