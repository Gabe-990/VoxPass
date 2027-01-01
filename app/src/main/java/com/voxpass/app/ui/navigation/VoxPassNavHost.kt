package com.voxpass.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.ui.screens.overlayconfig.OverlayCustomizerScreen
import com.voxpass.app.ui.screens.overlayconfig.OverlayCustomizerViewModel
import com.voxpass.app.ui.screens.settings.SettingsDiagnosticsScreen
import com.voxpass.app.ui.screens.settings.SettingsDiagnosticsViewModel
import com.voxpass.app.ui.screens.studio.StudioScreen
import com.voxpass.app.ui.screens.studio.StudioViewModel
import com.voxpass.app.ui.screens.tuner.FilterTunerScreen
import com.voxpass.app.ui.screens.tuner.FilterTunerViewModel

@Composable
fun VoxPassNavHost(
    engineManager: VoxPassEngineManager,
    onRequestMicPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentDest by remember { mutableStateOf(VoxPassDestination.STUDIO) }
    val engineRunning by engineManager.engineRunning.collectAsStateWithLifecycle()

    LaunchedEffect(engineManager) {
        engineManager.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    FloatingToolbarScaffold(
        currentDestination = currentDest,
        engineRunning = engineRunning,
        snackbarHostState = snackbarHostState,
        onNavigate = { dest ->
            currentDest = dest
            navController.navigate(dest.route) {
                popUpTo(StudioRoute) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
        onToggleEngine = {
            if (engineRunning) {
                engineManager.requestStopService()
            } else {
                val started = engineManager.requestStartServiceAndEngine()
                if (!started) onRequestMicPermission()
            }
        }
    ) { bottomClearanceDp ->
        NavHost(
            navController = navController,
            startDestination = StudioRoute,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() }
        ) {
            composable<StudioRoute> {
                val vm: StudioViewModel = hiltViewModel()
                StudioScreen(
                    viewModel = vm,
                    bottomClearanceDp = bottomClearanceDp,
                    onRequestMicPermission = onRequestMicPermission
                )
            }
            composable<FilterTunerRoute> {
                val vm: FilterTunerViewModel = hiltViewModel()
                FilterTunerScreen(
                    viewModel = vm,
                    bottomClearanceDp = bottomClearanceDp
                )
            }
            composable<OverlayCustomizerRoute> {
                val vm: OverlayCustomizerViewModel = hiltViewModel()
                OverlayCustomizerScreen(
                    viewModel = vm,
                    bottomClearanceDp = bottomClearanceDp
                )
            }
            composable<SettingsDiagnosticsRoute> {
                val vm: SettingsDiagnosticsViewModel = hiltViewModel()
                SettingsDiagnosticsScreen(
                    viewModel = vm,
                    bottomClearanceDp = bottomClearanceDp,
                    onRequestMicPermission = onRequestMicPermission,
                    onRequestNotifPermission = onRequestNotifPermission,
                    onRequestBluetoothPermission = onRequestBluetoothPermission
                )
            }
        }
    }
}
