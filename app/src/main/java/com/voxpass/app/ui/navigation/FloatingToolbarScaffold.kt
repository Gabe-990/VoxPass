package com.voxpass.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable

@Serializable data object StudioRoute
@Serializable data object FilterTunerRoute
@Serializable data object OverlayCustomizerRoute
@Serializable data object SettingsDiagnosticsRoute

enum class VoxPassDestination(
    val route: Any,
    val label: String,
    val icon: ImageVector
) {
    STUDIO(StudioRoute, "Studio", Icons.Rounded.Mic),
    TUNER(FilterTunerRoute, "Tuner", Icons.Rounded.Tune),
    OVERLAY(OverlayCustomizerRoute, "Overlay", Icons.Rounded.Layers),
    SETTINGS(SettingsDiagnosticsRoute, "Settings", Icons.Rounded.Settings)
}

@Composable
fun FloatingToolbarScaffold(
    currentDestination: VoxPassDestination,
    engineRunning: Boolean,
    snackbarHostState: SnackbarHostState,
    onNavigate: (VoxPassDestination) -> Unit,
    onToggleEngine: () -> Unit,
    content: @Composable (paddingBottomDp: Int) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 96.dp)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            content(108)

            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(
                        onClick = onToggleEngine,
                        containerColor = if (engineRunning) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (engineRunning) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = if (engineRunning) "Stop audio engine" else "Start audio engine"
                        )
                    }
                },
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                    toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
            ) {
                VoxPassDestination.entries.forEach { dest ->
                    val selected = dest == currentDestination
                    IconButton(
                        onClick = { onNavigate(dest) },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                androidx.compose.ui.graphics.Color.Transparent
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    ) {
                        Icon(dest.icon, contentDescription = dest.label)
                    }
                }
            }
        }
    }
}
