package com.voxpass.app.core.model

import com.voxpass.app.core.util.DspParamBounds
import kotlinx.serialization.Serializable

@Serializable
enum class OverlayPillSize(val label: String, val diameterDp: Int) {
    SMALL("Small", 48),
    MEDIUM("Medium", 58),
    LARGE("Large", 68)
}

@Serializable
enum class OverlayGestureAction(val label: String) {
    TOGGLE_FILTER_BYPASS("Toggle Filter Bypass"),
    TOGGLE_MUTE("Toggle Mic Mute"),
    TOGGLE_NR("Toggle Noise Reduction"),
    OPEN_FULL_APP("Open Full App")
}

@Serializable
data class OverlayConfig(
    val pillSize: OverlayPillSize = OverlayPillSize.MEDIUM,
    val idleOpacity: Float = 0.35f,
    val autoFadeDelaySec: Int = 4,
    val snapToEdge: Boolean = true,
    val doubleTapAction: OverlayGestureAction = OverlayGestureAction.TOGGLE_FILTER_BYPASS,
    val autoStartWithEngine: Boolean = true,
    val autoShowForSelectedApps: Boolean = false,
    val triggerPackageNames: Set<String> = emptySet()
) {
    fun clamped(): OverlayConfig = copy(
        idleOpacity = DspParamBounds.clampOverlayOpacity(idleOpacity),
        autoFadeDelaySec = autoFadeDelaySec.coerceIn(1, 15)
    )
}
