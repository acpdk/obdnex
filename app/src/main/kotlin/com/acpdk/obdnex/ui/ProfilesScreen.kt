package com.acpdk.obdnex.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.R
import com.acpdk.obdnex.data.Profile
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Fab
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.RowItem

@Composable
fun ProfilesScreen(onBack: () -> Unit, onEdit: (Long?) -> Unit) {
    val history = app().history
    val profiles by history.profiles.collectAsStateWithLifecycle(emptyList())
    val active by history.active.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        Page(stringResource(R.string.profiles), onBack) {
            item {
                Group(stringResource(R.string.profiles), hint = stringResource(R.string.profiles_hint)) {
                    row {
                        RowItem(
                            stringResource(R.string.no_profile),
                            sub = stringResource(R.string.no_profile_summary),
                            leading = { Selected(active == null) },
                            onClick = { history.activate(null) },
                        )
                    }
                    profiles.forEach { profile ->
                        row {
                            RowItem(
                                profile.name,
                                sub = profile.summary(),
                                leading = { Selected(active == profile.id) },
                                trailing = { IconBtn(DkIcons.Edit, stringResource(R.string.edit_profile), { onEdit(profile.id) }, small = true) },
                                onClick = { history.activate(profile.id) },
                            )
                        }
                    }
                }
            }
        }
        Fab(
            stringResource(R.string.add_profile),
            DkIcons.Plus,
            { onEdit(null) },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(DkSpace.s4),
        )
    }
}

@Composable
private fun Selected(selected: Boolean) = Box(Modifier.size(18.dp)) {
    if (selected) Icon(DkIcons.Check, stringResource(R.string.active_profile), tint = DkTheme.colors.accent)
}

fun Profile.summary() = listOf(make, model, year?.toString().orEmpty(), engine).filter { it.isNotBlank() }.joinToString(" ").ifEmpty { null }
