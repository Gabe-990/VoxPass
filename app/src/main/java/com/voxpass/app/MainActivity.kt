package com.voxpass.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.ui.navigation.VoxPassNavHost
import com.voxpass.app.ui.theme.VoxPassTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var engineManager: VoxPassEngineManager

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            engineManager.emitMessage("Microphone permission granted.")
        } else {
            engineManager.emitMessage("Microphone permission is required for real-time passthrough.")
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission state refreshes on resume */ }

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) engineManager.refreshDevicesAndRoot()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val settings by engineManager.engineSettings.collectAsStateWithLifecycle()
            VoxPassTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                reducedMotion = settings.reducedMotion
            ) {
                VoxPassNavHost(
                    engineManager = engineManager,
                    onRequestMicPermission = {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestNotifPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRequestBluetoothPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        engineManager.refreshDevicesAndRoot()
    }
}
