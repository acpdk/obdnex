package com.acpdk.obdnex

import android.content.Context
import androidx.core.content.edit
import com.acpdk.obdnex.core.Units
import com.acpdk.obdnex.ui.kit.ThemeMode
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettings(context: Context) {

    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _theme = MutableStateFlow(preferences.getString(THEME, null)?.let(ThemeMode::valueOf) ?: ThemeMode.System)

    val theme = _theme.asStateFlow()
    private val _units = MutableStateFlow(
        preferences.getString(UNITS, null)?.let { runCatching { Json.decodeFromString(Units.serializer(), it) }.getOrNull() }
            ?: Units.forCountry(Locale.getDefault().country),
    )
    val units = _units.asStateFlow()

    fun units(units: Units) {
        _units.value = units
        preferences.edit { putString(UNITS, Json.encodeToString(Units.serializer(), units)) }
    }

    private val _awake = MutableStateFlow(preferences.getBoolean(AWAKE, true))

    /** Whether the screen stays on while the app shows and is connected to the car. */
    val awake = _awake.asStateFlow()

    fun awake(on: Boolean) {
        _awake.value = on
        preferences.edit { putBoolean(AWAKE, on) }
    }

    fun theme(mode: ThemeMode) {
        _theme.value = mode
        preferences.edit { putString(THEME, mode.name) }
    }

    private companion object {
        const val THEME = "theme"
        const val UNITS = "units"
        const val AWAKE = "awake"
    }
}
