package com.acpdk.obdnex.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Knowledge
import com.acpdk.obdnex.core.Outcome
import com.acpdk.obdnex.core.VehicleGroup
import com.acpdk.obdnex.core.caseReport
import com.acpdk.obdnex.ui.kit.Badge
import com.acpdk.obdnex.ui.kit.BtnKind
import com.acpdk.obdnex.ui.kit.BtnSize
import com.acpdk.obdnex.ui.kit.ChooseSheet
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Tone
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

fun repairLabel(resources: Resources, knowledge: Knowledge?, repair: String): String {
    val component = knowledge?.component(repair)?.name ?: repair.substringBefore('.').replace('_', ' ').replaceFirstChar(Char::uppercase)
    val action = ACTIONS[repair.substringAfter('.')]?.let(resources::getString) ?: repair.substringAfter('.')
    return resources.getString(R.string.repair_label, component, action)
}

@Composable
fun vehicleGroup(): VehicleGroup? {
    val sharing = app().sharing
    val vehicle by produceState<VehicleGroup?>(null) { value = sharing.vehicle() }
    return vehicle
}

fun LazyListScope.knownFixes(code: String) = item {
    val sharing = app().sharing
    val knowledge by sharing.knowledge.collectAsStateWithLifecycle()
    val vehicle = vehicleGroup() ?: return@item
    val enabled by sharing.enabled.collectAsStateWithLifecycle()
    val causes = knowledge?.causes(code, vehicle).orEmpty().take(MAX_FIXES)
    if (causes.isEmpty() && (enabled || !sharing.available)) return@item
    val resources = LocalResources.current
    var asking by rememberSaveable { mutableStateOf(false) }
    val hint = stringResource(if (causes.isEmpty()) R.string.known_fixes_empty else R.string.known_fixes_hint)
    Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
        Group(stringResource(R.string.known_fixes), hint = hint) {
            causes.forEach { cause ->
                row {
                    SettingRow(repairLabel(resources, knowledge, cause.repair), small = pluralStringResource(R.plurals.cases, cause.cases, cause.cases)) {
                        Badge(stringResource(R.string.percent, (cause.probability * PERCENT).roundToInt()), tone = Tone.Plain)
                    }
                }
            }
        }
        if (!enabled && sharing.available) DkButton(stringResource(R.string.add_yours), { asking = true }, kind = BtnKind.Ghost, size = BtnSize.Sm)
    }
    if (asking) ShareSheet({ asking = false })
}

@Composable
fun WhatFixedIt(key: String, code: String) {
    val sharing = app().sharing
    val enabled by sharing.enabled.collectAsStateWithLifecycle()
    val knowledge by sharing.knowledge.collectAsStateWithLifecycle()
    val repairs = knowledge?.repairs(code).orEmpty()
    var answered by rememberSaveable(key) { mutableStateOf(sharing.answered(key)) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val resources = LocalResources.current
    var consenting by rememberSaveable { mutableStateOf(false) }
    if (!sharing.available || repairs.isEmpty() || answered) return
    DkButton(stringResource(R.string.what_fixed_it), { if (enabled) asking = true else consenting = true }, kind = BtnKind.Ghost, size = BtnSize.Sm)
    if (consenting) ShareSheet({ consenting = false }) { asking = true }
    if (asking) {
        val thanks = stringResource(R.string.thanks_for_sharing)
        ChooseSheet(
            stringResource(R.string.what_fixed_code, code),
            repairs.map { it to repairLabel(resources, knowledge, it) } + (UNKNOWN to stringResource(R.string.dont_know)),
            null,
            { repair ->
                scope.launch {
                    if (repair == UNKNOWN || sharing.offer(caseReport(sharing.vehicle(), code, repair, Outcome.Fixed))) {
                        answered = true
                        sharing.answer(key)
                        if (repair != UNKNOWN) toast.show(thanks)
                    }
                }
            },
            { asking = false },
        )
    }
}

private val ACTIONS = mapOf(
    "replace" to R.string.action_replace,
    "repair" to R.string.action_repair,
    "clean" to R.string.action_clean,
    "tighten" to R.string.action_tighten,
    "adjust" to R.string.action_adjust,
    "update" to R.string.action_update,
    "refill" to R.string.action_refill,
)

private const val UNKNOWN = ""
private const val MAX_FIXES = 5
private const val PERCENT = 100
