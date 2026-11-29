package com.acpdk.obdnex.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.BuiltIn
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.core.Template
import com.acpdk.obdnex.ui.LocalToast
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Field
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.IconBtn
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.Sheet
import com.acpdk.obdnex.ui.kit.SheetHead

@Composable
fun TemplateSheet(
    saved: List<Template>,
    available: List<Sensor>,
    selected: List<Sensor>,
    onApply: (Template) -> Boolean,
    onKeep: (String) -> Unit,
    onForget: (Template) -> Unit,
    onDismiss: () -> Unit,
) = Sheet(onDismiss) {
    val resources = LocalResources.current
    val toast = LocalToast.current
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val missing = stringResource(R.string.template_missing)
    val current = selected.map { it.id }
    fun matches(text: String) = query.isBlank() || text.contains(query.trim(), ignoreCase = true)
    val builtIn = BuiltIn.entries.map { it.template to resources.getString(it.label) }.filter { (_, label) -> matches(label) }
    val yours = saved.filter { matches(it.name) }.sortedBy { it.name.lowercase() }
    @Composable
    fun Choice(template: Template, label: String, trailing: (@Composable () -> Unit)? = null) {
        val count = template.pick(available).size
        RowItem(
            label,
            sub = resources.getQuantityString(R.plurals.sensors_available, count, count),
            trailing = when {
                trailing != null -> ({ trailing() })
                template.sensors == current -> ({ Icon(DkIcons.Check, stringResource(R.string.active_template), Modifier.padding(end = DkSpace.s2).size(18.dp), tint = DkTheme.colors.accent) })
                else -> null
            },
            onClick = {
                if (onApply(template)) onDismiss() else toast.show(missing, error = true)
            },
        )
    }
    SheetHead(stringResource(R.string.templates), stringResource(R.string.templates_hint))
    Column(Modifier.padding(DkSpace.s5), verticalArrangement = Arrangement.spacedBy(DkSpace.s4)) {
        Field(stringResource(R.string.search), query, { query = it }, leading = DkIcons.Search)
        if (builtIn.isNotEmpty()) {
            Group(stringResource(R.string.templates_built_in)) {
                builtIn.forEach { (template, label) -> row { Choice(template, label) } }
            }
        }
        Group(stringResource(R.string.templates_yours), hint = stringResource(R.string.templates_none).takeIf { yours.isEmpty() }) {
            yours.forEach { template ->
                row { Choice(template, template.name) { IconBtn(DkIcons.Trash, stringResource(R.string.delete_template), { onForget(template) }, small = true) } }
            }
        }
        Field(stringResource(R.string.template_name), name, { name = it }, placeholder = stringResource(R.string.template_name_placeholder))
        DkButton(
            stringResource(R.string.save_template),
            {
                onKeep(name)
                name = ""
            },
            kind = BtnKind.Secondary,
            enabled = name.isNotBlank() && selected.isNotEmpty(),
            block = true,
        )
    }
}

val BuiltIn.label
    get() = when (this) {
        BuiltIn.Standard -> R.string.template_standard
        BuiltIn.Mixture -> R.string.template_mixture
        BuiltIn.Economy -> R.string.template_economy
        BuiltIn.Workshop -> R.string.template_workshop
        BuiltIn.Temperatures -> R.string.template_temperatures
        BuiltIn.Driving -> R.string.template_driving
        BuiltIn.Diesel -> R.string.template_diesel
        BuiltIn.Electrical -> R.string.template_electrical
    }
