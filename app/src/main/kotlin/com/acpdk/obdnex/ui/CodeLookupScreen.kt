package com.acpdk.obdnex.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.FaultTitle
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.Empty
import com.acpdk.obdnex.ui.kit.Field
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.RowItem
import kotlinx.coroutines.delay

@Composable
fun CodeLookupScreen(onBack: () -> Unit, onCode: (String) -> Unit) {
    val faults = app().faults
    var query by rememberSaveable { mutableStateOf("") }
    val results by produceState<List<FaultTitle>?>(null, query) {
        delay(TYPING_PAUSE)
        value = if (query.isBlank()) null else faults.search(query)
    }
    Page(stringResource(R.string.code_lookup), onBack) {
        item {
            Field(
                stringResource(R.string.code_lookup_label),
                query,
                { query = it },
                placeholder = stringResource(R.string.code_lookup_placeholder),
                leading = DkIcons.Search,
            )
        }
        val found = results
        when {
            found == null -> item { Empty(stringResource(R.string.code_lookup_empty_title), stringResource(R.string.code_lookup_hint), icon = DkIcons.Search) }
            found.isEmpty() -> item { Empty(stringResource(R.string.no_codes_found), stringResource(R.string.no_codes_found_hint), icon = DkIcons.Search) }
            else -> item {
                Group(stringResource(R.string.results)) {
                    found.forEach { fault -> row { RowItem(fault.code, mono = true, sub = fault.title, onClick = { onCode(fault.code) }) } }
                }
            }
        }
    }
}

private const val TYPING_PAUSE = 200L
