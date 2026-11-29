package com.acpdk.obdnex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.VehicleGroup
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.BtnSize
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Panel
import com.acpdk.obdnex.ui.kit.Sheet
import com.acpdk.obdnex.ui.kit.SheetHead

@Composable
fun ShareSheet(onDismiss: () -> Unit, onAccepted: () -> Unit = {}) {
    val sharing = app().sharing
    val navigate = LocalNavigate.current
    val vehicle by produceState<VehicleGroup?>(null) { value = sharing.vehicle() }
    val preview = vehicle?.let { preview(it, sharing.lastCodes) }
    Sheet({
        sharing.decline()
        onDismiss()
    }) {
        SheetHead(stringResource(R.string.share_title), stringResource(R.string.share_reason))
        Column(Modifier.padding(start = DkSpace.s5, end = DkSpace.s5, top = DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s3)) {
            Benefit(DkIcons.Car, stringResource(R.string.share_benefit_yours))
            Benefit(DkIcons.Check, stringResource(R.string.share_benefit_others))
            Benefit(DkIcons.Shield, stringResource(R.string.share_benefit_private))
            Panel {
                Column(Modifier.padding(DkSpace.s4), verticalArrangement = Arrangement.spacedBy(DkSpace.s1)) {
                    Text(stringResource(R.string.share_preview), style = MaterialTheme.typography.titleSmall, color = DkTheme.colors.textMuted)
                    Text(
                        preview ?: stringResource(R.string.share_preview_generic),
                        style = if (preview == null) MaterialTheme.typography.bodyMedium else DkTheme.type.mono,
                        color = DkTheme.colors.text,
                    )
                }
            }
            Text(stringResource(R.string.share_purposes), style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)
            Text(stringResource(R.string.share_withdraw), style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)
            DkButton(
                stringResource(R.string.share_details),
                {
                    onDismiss()
                    navigate(SharedDataRoute)
                },
                kind = BtnKind.Ghost,
                size = BtnSize.Sm,
            )
        }
        Column(Modifier.padding(DkSpace.s5), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
            DkButton(
                stringResource(R.string.share_accept),
                {
                    sharing.enable(true)
                    onDismiss()
                    onAccepted()
                },
                kind = BtnKind.Secondary,
                block = true,
            )
            DkButton(
                stringResource(R.string.not_now),
                {
                    sharing.decline()
                    onDismiss()
                },
                kind = BtnKind.Secondary,
                block = true,
            )
        }
    }
}

@Composable
private fun Benefit(icon: ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s3), verticalAlignment = Alignment.Top) {
    Icon(icon, null, Modifier.padding(top = 2.dp).size(18.dp), tint = DkTheme.colors.accent)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.text)
}

private fun preview(vehicle: VehicleGroup, codes: List<String>): String? {
    val parts = listOfNotNull(
        listOfNotNull(vehicle.make, vehicle.model, vehicle.year?.toString()).joinToString(" ").ifEmpty { null },
        vehicle.fuel,
        vehicle.displacement?.let { "$it L" },
        codes.take(PREVIEW_CODES).joinToString(", ").ifEmpty { null },
    )
    return parts.joinToString(" · ").ifEmpty { null }
}

private const val PREVIEW_CODES = 4
