package com.voxpass.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.ui.overlay.FloatingOverlayRoot
import com.voxpass.app.ui.theme.VoxPassTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Hosts the Material 3 Expressive floating overlay inside `WindowManager` using
 * a dedicated LifecycleOwner, ViewModelStoreOwner, and SavedStateRegistryOwner.
 */
class OverlayWindowController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val engineManager: VoxPassEngineManager,
    private val presetRepository: PresetRepository,
    private val onOpenFullApp: () -> Unit,
    private val onDismissOverlay: () -> Unit
) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var overlayView: ComposeView? = null
    private var dismissView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var snapJob: Job? = null
    private var lifecycleReady = false
    private var isShowing = false
    private var lastCollapsedX = 0
    private var lastCollapsedY = 260

    private fun screenWidthPx(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.width()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getMetrics(dm)
            dm.widthPixels
        }
    }

    private fun screenHeightPx(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getMetrics(dm)
            dm.heightPixels
        }
    }

    private fun ensureLifecycle() {
        if (!lifecycleReady) {
            savedStateController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            lifecycleReady = true
        }
    }

    @SuppressLint("RtlHardcoded")
    fun show() {
        if (isShowing) return
        ensureLifecycle()

        val density = context.resources.displayMetrics.density
        val defaultMargin = (12 * density).roundToInt()
        if (lastCollapsedX == 0) {
            lastCollapsedX = screenWidthPx() - (72 * density).roundToInt() - defaultMargin
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = lastCollapsedX
            y = lastCollapsedY
        }
        layoutParams = lp

        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@OverlayWindowController)
            setViewTreeViewModelStoreOwner(this@OverlayWindowController)
            setViewTreeSavedStateRegistryOwner(this@OverlayWindowController)
            setContent {
                val settings by engineManager.engineSettings.collectAsState()
                val dsp by engineManager.dspConfig.collectAsState()
                val overlayCfg by engineManager.overlayConfig.collectAsState()
                val telemetry by engineManager.telemetry.collectAsState()
                val waveform by engineManager.waveformSamples.collectAsState()
                val activePresetId by engineManager.activePresetId.collectAsState()
                val presets by presetRepository.allPresets.collectAsState(initial = emptyList())

                VoxPassTheme(
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColor,
                    reducedMotion = settings.reducedMotion
                ) {
                    FloatingOverlayRoot(
                        dsp = dsp,
                        presets = presets,
                        activePresetId = activePresetId,
                        telemetry = telemetry,
                        waveform = waveform,
                        overlayConfig = overlayCfg,
                        routingMode = settings.routingMode,
                        onDragDelta = { dx, dy -> handleDrag(dx, dy) },
                        onDragStart = { showDismissZone() },
                        onDragEnd = { inDismiss -> handleDragEnd(inDismiss) },
                        onExpandedChange = { expanded -> updateExpandedLayout(expanded) },
                        onToggleFilter = { engineManager.toggleFilterBypass() },
                        onToggleNr = { engineManager.toggleNoiseReduction() },
                        onToggleMute = { engineManager.toggleMute() },
                        onToggleMonitor = { engineManager.toggleMonitorMode() },
                        onSelectPreset = { engineManager.applyPreset(it) },
                        onUpdateDsp = { engineManager.updateDsp(it) },
                        onOpenFullApp = onOpenFullApp
                    )
                }
            }
        }

        overlayView = view
        runCatching {
            windowManager.addView(view, lp)
            isShowing = true
        }.onFailure {
            overlayView = null
            layoutParams = null
        }
    }

    private fun handleDrag(dx: Float, dy: Float) {
        val lp = layoutParams ?: return
        val view = overlayView ?: return
        snapJob?.cancel()
        val maxX = (screenWidthPx() - view.width).coerceAtLeast(0)
        val maxY = (screenHeightPx() - view.height).coerceAtLeast(0)
        lp.x = (lp.x + dx.roundToInt()).coerceIn(0, maxX)
        lp.y = (lp.y + dy.roundToInt()).coerceIn(0, maxY)
        lastCollapsedX = lp.x
        lastCollapsedY = lp.y
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    private fun handleDragEnd(isDroppedInDismissZone: Boolean) {
        hideDismissZone()
        val view = overlayView ?: return
        val lp = layoutParams ?: return

        val nearBottom = (lp.y + view.height) > (screenHeightPx() * 0.84f).roundToInt()
        if (isDroppedInDismissZone || nearBottom) {
            onDismissOverlay()
            return
        }

        if (!engineManager.overlayConfig.value.snapToEdge) return

        val density = context.resources.displayMetrics.density
        val edgePad = (10 * density).roundToInt()
        val w = screenWidthPx()
        val center = lp.x + view.width / 2
        val targetX = if (center < w / 2) edgePad else (w - view.width - edgePad).coerceAtLeast(edgePad)

        snapJob?.cancel()
        snapJob = scope.launch {
            val anim = Animatable(lp.x.toFloat())
            anim.animateTo(
                targetValue = targetX.toFloat(),
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            ) {
                val curView = overlayView ?: return@animateTo
                val curLp = layoutParams ?: return@animateTo
                curLp.x = value.roundToInt()
                lastCollapsedX = curLp.x
                runCatching { windowManager.updateViewLayout(curView, curLp) }
            }
        }
    }

    private fun updateExpandedLayout(expanded: Boolean) {
        val lp = layoutParams ?: return
        val view = overlayView ?: return
        val density = context.resources.displayMetrics.density
        if (expanded) {
            lp.x = (12 * density).roundToInt()
            lp.width = (screenWidthPx() - (24 * density).roundToInt()).coerceAtMost((390 * density).roundToInt())
            lp.y = lp.y.coerceIn((48 * density).roundToInt(), (screenHeightPx() * 0.45f).roundToInt())
        } else {
            lp.width = WindowManager.LayoutParams.WRAP_CONTENT
            lp.x = lastCollapsedX
            lp.y = lastCollapsedY
        }
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    private fun showDismissZone() {
        if (dismissView != null) return
        val density = context.resources.displayMetrics.density
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (36 * density).roundToInt()
        }

        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@OverlayWindowController)
            setViewTreeViewModelStoreOwner(this@OverlayWindowController)
            setViewTreeSavedStateRegistryOwner(this@OverlayWindowController)
            setContent {
                VoxPassTheme {
                    DismissZoneChip()
                }
            }
        }
        dismissView = view
        runCatching { windowManager.addView(view, lp) }
    }

    private fun hideDismissZone() {
        dismissView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        dismissView = null
    }

    fun hide() {
        snapJob?.cancel()
        hideDismissZone()
        overlayView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        overlayView = null
        layoutParams = null
        isShowing = false
    }

    fun destroy() {
        hide()
        if (lifecycleReady) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            viewModelStore.clear()
            lifecycleReady = false
        }
    }
}

@Composable
private fun DismissZoneChip() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Close, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Drop here to hide overlay", style = MaterialTheme.typography.labelLarge)
        }
    }
}
