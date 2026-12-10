package expo.modules.t3nativecontrols

import android.content.Context
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionCreateSuccess
import androidx.xr.runtime.math.FloatSize2d
import androidx.xr.runtime.math.IntSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.MovableComponent
import androidx.xr.scenecore.PanelEntity
import androidx.xr.scenecore.SpatialCapability
import androidx.xr.scenecore.scene
import com.facebook.react.bridge.ReactContext
import com.facebook.react.uimanager.JSTouchDispatcher
import com.facebook.react.uimanager.RootView
import com.facebook.react.uimanager.UIManagerHelper
import com.facebook.react.views.view.ReactViewGroup
import expo.modules.kotlin.AppContext
import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.views.ExpoView
import expo.modules.kotlin.viewevent.EventDispatcher
import java.util.function.Consumer
import kotlinx.coroutines.launch

class T3XrWorkspaceModule : Module() {
  private var session: Session? = null
  private var active = false
  private var starting = false
  private val listener = Consumer<Set<SpatialCapability>> {
    active = SpatialCapability.SPATIAL_UI in it
    if (active) {
      session?.scene?.mainPanelEntity?.apply {
        sizeInPixels = IntSize2d(1600, 1200)
        size = FloatSize2d(1.1f, 0.825f)
        setPose(Pose(Vector3(0f, 0f, -1.5f)))
      }
    }
    sendEvent("onMode", mapOf("active" to active))
  }

  override fun definition() = ModuleDefinition {
    Name("T3XrWorkspace")
    Events("onMode")
    Constant("supported") {
      appContext.reactContext?.packageManager?.hasSystemFeature("android.software.xr.api.spatial") == true
    }
    Function("isActive") { active }
    AsyncFunction("enter") {
      val activity = appContext.currentActivity as? ComponentActivity
        ?: error("The Android activity is not ready.")
      if (session != null) session?.scene?.requestFullSpace()
      else if (!starting) {
        starting = true
        activity.lifecycleScope.launch {
          try {
            val result = Session.create(context = activity)
            if (result is SessionCreateSuccess) {
              session = result.session
              T3XrPanelView.session = result.session
              result.session.scene.addSpatialCapabilitiesChangedListener(listener)
              result.session.scene.requestFullSpace()
              listener.accept(result.session.scene.spatialCapabilities)
            } else sendEvent("onMode", mapOf("active" to false, "error" to "XR could not start. Keep using the regular layout."))
          } catch (_: Exception) {
            sendEvent("onMode", mapOf("active" to false, "error" to "XR is unavailable on this device."))
          } finally { starting = false }
        }
      }
    }.runOnQueue(Queues.MAIN)
    AsyncFunction("exit") { session?.scene?.requestHomeSpace() }.runOnQueue(Queues.MAIN)
    OnDestroy {
      session?.scene?.removeSpatialCapabilitiesChangedListener(listener)
      T3XrPanelView.session = null
      session = null
    }
    View(T3XrPanelView::class) {
      Events("onPanelError")
      Prop("side") { view: T3XrPanelView, side: Float -> view.side = side }
    }
  }
}

// Like React Native's modal host, React owns the children and their Yoga geometry while a
// different Android window hosts them. The root dispatches touch events into the same JS surface.
class T3XrPanelView(context: Context, appContext: AppContext) : ExpoView(context, appContext) {
  companion object { var session: Session? = null }
  private var content: XrReactRoot? = XrReactRoot(context)
  private var panel: PanelEntity? = null
  var side = 1f
  private val onPanelError by EventDispatcher()

  override fun setId(id: Int) { super.setId(id); content?.id = id }
  override fun addView(child: View?, index: Int) { content?.addView(child, index) }
  override fun getChildCount(): Int = content?.childCount ?: 0
  override fun getChildAt(index: Int): View? = content?.getChildAt(index)
  override fun removeView(child: View?) { content?.removeView(child) }
  override fun removeViewAt(index: Int) { content?.removeViewAt(index) }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    post { showPanel() }
  }
  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    showPanel()
  }
  private fun showPanel() {
    val xr = session ?: return
    val root = content ?: return
    if (!isAttachedToWindow || width <= 0 || height <= 0) return
    try {
    if (panel == null) {
      panel = PanelEntity.create(xr, root, IntSize2d(width, height), "Thread inspector",
        Pose(Vector3(1.15f * side, 0f, -1.5f)), xr.scene.activitySpace).also {
        it.size = FloatSize2d(1f, height.toFloat() / width)
        it.addComponent(MovableComponent.createSystemMovable(xr))
      }
    } else {
      panel?.sizeInPixels = IntSize2d(width, height)
      panel?.parent = xr.scene.activitySpace
      panel?.setEnabled(true)
    }
    } catch (_: Exception) {
      onPanelError(mapOf("failed" to true))
    }
  }
  override fun onDetachedFromWindow() {
    panel?.parent = null
    panel?.setEnabled(false)
    super.onDetachedFromWindow()
  }
}

private class XrReactRoot(context: Context) : ReactViewGroup(context), RootView {
  private val touch = JSTouchDispatcher(this)
  private val reactContext get() = context as ReactContext
  private val dispatcher get() = UIManagerHelper.getEventDispatcherForReactTag(reactContext, id)
  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    dispatcher?.let { touch.handleTouchEvent(event, it, reactContext) }
    return super.onInterceptTouchEvent(event)
  }
  override fun onTouchEvent(event: MotionEvent): Boolean {
    dispatcher?.let { touch.handleTouchEvent(event, it, reactContext) }
    super.onTouchEvent(event)
    return true
  }
  override fun onChildStartedNativeGesture(childView: View?, ev: MotionEvent) {
    dispatcher?.let { touch.onChildStartedNativeGesture(ev, it) }
  }
  override fun onChildEndedNativeGesture(childView: View, ev: MotionEvent) {
    dispatcher?.let { touch.onChildEndedNativeGesture(ev, it) }
  }
  override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit
  override fun handleException(t: Throwable) { reactContext.handleException(RuntimeException(t)) }
}
