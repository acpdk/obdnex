package app.obdmain.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.obdmain.ObdApplication
import app.obdmain.connection.Connection
import app.obdmain.core.Scanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data object Failed : Load<Nothing>
}

class ReadViewModel<T>(private val connection: Connection, private val read: suspend Scanner.() -> T) : ViewModel() {

    private val _state = MutableStateFlow<Load<T>>(Load.Loading)
    val state = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = Load.Loading
            _state.value = connection.read(read)?.let { Load.Ready(it) } ?: Load.Failed
        }
    }

    fun act(action: suspend Scanner.() -> Unit) {
        viewModelScope.launch {
            _state.value = Load.Loading
            if (connection.read(action) == null) _state.value = Load.Failed else refresh()
        }
    }
}

@Composable
fun app() = LocalContext.current.applicationContext as ObdApplication

@Composable
fun <T> readViewModel(read: suspend Scanner.() -> T): ReadViewModel<T> {
    val connection = app().connection
    return viewModel { ReadViewModel(connection, read) }
}

data class Report<T>(val scan: T, val titles: Map<String, String>)
