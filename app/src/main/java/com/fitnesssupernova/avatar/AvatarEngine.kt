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
    private var simJson: kotlinx.serialization.json.JsonObject? = null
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
            simJson = st
            val bj = body.ints("skin", "bJ")
            val s = AvatarSim(st, m, body.floatArray("skin", "O0"), IntArray(bj.capacity()) { bj.get(it) }, body.floatArray("skin", "bW"), r.floatArray("d", "PA"))
            val saved = avatarJson()
            s.applySaved(saved)
            applied = saved
            val f = s.restFrame()
            g.updateBody(f, false)
            meta = m; gpu = g; rest = f; sim = s; shownFrame = f
            if (views.any { it.editor }) openEditor()
            for (v in views) { ensureSurface(v); v.dirty = true }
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
    fun attach(v: AvatarView) = gl.post { if (v !in views) views.add(v); if (v.editor) openEditor(); tick() }
    fun detach(v: AvatarView) = gl.post {
        views.remove(v)
        dropSurface(v)
        if (last === v) last = null
        if (v.editor && views.none { it.editor }) closeEditor()
    }

    // ---------- the avatar editor (AvatarEdit) ----------
    private var edit: AvatarEdit? = null
    private var edFrame: AvatarFrame? = null
    private var edSent = 0L
    private var edPushNow = false
    private var keepAt = 0L
    private val edWait = ArrayList<Pair<String, Any?>>()
    private val qs = IntArray(2)
    /** the editor's panel state and catalog, for the app's panel (gl/Avatar.ed, edCat); called on the main thread */
    var onEdState: (String?) -> Unit = {}
    var onEdCat: (String?) -> Unit = {}
    /** keeps the avatar the editor made (Prefs.avatar); called on the main thread */
    var saveAvatar: (String) -> Unit = {}

    /** one of the editor's controls (FSN.ed in the page) */
    fun ed(cmd: String, arg: Any? = null) = gl.post {
        // before the editor is open (the body still loading) the panel's commands wait for it
        val e = edit ?: run { if (edWait.size < 64) edWait.add(cmd to arg); return@post }
        e.cmd(cmd, arg)
        edPushNow = true
        for (v in views) if (v.editor) v.dirty = true
        tick()
    }

    private fun openEditor() {
        val s = sim ?: return
        if (edit == null) {
            val st = simJson ?: return
            edit = AvatarEdit(s, st)
        }
        val e = edit!!
        s.setMotion(null)
        e.open(avatarJson())
        for ((c, x) in edWait) e.cmd(c, x)
        edWait.clear()
        edFrame = null; edPushNow = true
        val cat = e.catalog()
        main.post { onEdCat(cat) }
    }

    private fun closeEditor() {
        val s = sim ?: return
        val e = edit ?: return
        val g = gpu ?: return
        val j = e.savedNow()
        main.post { saveAvatar(j); onEdState(null) }
        // other views show the figure standing, relaxed and empty-handed
        for (b in s.sk.bones) b.a = Ang()
        s.effort.HOLD.fill(0f); s.effort.tense = 0.0; s.effort.squeeze = 0.0; s.effort.brace.clear(); s.effort.braceBy = 0.0
        s.handKg = 0.0; s.sk.kgL = 0.0; s.sk.kgR = 0.0; s.fb.gripScale()
        s.half = false; s.line = false
        applied = j
        EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
        val f = s.restFrame()
        g.updateBody(f, false); g.setProps(null)
        rest = f; shownFrame = f; edFrame = null
        for (v in views) { v.dirty = true; v.shDirty = true }
    }

    /** the editor's figure for this frame: its build and pose move on, then the simulation */
    private fun editorFrame(v: AvatarView, s: AvatarSim, g: AvatarGpu, ns: Long, dt: Float): AvatarFrame? {
        val e = edit ?: return null
        val VP = g.viewProj(v.opts)
        val dp = v.resources.displayMetrics.density
        val vw = v.width / dp; val vh = v.height / dp
        fun ndc(p: DoubleArray): DoubleArray? {
            val x = VP[0] * p[0] + VP[4] * p[1] + VP[8] * p[2] + VP[12]; val y = VP[1] * p[0] + VP[5] * p[1] + VP[9] * p[2] + VP[13]
            val w = VP[3] * p[0] + VP[7] * p[1] + VP[11] * p[2] + VP[15]
            return if (w <= 1e-6) null else doubleArrayOf(x / w * .5 + .5, .5 - y / w * .5)
        }
        e.scr = { p -> ndc(p)?.let { doubleArrayOf(it[0] * vw, it[1] * vh) } ?: doubleArrayOf(0.0, 0.0) }
        e.eye = { v.opts.cam.eye().map { it.toDouble() }.toDoubleArray() }
        val moved = e.tick(ns / 1e6)
        if (moved || e.simDirty || e.live || edFrame == null) {
            val settle = e.settle
            e.settle = false; e.simDirty = false
            s.layer = e.layer; s.half = e.half; s.line = e.line
            e.live = s.step(dt.toDouble(), moved, settle)
            edFrame = s.frame()
            g.setProps(null)
        }
        v.simLive = moved || e.live
        e.flyGoal?.let { v.goTo(it); e.flyGoal = null }
        e.viewGoal?.let { v.fitTo(it[0].toFloat(), it[1].toFloat()); e.viewGoal = null }
        if (e.refit) { e.refit = false; v.refit() }
        // kept a moment after the last change, not on every step of a slider
        val tk = SystemClock.elapsedRealtime()
        if (e.keepNow) { e.keepNow = false; keepAt = tk + 400 }
        if (keepAt in 1..tk) { keepAt = 0; val j = e.savedNow(); main.post { saveAvatar(j) } }
        if (keepAt > 0) v.simLive = true
        val o = v.opts
        if (o.lightAz != e.lightAz.toFloat() || o.lightEl != e.lightEl.toFloat() || o.layer != e.layer || o.half != e.half || o.sh != e.sh) v.shDirty = true
        o.layer = e.layer; o.fib = e.fib; o.sh = e.sh; o.eff = e.effOn; o.half = e.half; o.line = e.line; o.iso = e.iso
        o.anySel = e.seeIn(); o.lightAz = e.lightAz.toFloat(); o.lightEl = e.lightEl.toFloat()
        s.look.tone = e.tone; s.look.breast = e.breast; s.look.fib = e.fib; s.look.sh = e.sh
        // the joint dots, where the joints are on the screen (0..1 of the view)
        v.dots = if (e.pose) FloatArray(e.jointBones.size * 2).also { d ->
            for ((k, i) in e.jointBones.withIndex()) { val q = ndc(s.sk.JP[i]); d[k * 2] = q?.get(0)?.toFloat() ?: -1f; d[k * 2 + 1] = q?.get(1)?.toFloat() ?: -1f }
        } else null
        v.dotBones = e.jointBones; v.dotSel = e.joint
        v.dotsChanged()
        val t = SystemClock.elapsedRealtime()
        if (edPushNow || t - edSent > 150) {
            edPushNow = false; edSent = t
            val j = e.state()
            main.post { onEdState(j) }
        }
        return edFrame
    }

    /** a view's SurfaceTexture came (or changed size) */
    fun surface(v: AvatarView, st: SurfaceTexture?, w: Int, h: Int) = gl.post {
        if (st == null) { v.st = null; dropSurface(v); return@post }
        v.st = st
        ensureSurface(v)
        v.opts.w = w; v.opts.h = h; v.bufW = w; v.bufH = h
        v.dirty = true
        if (last === v) gpu?.lost()
        tick()
    }

    /**
     * The view's window surface, once both it and the GL context exist: a view shown first (the app's start screen)
     * can get its SurfaceTexture before the engine has its context, and gets its surface when the engine is ready.
     */
    private fun ensureSurface(v: AvatarView) {
        val st = v.st ?: return
        if (v.egl == EGL14.EGL_NO_SURFACE && context != EGL14.EGL_NO_CONTEXT) {
            v.egl = EGL14.eglCreateWindowSurface(display, config, st, intArrayOf(EGL14.EGL_NONE), 0)
            v.dirty = true
        }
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
            // the size the surface really has: Android sets a TextureView's buffer back to the view's full size when it
            // makes its layer again (back from another app), so draw at that size this frame and ask for ours again
            EGL14.eglQuerySurface(display, v.egl, EGL14.EGL_WIDTH, qs, 0); EGL14.eglQuerySurface(display, v.egl, EGL14.EGL_HEIGHT, qs, 1)
            if (qs[0] >= 2 && qs[1] >= 2 && (qs[0] != v.opts.w || qs[1] != v.opts.h)) {
                v.opts.w = qs[0]; v.opts.h = qs[1]
                v.shDirty = true
            }
            if (v.opts.w != v.bufW || v.opts.h != v.bufH) { v.st?.setDefaultBufferSize(v.bufW, v.bufH); v.dirty = true }
            if (!v.editor) {
                val lay = v.wantLayer
                if (v.opts.layer != lay) { v.opts.layer = lay; v.shDirty = true }
                v.opts.eff = v.wantEff
            }
            // the body this view shows: standing, or its movement at this moment
            val m = if (v.editor) null else v.mot
            val ef = if (v.editor) editorFrame(v, s, g, ns, dt) ?: continue else null
            val f = if (ef != null) ef else if (m == null) rest!! else {
                var settle = false
                if (s.mot !== m) { settle = s.mot?.key != m.key; s.setMotion(m); g.setProps(s.props) }
                val moving = s.motionPose(v.motionTime(ns))
                v.simLive = s.step(dt.toDouble(), moving, settle)
                s.propUpdate()
                s.frame().also { g.setProps(s.props) }
            }
            val kg = if (v.editor) s.sk.kgL > 0 || s.sk.kgR > 0 else m != null && (m.holdL > 0 || m.holdR > 0)
            if (f !== shownFrame) { g.updateBody(f, kg); shownFrame = f; if (m == null) g.setProps(null) }
            v.opts.kg = kg
            if (v.shDirty) { g.shDirty = true; v.shDirty = false }
            v.opts.fem = s.build.fem.toFloat(); v.opts.height = s.build.fr["height"]!!.toFloat()
            v.opts.tone = s.look.tone.toFloat(); v.opts.breast = s.look.breast; v.opts.fib = s.look.fib; v.opts.sh = s.look.sh
            s.layer = v.opts.layer
            if (!v.editor) { s.half = false; s.line = false }
            g.pushRows(if (v.editor) edit!!.dyn(f) else v.dyn(f))
            val td = SystemClock.elapsedRealtime()
            g.draw(v.opts, f, s.skinU())
            if (debug && drawn < 3) { android.opengl.GLES30.glFinish(); drawn++; Log.i("Avatar", "avatar drawn: ${v.opts.layer} in ${SystemClock.elapsedRealtime() - td} ms") }
            EGL14.eglSwapBuffers(display, v.egl)
            v.pending?.let { (x0, y0) -> v.pending = null
                val x = if (v.bufW > 0) x0 * v.opts.w / v.bufW else x0; val y = if (v.bufH > 0) y0 * v.opts.h / v.bufH else y0
                val r = g.pick(v.opts, x, y); main.post { v.picked(r) } }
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
