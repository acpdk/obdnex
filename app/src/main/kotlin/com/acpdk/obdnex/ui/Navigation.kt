package com.acpdk.obdnex.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.acpdk.obdnex.core.DriveTestKind
import com.acpdk.obdnex.drive.DriveTestScreen
import com.acpdk.obdnex.drive.DriveTestsScreen
import com.acpdk.obdnex.R
import com.acpdk.obdnex.live.LiveScreen
import com.acpdk.obdnex.live.RecordingScreen
import com.acpdk.obdnex.live.RecordingsScreen
import com.acpdk.obdnex.live.Saved
import com.acpdk.obdnex.ui.kit.DkMotion
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.ToastHost
import com.acpdk.obdnex.ui.kit.ToastState
import com.acpdk.obdnex.ui.kit.rememberToastState
import kotlinx.serialization.Serializable

@Serializable
data object Home : NavKey

@Serializable
data object QuickScanRoute : NavKey

@Serializable
data object FullScanRoute : NavKey

@Serializable
data object FreezeFrameRoute : NavKey

@Serializable
data object LiveRoute : NavKey

@Serializable
data object DriveTestsRoute : NavKey

@Serializable
data class DriveTestRoute(val kind: DriveTestKind) : NavKey

@Serializable
data object VehicleInfoRoute : NavKey

@Serializable
data object CodeLookupRoute : NavKey

@Serializable
data class FaultRoute(val code: String) : NavKey

@Serializable
data object ProfilesRoute : NavKey

@Serializable
data class ProfileEditRoute(val id: Long?) : NavKey

@Serializable
data object HistoryRoute : NavKey

@Serializable
data class SessionRoute(val id: Long) : NavKey

@Serializable
data class RecordingRoute(val id: Long) : NavKey

@Serializable
data object RecordingsRoute : NavKey

@Serializable
data class CompareRoute(val id: Long) : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object SharedDataRoute : NavKey

@Serializable
data object AboutRoute : NavKey

@Serializable
data object SupportersRoute : NavKey

val LocalToast = staticCompositionLocalOf<ToastState> { error("Toast host is missing") }

val LocalNavigate = staticCompositionLocalOf<(NavKey) -> Unit> { error("Navigation is missing") }

@Composable
fun App() {
    val backStack = rememberNavBackStack(Home)
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    fun close(key: NavKey): () -> Unit = { if (backStack.size > 1 && backStack.lastOrNull() == key) backStack.removeLastOrNull() }
    val openCode: (String) -> Unit = { backStack.add(FaultRoute(it)) }
    val toast = rememberToastState()
    val recorder = app().recorder
    val resources = LocalResources.current
    LaunchedEffect(recorder) {
        recorder.saved.collect { saved ->
            when (saved) {
                is Saved.Done -> toast.show(resources.getString(R.string.recording_saved), action = resources.getString(R.string.view)) { backStack.add(RecordingRoute(saved.id)) }
                Saved.Failed -> toast.show(resources.getString(R.string.recording_failed), error = true)
            }
        }
    }
    val shift = with(LocalDensity.current) { SHIFT.dp.roundToPx() }
    val push = ContentTransform(
        slideInHorizontally(tween(DkMotion.SLOW, easing = DkMotion.easeOut)) { shift } + fadeIn(tween(DkMotion.SLOW, easing = DkMotion.easeOut)),
        fadeOut(tween(DkMotion.BASE, easing = DkMotion.easeIn)),
    )
    val pop = fadeIn(tween(DkMotion.SLOW, easing = DkMotion.easeOut)) togetherWith
        (slideOutHorizontally(tween(DkMotion.BASE, easing = DkMotion.easeIn)) { shift } + fadeOut(tween(DkMotion.BASE, easing = DkMotion.easeIn)))
    CompositionLocalProvider(LocalToast provides toast, LocalNavigate provides { key: NavKey -> backStack.add(key) }) {
        Box(Modifier.fillMaxSize().background(DkTheme.colors.bg)) {
            NavDisplay(
                backStack = backStack,
                onBack = back,
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                transitionSpec = { push },
                popTransitionSpec = { pop },
                predictivePopTransitionSpec = { pop },
                entryProvider = entryProvider {
                    entry<Home> { HomeScreen(onOpen = { backStack.add(it) }) }
                    entry<QuickScanRoute> { key -> QuickScanScreen(close(key), openCode) }
                    entry<FullScanRoute> { key -> FullScanScreen(close(key), openCode) }
                    entry<FreezeFrameRoute> { key -> FreezeFrameScreen(close(key), openCode) }
                    entry<LiveRoute> { key -> LiveScreen(close(key)) }
                    entry<DriveTestsRoute> { key -> DriveTestsScreen(close(key)) { kind -> backStack.add(DriveTestRoute(kind)) } }
                    entry<DriveTestRoute> { key -> DriveTestScreen(key.kind, close(key)) }
                    entry<VehicleInfoRoute> { key -> VehicleInfoScreen(close(key)) }
                    entry<CodeLookupRoute> { key -> CodeLookupScreen(close(key), openCode) }
                    entry<FaultRoute> { key -> FaultScreen(key.code, close(key), openCode) }
                    entry<ProfilesRoute> { key -> ProfilesScreen(close(key)) { id -> backStack.add(ProfileEditRoute(id)) } }
                    entry<ProfileEditRoute> { key -> ProfileEditScreen(key.id, close(key)) }
                    entry<HistoryRoute> { key -> HistoryScreen(close(key)) { id -> backStack.add(SessionRoute(id)) } }
                    entry<SessionRoute> { key -> SessionScreen(key.id, close(key), openCode) { id -> backStack.add(CompareRoute(id)) } }
                    entry<RecordingRoute> { key -> RecordingScreen(key.id, close(key)) }
                    entry<RecordingsRoute> { key -> RecordingsScreen(close(key)) { id -> backStack.add(RecordingRoute(id)) } }
                    entry<CompareRoute> { key -> CompareScreen(key.id, close(key), openCode) }
                    entry<SettingsRoute> { key -> SettingsScreen(close(key), { backStack.add(SharedDataRoute) }) { backStack.add(AboutRoute) } }
                    entry<AboutRoute> { key -> AboutScreen(close(key), { backStack.add(SharedDataRoute) }) { backStack.add(SupportersRoute) } }
                    entry<SupportersRoute> { key -> SupportersScreen(close(key)) }
                    entry<SharedDataRoute> { key -> SharedDataScreen(close(key)) }
                },
            )
            ToastHost(toast, Modifier.align(Alignment.BottomStart).navigationBarsPadding())
        }
    }
}

private const val SHIFT = 24
