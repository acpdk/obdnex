package app.obdmain

import android.content.Context
import androidx.core.content.edit
import app.obdmain.ui.kit.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettings(context: Context) {

    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _theme = MutableStateFlow(preferences.getString(THEME, null)?.let(ThemeMode::valueOf) ?: ThemeMode.System)

    val theme = _theme.asStateFlow()

    fun theme(mode: ThemeMode) {
        _theme.value = mode
        preferences.edit { putString(THEME, mode.name) }
    }

    private companion object {
        const val THEME = "theme"
    }
}
