package app.obdmain.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.obdmain.BuildConfig
import app.obdmain.R
import app.obdmain.ui.kit.ConfirmSheet
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.Page
import app.obdmain.ui.kit.ThemeMode
import app.obdmain.ui.kit.actionRow
import app.obdmain.ui.kit.linkRow
import app.obdmain.ui.kit.segRow
import app.obdmain.ui.kit.switchRow
import app.obdmain.ui.kit.valueRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: () -> Unit, onShared: () -> Unit) {
    val app = app()
    val history = app.history
    val toast = LocalToast.current
    val resources = LocalResources.current
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val theme by app.settings.theme.collectAsStateWithLifecycle()
    val sharing by app.sharing.enabled.collectAsStateWithLifecycle()
    var restoring by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    fun tell(message: Int, error: Boolean = false) = toast.show(resources.getString(message), error)
    val backup = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = history.backup()
                    withContext(Dispatchers.IO) { resolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
                }.fold({ tell(R.string.backup_saved) }, { tell(R.string.backup_failed, error = true) })
            }
        }
    }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { uri -> restoring = uri?.toString() }
    Page(stringResource(R.string.settings), onBack) {
        item {
            val label = stringResource(R.string.theme)
            Group(stringResource(R.string.appearance)) {
                segRow(
                    label,
                    listOf(
                        ThemeMode.Light to resources.getString(R.string.theme_light),
                        ThemeMode.System to resources.getString(R.string.theme_system),
                        ThemeMode.Dark to resources.getString(R.string.theme_dark),
                    ),
                    theme,
                    app.settings::theme,
                )
            }
        }
        if (app.sharing.available) {
            item {
                val share = stringResource(R.string.share_anonymous)
                val shareHint = stringResource(R.string.share_anonymous_hint)
                val shared = stringResource(R.string.shared_data)
                Group(stringResource(R.string.improve), hint = stringResource(R.string.improve_hint)) {
                    switchRow(share, sharing, { app.sharing.enable(it); if (!it) scope.launch { app.sharing.forget() } }, shareHint)
                    linkRow(shared, onClick = onShared)
                }
            }
        }
        item {
            Group(stringResource(R.string.your_data), hint = stringResource(R.string.your_data_hint)) {
                actionRow(resources.getString(R.string.back_up)) { backup.launch(BACKUP_NAME) }
                actionRow(resources.getString(R.string.restore)) { restore.launch(arrayOf("application/json")) }
                actionRow(resources.getString(R.string.delete_all), danger = true) { deleting = true }
            }
        }
        item {
            val version = stringResource(R.string.version)
            Group(stringResource(R.string.about)) {
                valueRow(version, BuildConfig.VERSION_NAME, mono = true)
            }
        }
    }
    restoring?.let { uri ->
        ConfirmSheet(
            stringResource(R.string.restore_title),
            stringResource(R.string.restore_warning),
            stringResource(R.string.restore),
            {
                scope.launch {
                    runCatching {
                        val json = withContext(Dispatchers.IO) { resolver.openInputStream(uri.toUri())!!.use { it.reader().readText() } }
                        history.restore(json)
                    }.fold({ tell(R.string.restore_done) }, { tell(R.string.restore_failed, error = true) })
                }
            },
            { restoring = null },
            danger = true,
        )
    }
    if (deleting) {
        ConfirmSheet(
            stringResource(R.string.delete_all_title),
            stringResource(R.string.delete_all_warning),
            stringResource(R.string.delete_forever),
            {
                scope.launch {
                    app.forget()
                    tell(R.string.delete_all_done)
                }
            },
            { deleting = false },
            danger = true,
        )
    }
}

private const val BACKUP_NAME = "obdmain-backup.json"
