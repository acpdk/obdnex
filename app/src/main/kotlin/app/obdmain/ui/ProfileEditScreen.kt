package app.obdmain.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.obdmain.R
import app.obdmain.core.CAR_MAKES
import app.obdmain.core.closest
import app.obdmain.core.models
import app.obdmain.core.FIRST_OBD_YEAR
import app.obdmain.data.Profile
import app.obdmain.ui.kit.BtnKind
import app.obdmain.ui.kit.ChooseSheet
import app.obdmain.ui.kit.ConfirmSheet
import app.obdmain.ui.kit.DkButton
import app.obdmain.ui.kit.DkIcons
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.Field
import app.obdmain.ui.kit.Page
import app.obdmain.ui.kit.Select
import java.time.Year
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        val decoded = withContext(Dispatchers.IO) { app.vins.decode(vin, Year.now().value) } ?: return@LaunchedEffect
        if (make.isBlank()) make = decoded.make.orEmpty()
        if (model.isBlank() && make.isNotBlank()) model = closest(models(app.models, make), decoded.model).orEmpty()
        if (year.isBlank()) year = decoded.year?.toString().orEmpty()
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
                            onBack()
                        }
                    },
                    enabled = loaded && name.isNotBlank() && !saving,
                    block = true,
                )
                if (id != null) DkButton(stringResource(R.string.delete_profile), { deleting = true }, kind = BtnKind.Danger, icon = DkIcons.Trash)
            }
        }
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

private enum class Choice { Make, Model, Year }

private const val VIN_LENGTH = 17
