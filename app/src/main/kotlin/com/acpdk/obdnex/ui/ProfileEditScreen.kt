package com.acpdk.obdnex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.core.Baseline
import com.acpdk.obdnex.live.number
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.SettingRow
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.CAR_MAKES
import com.acpdk.obdnex.core.models
import com.acpdk.obdnex.core.FIRST_OBD_YEAR
import com.acpdk.obdnex.data.Profile
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.ChooseSheet
import com.acpdk.obdnex.ui.kit.ConfirmSheet
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkIcons
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.Field
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.Select
import java.time.Year
import kotlinx.coroutines.launch

@Composable
fun ProfileEditScreen(id: Long?, onBack: () -> Unit) {
    val app = app()
    val history = app.history
    val scope = rememberCoroutineScope()
    var loaded by rememberSaveable { mutableStateOf(id == null) }
    var name by rememberSaveable { mutableStateOf("") }
    var make by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf("") }
    var engine by rememberSaveable { mutableStateOf("") }
    var vin by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf<Choice?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    val learning by history.learning.collectAsStateWithLifecycle()
    val learned by produceState(emptyMap<String, Baseline>(), id, learning) { value = id?.let { history.baselines(it) }.orEmpty() }
    LaunchedEffect(id) {
        if (loaded || id == null) return@LaunchedEffect
        history.profile(id)?.let {
            name = it.name
            make = it.make
            model = it.model
            year = it.year?.toString().orEmpty()
            engine = it.engine
            vin = it.vin.orEmpty()
        }
        loaded = true
    }
    LaunchedEffect(vin) {
        if (!loaded || vin.length != VIN_LENGTH) return@LaunchedEffect
        val found = app.identity(vin) ?: return@LaunchedEffect
        if (make.isBlank()) make = found.make
        if (model.isBlank() && make.equals(found.make, ignoreCase = true)) model = found.model.orEmpty()
        if (year.isBlank()) year = found.year?.toString().orEmpty()
    }
    fun profile() = Profile(id ?: 0, name.trim(), make.trim(), model.trim(), year.toIntOrNull(), engine.trim(), vin.trim().uppercase().ifEmpty { null })
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    Page(stringResource(if (id == null) R.string.add_profile else R.string.edit_profile), onBack) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s4)) {
                Field(stringResource(R.string.profile_name), name, { name = it }, placeholder = stringResource(R.string.profile_name_placeholder), keyboardOptions = words)
                val choose = stringResource(R.string.choose)
                Select(stringResource(R.string.make), make.ifBlank { null }, choose, { choosing = Choice.Make })
                Select(stringResource(R.string.model), model.ifBlank { null }, choose, { choosing = Choice.Model })
                Select(stringResource(R.string.model_year), year.ifBlank { null }, choose, { choosing = Choice.Year })
                Field(stringResource(R.string.engine), engine, { engine = it }, placeholder = stringResource(R.string.engine_placeholder))
                Field(
                    stringResource(R.string.vin),
                    vin,
                    { vin = it.uppercase().take(VIN_LENGTH) },
                    hint = stringResource(R.string.vin_hint),
                    mono = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                DkButton(
                    stringResource(R.string.save),
                    {
                        saving = true
                        scope.launch {
                            history.save(profile())
                            app.learnType(profile())
                            onBack()
                        }
                    },
                    enabled = loaded && name.isNotBlank() && !saving,
                    block = true,
                )
                if (id != null) DkButton(stringResource(R.string.delete_profile), { deleting = true }, kind = BtnKind.Danger, icon = DkIcons.Trash)
            }
        }
        if (id != null) learnedItems(learned) { forgetting = true }
    }
    if (forgetting && id != null) {
        ConfirmSheet(
            stringResource(R.string.forget_learned_title),
            stringResource(R.string.forget_learned_warning),
            stringResource(R.string.forget_learned),
            { scope.launch { history.forget(id) } },
            { forgetting = false },
            danger = true,
        )
    }
    when (choosing) {
        Choice.Make -> {
            fun pick(chosen: String) {
                if (!chosen.equals(make, ignoreCase = true)) model = ""
                make = chosen
            }
            ChooseSheet(stringResource(R.string.make), CAR_MAKES.map { it to it }, make, ::pick, { choosing = null }, onCustom = ::pick)
        }
        Choice.Model -> ChooseSheet(stringResource(R.string.model), models(app.models, make).map { it to it }, model, { model = it }, { choosing = null }, onCustom = { model = it })
        Choice.Year -> {
            val none = stringResource(R.string.none)
            val years = (Year.now().value + 1 downTo FIRST_OBD_YEAR).map { it.toString() to it.toString() }
            ChooseSheet(stringResource(R.string.model_year), listOf("" to none) + years, year, { year = it }, { choosing = null })
        }
        null -> Unit
    }
    if (deleting) {
        ConfirmSheet(
            stringResource(R.string.delete_profile_title, name),
            stringResource(R.string.delete_profile_warning),
            stringResource(R.string.delete_forever),
            {
                scope.launch {
                    history.delete(profile())
                    onBack()
                }
            },
            { deleting = false },
            danger = true,
        )
    }
}

/** What the app learned about this car, sensor by sensor, so the person sees what shapes the dashboard and can wipe it. */
private fun LazyListScope.learnedItems(learned: Map<String, Baseline>, onForget: () -> Unit) {
    item {
        Group(stringResource(R.string.learned_title), hint = stringResource(R.string.learned_hint)) {
            if (learned.isEmpty()) {
                row { SettingRow(stringResource(R.string.learned_none)) }
            } else {
                learned.values.sortedBy { it.sensor.name }.forEach { baseline ->
                    val sensor = baseline.sensor
                    val usual = baseline.usual
                    val range = "${sensor.number(usual.start)}–${sensor.number(usual.endInclusive)} ${sensor.shownUnit}".trim()
                    row {
                        RowItem(
                            sensor.label(),
                            sub = if (baseline.known) {
                                stringResource(R.string.usual_range, range) + " · " + pluralStringResource(R.plurals.drives, baseline.sessions, baseline.sessions)
                            } else {
                                stringResource(R.string.still_learning)
                            },
                        )
                    }
                }
            }
        }
    }
    if (learned.isNotEmpty()) item { DkButton(stringResource(R.string.forget_learned), onForget, kind = BtnKind.Danger, icon = DkIcons.Trash) }
}

private enum class Choice { Make, Model, Year }

private const val VIN_LENGTH = 17
