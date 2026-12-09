package dev.daveenguyen.orbit

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionCreateSuccess
import androidx.xr.runtime.math.IntSize2d
import androidx.xr.runtime.math.FloatSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.MovableComponent
import androidx.xr.scenecore.PanelEntity
import androidx.xr.scenecore.SpatialCapability
import androidx.xr.scenecore.scene
import java.util.function.Consumer
import kotlinx.coroutines.launch

internal class SpatialWorkspace(
    private val activity: ComponentActivity,
    private val companion: View,
    private val onMode: (Boolean, String) -> Unit,
) {
    private var session: Session? = null
    private var panel: PanelEntity? = null
    private var starting = false
    private var closed = false
    private val listener = Consumer<Set<SpatialCapability>> { capabilities ->
        if (SpatialCapability.SPATIAL_UI in capabilities) showPanels() else hidePanels()
    }

    fun enter() {
        if (starting || closed) return
        session?.let { it.scene.requestFullSpace(); return }
        if (!activity.packageManager.hasSystemFeature("android.software.xr.api.spatial")) {
            onMode(false, "Spatial mode needs Android XR. The workspace still works in this window.")
            return
        }
        starting = true
        activity.lifecycleScope.launch {
            try {
                val result = Session.create(context = activity)
                if (closed) return@launch
                if (result is SessionCreateSuccess) {
                    session = result.session
                    result.session.scene.addSpatialCapabilitiesChangedListener(listener)
                    result.session.scene.requestFullSpace()
                    if (SpatialCapability.SPATIAL_UI in result.session.scene.spatialCapabilities) showPanels()
                } else {
                    onMode(false, "XR could not start (${result.javaClass.simpleName}). Single-window mode is available.")
                }
            } catch (_: Exception) {
                onMode(false, "XR is unavailable. Keep using the workspace in this window.")
            } finally {
                starting = false
            }
        }
    }

    fun home() { session?.scene?.requestHomeSpace() }

    fun reset() {
        session?.scene?.mainPanelEntity?.setPose(Pose(Vector3(-0.5f, 0f, -1.5f)))
        panel?.setPose(Pose(Vector3(0.65f, 0f, -1.5f)))
    }

    private fun showPanels() {
        val xr = session ?: return
        if (closed || panel != null) return
        (companion.parent as? ViewGroup)?.removeView(companion)
        try {
            panel = PanelEntity.create(
                session = xr,
                view = companion,
                pixelDimensions = IntSize2d(1200, 1000),
                name = "Preview and reference",
                pose = Pose(Vector3(0.65f, 0f, -1.5f)),
                parent = xr.scene.activitySpace,
            ).also {
                it.size = FloatSize2d(1f, 0.83f)
                it.addComponent(MovableComponent.createSystemMovable(xr))
            }
            xr.scene.mainPanelEntity.sizeInPixels = IntSize2d(1400, 1100)
            xr.scene.mainPanelEntity.size = FloatSize2d(1.1f, 0.86f)
            reset()
            onMode(true, "Spatial workspace ready. Use the panel handles to move the preview.")
        } catch (_: Exception) {
            panel?.dispose()
            panel = null
            onMode(false, "Could not create the companion panel. Single-window mode is available.")
        }
    }

    private fun hidePanels() {
        panel?.dispose()
        panel = null
        onMode(false, "Single-window mode. Tap Spatial to open the companion panel.")
    }

    fun close() {
        closed = true
        session?.scene?.removeSpatialCapabilitiesChangedListener(listener)
        panel?.dispose()
        panel = null
        session = null
    }
}
