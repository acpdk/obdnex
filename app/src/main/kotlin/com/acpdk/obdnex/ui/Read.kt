package com.acpdk.obdnex.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.acpdk.obdnex.ObdApplication
import com.acpdk.obdnex.connection.Connection
import com.acpdk.obdnex.core.ClearReply
import com.acpdk.obdnex.core.Module
import com.acpdk.obdnex.core.OnProgress
import com.acpdk.obdnex.core.Progress
import com.acpdk.obdnex.core.Scanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data object Failed : Load<Nothing>
}

class ReadViewModel<T>(private val connection: Connection, private val read: suspend Scanner.(OnProgress) -> T) : ViewModel() {

    private val _state = MutableStateFlow<Load<T>>(Load.Loading)
    val state = _state.asStateFlow()
    private val _progress = MutableStateFlow<Progress?>(null)
    val progress = _progress.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _progress.value = null
            _state.value = Load.Loading
            _state.value = connection.read { read { _progress.value = it } }?.let { Load.Ready(it) } ?: Load.Failed
        }
    }

    private val _cleared = MutableStateFlow<List<ClearReply>?>(null)
    val cleared = _cleared.asStateFlow()

    fun clear(modules: List<Module>) {
        viewModelScope.launch {
            _progress.value = null
            _state.value = Load.Loading
            val replies = connection.read { clearCodes(modules) }
            if (replies == null) {
                _state.value = Load.Failed
                return@launch
            }
            _cleared.value = replies
            refresh()
        }
    }

    fun dismissCleared() {
        _cleared.value = null
    }
}

@Composable
fun app() = LocalContext.current.applicationContext as ObdApplication

@Composable
fun <T> readViewModel(read: suspend Scanner.(OnProgress) -> T): ReadViewModel<T> {
    val connection = app().connection
    return viewModel { ReadViewModel(connection, read) }
}

data class Report<T>(val scan: T, val titles: Map<String, String>)
