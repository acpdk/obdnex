package com.acpdk.obdnex.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.acpdk.obdnex.BuildConfig
import com.acpdk.obdnex.R
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.Panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Supporter(val name: String, val tier: Int)

@Serializable
private data class Supporters(val supporters: List<Supporter> = emptyList())

enum class Tier(@StringRes val label: Int) { Supporter(R.string.tier_1), Crew(R.string.tier_2), Sponsor(R.string.tier_3) }

@Composable
fun SupportersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val supporters by produceState(emptyList<Supporter>()) {
        value = withContext(Dispatchers.IO) {
            runCatching { JSON.decodeFromString<Supporters>(context.assets.open(FILE).bufferedReader().use { it.readText() }).supporters }.getOrDefault(emptyList())
        }
    }
    SupportersContent(supporters, onBack)
}

@Composable
fun SupportersContent(all: List<Supporter>, onBack: () -> Unit, sponsors: String = BuildConfig.SPONSORS) {
    val uri = LocalUriHandler.current
    val supporters = all.filter { it.tier in 1..Tier.entries.size }.sortedWith(compareByDescending<Supporter> { it.tier }.thenBy { it.name.lowercase() })
    Page(stringResource(R.string.supporters), onBack) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
                Text(stringResource(R.string.supporters_title), style = MaterialTheme.typography.headlineSmall, color = DkTheme.colors.text)
                Text(stringResource(R.string.supporters_intro), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted)
                if (sponsors.isNotBlank()) {
                    Text(stringResource(R.string.supporters_sponsors), style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.textMuted)
                    DkButton(stringResource(R.string.support_sponsors), { uri.openUri(sponsors) }, icon = DkIcons.Heart, block = true)
                }
            }
        }
        item {
            // "Yours could be the first" only makes sense when there is a way to join.
            val hint = if (supporters.isEmpty() && sponsors.isNotBlank()) R.string.supporters_empty else R.string.supporters_hint
            Group(stringResource(R.string.thanks_to), hint = stringResource(hint)) {
                supporters.forEach { supporter -> row { Name(supporter) } }
            }
        }
        // The tier legend explains the marks next to each name, so it is hidden while the list is empty.
        if (supporters.isNotEmpty()) item {
            Row(Modifier.padding(horizontal = DkSpace.s1), horizontalArrangement = Arrangement.spacedBy(DkSpace.s4)) {
                Tier.entries.reversed().forEach { tier ->
                    Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s1), verticalAlignment = Alignment.CenterVertically) {
                        Marks(tier.ordinal + 1)
                        Text(stringResource(tier.label), style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun Name(supporter: Supporter) {
    val tier = Tier.entries[supporter.tier - 1]
    val label = stringResource(tier.label)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = DkSpace.s4, vertical = DkSpace.s3).semantics(mergeDescendants = true) { contentDescription = "${supporter.name}, $label" },
        horizontalArrangement = Arrangement.spacedBy(DkSpace.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            supporter.name,
            Modifier.weight(1f),
            style = if (tier == Tier.Sponsor) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (tier == Tier.Supporter) DkTheme.colors.textMuted else DkTheme.colors.text,
        )
        Marks(supporter.tier)
    }
}

@Composable
private fun Marks(count: Int) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    repeat(Tier.entries.size) { index ->
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (index < count) DkTheme.colors.accent else DkTheme.colors.line))
    }
}

private val JSON = Json { ignoreUnknownKeys = true }
private const val FILE = "supporters.json"
