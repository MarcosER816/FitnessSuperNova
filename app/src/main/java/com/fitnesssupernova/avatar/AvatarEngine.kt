package com.fitnesssupernova.avatar

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import kotlin.math.exp

/**
 * The app's own avatar renderer: one GL thread with one OpenGL ES 3 context that every [AvatarView] on screen shares, so the
 * figure is loaded onto the GPU once. Views hand over their SurfaceTexture; each frame, every view that needs one is drawn.
 */
object AvatarEngine {
    enum class Status { IDLE, LOADING, READY, ERROR }

    var status by mutableStateOf(Status.IDLE)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val thread by lazy { HandlerThread("avatar-gl").also { it.start() } }
    val gl: Handler by lazy { Handler(thread.looper) }
    private val main = Handler(Looper.getMainLooper())

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE

    var meta: AvatarMeta? = null
        private set
    private var sim: AvatarSim? = null
    /** the user's saved avatar (Prefs.avatar), as the app keeps it */
    var avatarJson: () -> String? = { null }
    private var applied: String? = null
    /** the frame on the GPU now */
    private var shownFrame: AvatarFrame? = null
    private var drawn = 0
    private var gpu: AvatarGpu? = null
    private var rest: AvatarFrame? = null
    private val views = ArrayList<AvatarView>()
    private var last: AvatarView? = null
    private var ticking = false
    private var lastNs = 0L
    private var appCtx: Context? = null
    /** log GL errors and buffer contents (debug demo) */
    var debug = false

    /** load everything on the GL thread (once) */
    fun warm(ctx: Context) {
        appCtx = ctx.applicationContext
        if (status != Status.IDLE) return
        status = Status.LOADING
        gl.post { load() }
    }

    private fun load() {
        try {
            val t0 = SystemClock.elapsedRealtime()
            val ctx = appCtx!!
            initEgl()
            val m = AvatarMeta.parse(ctx.assets.open("avatar/native.json").use { String(it.readBytes()) })
            val body = Fsnb(readAsset(ctx, "avatar/body.bin") ?: readGz(ctx, "avatar/body.bin.gz"))
            val r = Fsnb(readAsset(ctx, "avatar/rest.bin") ?: error("no rest.bin"))
            val g = AvatarGpu(m)
            g.debug = debug
            g.build(body)
            val t1 = SystemClock.elapsedRealtime()
            // the simulation: skeleton, fibers and the skin's CPU half, on the user's own avatar
            val st = kotlinx.serialization.json.Json.parseToJsonElement(ctx.assets.open("avatar/sim.json").use { String(it.readBytes()) }) as kotlinx.serialization.json.JsonObject
            val bj = body.ints("skin", "bJ")
            val s = AvatarSim(st, m, body.floatArray("skin", "O0"), IntArray(bj.capacity()) { bj.get(it) }, body.floatArray("skin", "bW"), r.floatArray("d", "PA"))
            val saved = avatarJson()
            s.applySaved(saved)
            applied = saved
            val f = s.restFrame()
            g.updateBody(f, false)
            meta = m; gpu = g; rest = f; sim = s; shownFrame = f
            Log.i("Avatar", "native avatar ready in ${SystemClock.elapsedRealtime() - t0} ms (simulation ${SystemClock.elapsedRealtime() - t1} ms)")
            main.post { status = Status.READY; error = null }
            tick()
        } catch (e: Throwable) {
            Log.e("Avatar", "native avatar failed", e)
            main.post { status = Status.ERROR; error = e.message ?: e.toString() }
        }
    }

    private fun readAsset(ctx: Context, name: String): ByteBuffer? = runCatching {
        ctx.assets.open(name).use { s ->
            val bytes = s.readBytes()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.LITTLE_ENDIAN).put(bytes).also { it.position(0) }
        }
    }.getOrNull()

    private fun readGz(ctx: Context, name: String): ByteBuffer =
        GZIPInputStream(ctx.assets.open(name), 1 shl 16).use { s ->
            val bytes = s.readBytes()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.LITTLE_ENDIAN).put(bytes).also { it.position(0) }
        }

    private fun initEgl() {
        if (context != EGL14.EGL_NO_CONTEXT) return
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL did not start" }
        val ES3 = 0x40 // EGL_OPENGL_ES3_BIT_KHR
        fun choose(samples: Int): EGLConfig? {
            val attrs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 24,
                EGL14.EGL_RENDERABLE_TYPE, ES3, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
            )
            val c = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            return if (EGL14.eglChooseConfig(display, attrs, 0, c, 0, 1, n, 0) && n[0] > 0) c[0] else null
        }
        config = choose(4) ?: choose(0) ?: error("no OpenGL ES 3 on this device")
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "no OpenGL ES 3 context" }
        pbuffer = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) { "EGL could not make the context current" }
    }

    // ---------- views ----------
    fun attach(v: AvatarView) = gl.post { if (v !in views) views.add(v); tick() }
    fun detach(v: AvatarView) = gl.post {
        views.remove(v)
        dropSurface(v)
        if (last === v) last = null
    }

    /** a view's SurfaceTexture came (or changed size) */
    fun surface(v: AvatarView, st: SurfaceTexture?, w: Int, h: Int) = gl.post {
        if (st == null) { dropSurface(v); return@post }
        if (v.egl == EGL14.EGL_NO_SURFACE && context != EGL14.EGL_NO_CONTEXT) {
            v.egl = EGL14.eglCreateWindowSurface(display, config, st, intArrayOf(EGL14.EGL_NONE), 0)
        }
        v.opts.w = w; v.opts.h = h
        v.dirty = true
        if (last === v) gpu?.lost()
        tick()
    }

    private fun dropSurface(v: AvatarView) {
        if (v.egl != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
            EGL14.eglDestroySurface(display, v.egl)
            v.egl = EGL14.EGL_NO_SURFACE
        }
    }

    /** ask for frames (any thread) */
    fun wake() = gl.post { tick() }

    private val frameCb = Choreographer.FrameCallback { ns -> ticking = false; frame(ns) }

    private fun tick() {
        if (ticking || gpu == null) return
        ticking = true
        Choreographer.getInstance().postFrameCallback(frameCb)
    }

    /** the saved avatar changed (the editor): build the figure again */
    fun avatarChanged() = gl.post {
        val s = sim ?: return@post
        val g = gpu ?: return@post
        val j = avatarJson()
        if (j == applied) return@post
        applied = j
        EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
        s.setMotion(null)
        s.applySaved(j)
        val f = s.restFrame()
        g.updateBody(f, false); g.setProps(null)
        rest = f; shownFrame = f
        g.skinFor = ""
        for (v in views) { v.dirty = true; v.shDirty = true }
        tick()
    }

    private fun frame(ns: Long) {
        val g = gpu ?: return
        if (rest == null) return
        val s = sim ?: return
        val dt = if (lastNs == 0L) .016f else ((ns - lastNs) / 1e9f).coerceIn(.004f, .05f)
        lastNs = ns
        var more = false
        for (v in views.toList()) {
            if (v.egl == EGL14.EGL_NO_SURFACE || v.opts.w < 2 || v.opts.h < 2) continue
            val moving = v.step(dt)
            if (!(moving || v.dirty || v.live())) continue
            // cleared before drawing: a change the app makes while this frame is drawn asks for the next one
            v.dirty = false
            if (!EGL14.eglMakeCurrent(display, v.egl, v.egl, context)) { dropSurface(v); continue }
            if (last !== v) { g.lost(); last = v }
            // the body this view shows: standing, or its movement at this moment
            val m = v.mot
            val f = if (m == null) rest!! else {
                var settle = false
                if (s.mot !== m) { settle = s.mot?.key != m.key; s.setMotion(m); g.setProps(s.props) }
                val moving = s.motionPose(v.motionTime(ns))
                v.simLive = s.step(dt.toDouble(), moving, settle)
                s.propUpdate()
                s.frame().also { g.setProps(s.props) }
            }
            if (f !== shownFrame) { g.updateBody(f, m != null && (m.holdL > 0 || m.holdR > 0)); shownFrame = f; if (m == null) g.setProps(null) }
            v.opts.kg = m != null && (m.holdL > 0 || m.holdR > 0)
            if (v.shDirty) { g.shDirty = true; v.shDirty = false }
            v.opts.fem = s.build.fem.toFloat(); v.opts.height = s.build.fr["height"]!!.toFloat()
            v.opts.tone = s.look.tone.toFloat(); v.opts.breast = s.look.breast; v.opts.fib = s.look.fib; v.opts.sh = s.look.sh
            s.layer = v.opts.layer
            g.pushRows(v.dyn(f))
            val td = SystemClock.elapsedRealtime()
            g.draw(v.opts, f, s.skinU())
            if (debug && drawn < 3) { android.opengl.GLES30.glFinish(); drawn++; Log.i("Avatar", "avatar drawn: ${v.opts.layer} in ${SystemClock.elapsedRealtime() - td} ms") }
            EGL14.eglSwapBuffers(display, v.egl)
            v.pending?.let { (x, y) -> v.pending = null; val r = g.pick(v.opts, x, y); main.post { v.picked(r) } }
            if (moving || v.live() || v.dirty) more = true
        }
        if (more) tick() else lastNs = 0L
    }

    /** the figure at rest, for the camera (read only) */
    fun restFrame(): AvatarFrame? = rest

    /** a row picked on the GL thread */
    fun pick(v: AvatarView, x: Int, y: Int) = gl.post { v.pending = x to y; v.dirty = true; tick() }

    internal fun camK(dt: Float) = 1 - exp(-dt / .09f)
}
