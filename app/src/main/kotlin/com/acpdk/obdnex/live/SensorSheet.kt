package com.acpdk.obdnex.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.ui.MutedText
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.Field
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.Panel
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.Sheet
import com.acpdk.obdnex.ui.kit.SheetHead
import com.acpdk.obdnex.ui.shownUnit

@Composable
fun SensorSheet(sensors: List<Sensor>, selected: List<Sensor>, onSelect: (List<Sensor>) -> Unit, onDismiss: () -> Unit) = Sheet(onDismiss, scrolls = false) {
    var query by rememberSaveable { mutableStateOf("") }
    val words = query.trim().split(' ').filter { it.isNotEmpty() }
    val found = remember(sensors, selected, query) {
        sensors.filter { it !in selected && words.all { word -> it.name.contains(word, ignoreCase = true) || it.id.contains(word, ignoreCase = true) || it.unit.equals(word, ignoreCase = true) } }
    }
    SheetHead(stringResource(R.string.choose_sensors), stringResource(R.string.choose_sensors_hint))
    Field(
        stringResource(R.string.search),
        query,
        { query = it },
        Modifier.padding(start = DkSpace.s5, end = DkSpace.s5, top = DkSpace.s3),
        placeholder = stringResource(R.string.sensor_search_placeholder),
        leading = DkIcons.Search,
    )
    LazyColumn(
        contentPadding = PaddingValues(DkSpace.s4),
        verticalArrangement = Arrangement.spacedBy(DkSpace.s2),
    ) {
        if (words.isEmpty()) {
            item {
                Group(stringResource(R.string.shown_sensors)) {
                    selected.forEachIndexed { index, sensor ->
                        row {
                            RowItem(
                                sensor.name,
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s1)) {
                                        IconBtn(DkIcons.Up, stringResource(R.string.move_up), { onSelect(selected.moved(index)) }, small = true, enabled = index > 0)
                                        IconBtn(DkIcons.X, stringResource(R.string.remove), { onSelect(selected - sensor) }, small = true)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        item { Group(stringResource(R.string.available_sensors)) {} }
        if (found.isEmpty()) item { MutedText(stringResource(R.string.no_sensors_found)) }
        items(found, key = { it.id }) { sensor ->
            Panel {
                RowItem(
                    sensor.name,
                    sub = sensor.shownUnit.ifEmpty { null },
                    trailing = { IconBtn(DkIcons.Plus, stringResource(R.string.add), { onSelect(selected + sensor) }, small = true) },
                    onClick = { onSelect(selected + sensor) },
                )
            }
        }
    }
}

private fun List<Sensor>.moved(index: Int) = toMutableList().apply { add(index - 1, removeAt(index)) }
