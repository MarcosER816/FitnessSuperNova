package com.fitnesssupernova.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.fitnesssupernova.data.MuscleGroup

object Body3DConfig {
    /** false in JVM tests, where there is no OpenGL */
    @Volatile var enabled = true
}

@SuppressLint("ViewConstructor")
class BodySurface(context: Context) : GLSurfaceView(context) {
    val renderer = BodyRenderer(context.applicationContext)
    var onTap: (String?) -> Unit = {}
    var pickFilter: (com.fitnesssupernova.data.Muscle) -> Boolean = { true }
    var lastFocus: MuscleGroup? = null
    var focusInit = false

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            renderer.rotate(dx, dy); requestRender(); return true
        }
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val id = renderer.pick(e.x, e.y, pickFilter)
            if (id != null) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onTap(id)
            requestRender()
            return true
        }
    })
    private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            renderer.zoom(d.scaleFactor); requestRender(); return true
        }
    })

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        renderer.view = this
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        scaler.onTouchEvent(event)
        if (!scaler.isInProgress) gestures.onTouchEvent(event)
        return true
    }
}

/**
 * The interactive 3D anatomy model. Drag to rotate, pinch to zoom, tap to pick a muscle.
 * When [props.focusGroup] changes the camera flies to that group.
 */
@Composable
fun Body3D(
    props: BodyProps,
    modifier: Modifier = Modifier,
    pickFilter: (com.fitnesssupernova.data.Muscle) -> Boolean = { true },
    /** camera angle around the body on first show (0 = front, 0.6 ≈ three-quarter view) */
    initialYaw: Float = 0f,
    onTap: (String?) -> Unit = {},
) {
    if (!Body3DConfig.enabled) {
        // JVM tests have no EGL: show a stand-in
        Box(modifier.background(Color(0xFF1B1F2A)), contentAlignment = Alignment.Center) {
            Text("3D body" + (props.focusGroup?.let { " · ${it.label}" } ?: "") + (if (props.deep) " · deep" else ""), color = Color.Gray)
        }
        return
    }
    val tap = rememberUpdatedState(onTap)
    val filter = rememberUpdatedState(pickFilter)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            BodySurface(ctx).also { v ->
                v.onTap = { id -> tap.value(id) }
                v.pickFilter = { i -> filter.value(i) }
            }
        },
        update = { v ->
            v.renderer.props = props
            if (!v.focusInit || v.lastFocus != props.focusGroup) {
                v.renderer.focus(props.focusGroup)
                // jump straight there on first show
                if (!v.focusInit) { v.renderer.camera.gYaw = initialYaw; v.renderer.camera.snap() }
                v.lastFocus = props.focusGroup
                v.focusInit = true
            }
            v.requestRender()
        },
    )
}
