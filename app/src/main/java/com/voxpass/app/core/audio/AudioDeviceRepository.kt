package com.voxpass.app.core.audio

import android.content.Context
import android.media.AudioDeviceInfo as PlatformAudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.voxpass.app.core.model.AudioDeviceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioDeviceRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun listInputDevices(): List<AudioDeviceInfo> {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS).orEmpty()
        val auto = AudioDeviceInfo(id = 0, name = "System Default Mic", typeLabel = "Auto", isInput = true)
        return listOf(auto) + devices.map { dev ->
            AudioDeviceInfo(
                id = dev.id,
                name = dev.productName?.toString()?.ifBlank { typeLabel(dev.type) } ?: typeLabel(dev.type),
                typeLabel = typeLabel(dev.type),
                isInput = true,
                isBluetooth = dev.type == PlatformAudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == PlatformAudioDeviceInfo.TYPE_BLE_HEADSET
            )
        }.distinctBy { it.id }
    }

    fun listOutputDevices(): List<AudioDeviceInfo> {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        val auto = AudioDeviceInfo(id = 0, name = "System Default Output", typeLabel = "Auto", isInput = false)
        return listOf(auto) + devices.map { dev ->
            AudioDeviceInfo(
                id = dev.id,
                name = dev.productName?.toString()?.ifBlank { typeLabel(dev.type) } ?: typeLabel(dev.type),
                typeLabel = typeLabel(dev.type),
                isInput = false,
                isBuiltInSpeaker = dev.type == PlatformAudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                    dev.type == PlatformAudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                isBluetooth = dev.type == PlatformAudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    dev.type == PlatformAudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == PlatformAudioDeviceInfo.TYPE_BLE_HEADSET ||
                    dev.type == PlatformAudioDeviceInfo.TYPE_BLE_SPEAKER
            )
        }.distinctBy { it.id }
    }

    fun isHeadsetConnected(): Boolean {
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        return outputs.any {
            it.type == PlatformAudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == PlatformAudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == PlatformAudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == PlatformAudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == PlatformAudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == PlatformAudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == PlatformAudioDeviceInfo.TYPE_BLE_HEADSET
        }
    }

    @Suppress("DEPRECATION")
    fun activateBluetoothScoIfNeeded(inputDeviceId: Int, outputDeviceId: Int) {
        val am = audioManager ?: return
        val btSelected = (listInputDevices() + listOutputDevices()).any {
            (it.id == inputDeviceId || it.id == outputDeviceId) && it.isBluetooth && it.id > 0
        }
        if (!btSelected) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                am.stopBluetoothSco()
                am.isBluetoothScoOn = false
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val target = am.availableCommunicationDevices.firstOrNull {
                it.id == outputDeviceId || it.id == inputDeviceId
            } ?: am.availableCommunicationDevices.firstOrNull {
                it.type == PlatformAudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == PlatformAudioDeviceInfo.TYPE_BLE_HEADSET
            }
            if (target != null) am.setCommunicationDevice(target)
        } else {
            am.startBluetoothSco()
            am.isBluetoothScoOn = true
        }
    }

    private fun typeLabel(type: Int): String = when (type) {
        PlatformAudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Mic"
        PlatformAudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        PlatformAudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        PlatformAudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset / TRRS"
        PlatformAudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        PlatformAudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        PlatformAudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        PlatformAudioDeviceInfo.TYPE_USB_DEVICE,
        PlatformAudioDeviceInfo.TYPE_USB_HEADSET,
        PlatformAudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB-C Audio"
        PlatformAudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE Headset"
        PlatformAudioDeviceInfo.TYPE_BLE_SPEAKER -> "BLE Speaker"
        else -> "Audio Device"
    }
}
