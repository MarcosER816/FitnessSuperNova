package com.fitnesssupernova.avatar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLSurface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.TextureView
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.gl.BodyColors
import com.fitnesssupernova.gl.BodyProps
import com.fitnesssupernova.gl.LAYER_MUSCLE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * One place the avatar is shown: a TextureView the [AvatarEngine] draws into, with its own camera, colours and layer
 * (what the page's FSN.set does for the WebView). Drag turns the figure, two fingers zoom and move it, a tap picks a muscle.
 */
@SuppressLint("ViewConstructor")
class AvatarView(ctx: Context) : TextureView(ctx), TextureView.SurfaceTextureListener {
    // ---------- touched by the GL thread ----------
    @Volatile var egl: EGLSurface = EGL14.EGL_NO_SURFACE
    val opts = ViewOpts()
    @Volatile var dirty = true
    @Volatile var shDirty = true
    @Volatile var pending: Pair<Int, Int>? = null
    private val goal = Cam()
    private val lock = Any()

    /** what the app wants shown */
    @Volatile private var look = Look()
    private class Look(
        val tint: FloatArray? = null,
        val hidden: BooleanArray? = null,
        val blink: Triple<String, Int, Int>? = null,
    )

    /** the movement this view plays (null: the figure stands) and when it started */
    @Volatile var mot: Mot? = null
    var motT0 = 0L
    /** the app's clock for the movement (a workout's tempo), or null: it runs on its own */
    @Volatile var clock: com.fitnesssupernova.gl.MotionClock? = null
    /** the simulation still settles (effort, jiggle): set by the engine */
    @Volatile var simLive = false

    /** seconds into the movement now */
    fun motionTime(ns: Long): Double { val m = mot ?: return 0.0; return clock?.now() ?: ((ns - motT0) / 1e9 * m.speed) }
    private var framed: DoubleArray? = null

    var onPick: (String?) -> Unit = {}

    // ---------- the avatar editor's figure ----------
    /** this view is the editor's: the engine runs AvatarEdit for it */
    var editor = false
    /** the surface Android gave this view (the GL thread makes its window surface from it) */
    @Volatile var st: android.graphics.SurfaceTexture? = null
    /** the size this view draws at (its size in pixels, at most twice its size in dp) */
    var bufW = 0; var bufH = 0
    /** what the app asks to show, from the main thread (the GL thread copies it into [opts]) */
    @Volatile var wantLayer = "muscle"
    @Volatile var wantEff = false
    /** the joint dots: where each joint is on the view (0..1, x then y; -1 off screen), which bones, which is picked */
    @Volatile var dots: FloatArray? = null
    @Volatile var dotBones: List<Int> = emptyList()
    @Volatile var dotSel = -1
    /** told on the main thread when the dots moved */
    var onDots: (() -> Unit)? = null
    private var dotsPosted = false
    fun dotsChanged() { if (onDots != null && !dotsPosted) { dotsPosted = true; post { dotsPosted = false; onDots?.invoke() } } }
    private var dragBone = -1
    private var dragAt = FloatArray(2)
    /** the camera to a goal: azimuth, elevation, distance, target (fly in 60_app.js) */
    fun goTo(g: DoubleArray) = synchronized(lock) {
        goal.az = nearAz(g[0].toFloat()); goal.el = g[1].toFloat(); goal.dist = g[2].toFloat(); goal.tx = g[3].toFloat(); goal.ty = g[4].toFloat(); goal.tz = g[5].toFloat()
    }
    /** the whole body from a side */
    fun fitTo(az: Float, el: Float) = fit(nearAz(az), el)
    /** the whole body again, from where the camera is (the build changed) */
    fun refit() = fit(null, null)
    private var props: BodyProps? = null
    private var focusKey: String? = null
    private var shown = false
    var initialYaw = 0f

    /** drawing buffer per view pixel: the page draws at most two pixels per CSS pixel */
    private val scale get() = min(resources.displayMetrics.density, 2f) / resources.displayMetrics.density
    private val density get() = resources.displayMetrics.density

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        AvatarEngine.attach(this)
    }

    override fun onDetachedFromWindow() {
        AvatarEngine.detach(this)
        super.onDetachedFromWindow()
    }

    // ---------- the surface ----------
    private fun size(st: SurfaceTexture, w: Int, h: Int) {
        val bw = max(2, (w * scale).toInt()); val bh = max(2, (h * scale).toInt())
        st.setDefaultBufferSize(bw, bh)
        AvatarEngine.surface(this, st, bw, bh)
        if (!shown) props?.let { apply(it) }
    }
    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = size(st, w, h)
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = size(st, w, h)
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { AvatarEngine.surface(this, null, 0, 0); return true }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    // ---------- what to show ----------
    /** the app's props, as Avatar.payload sends them to the page */
    /** the movement to play (its JSON from anim/AvatarMotion.kt) */
    fun motion(m: Mot?) {
        if (m?.key == mot?.key) return
        mot = m; motT0 = System.nanoTime()
        if (m == null) { framed = null; if (shown) fit(null, null) }
        else if (m.frame && m.view.size >= 5) frameView(m.view, m.snap || !shown)
        dirty = true; shDirty = true
        AvatarEngine.wake()
    }

    /** the camera takes in the whole movement from its best side (frameView in 75_motion.js) */
    private fun frameView(v: DoubleArray, snap: Boolean) {
        val m = AvatarEngine.meta ?: return
        val L = framed
        val moved = L == null || abs(L[0] - v[0]) + abs(L[1] - v[1]) + abs(L[2] - v[2]) > .15 || v[3] / L[3] < .83 || v[3] / L[3] > 1.2
        val turned = L == null || abs(L[4] - v[4]) > .01
        if (!moved && !turned && !snap) return
        framed = v
        val aspect = width.toFloat() / max(1, height)
        val half = min(m.FOV / 2, kotlin.math.atan(tan(m.FOV / 2) * aspect))
        val H = opts.height / 180f
        synchronized(lock) {
            if (moved || snap) { goal.tx = v[0].toFloat(); goal.ty = v[1].toFloat() * H.coerceIn(.9f, 1.1f); goal.tz = v[2].toFloat(); goal.dist = (v[3].toFloat() * H * .95f / sin(half)).coerceIn(.8f, 7f); goal.el = .12f }
            if (turned || snap) goal.az = nearAz(v[4].toFloat())
            if (snap) opts.cam.set(goal)
        }
    }

    fun apply(p: BodyProps) {
        if (clock !== p.clock) {
            clock = p.clock
            p.clock?.listener = { dirty = true; AvatarEngine.wake() }
        }
        val m = AvatarEngine.meta
        props = p
        if (m == null || width == 0 || height == 0) return
        // taken into opts by the GL thread at the start of a frame, so a frame never sees half a change
        wantLayer = p.layer
        wantEff = p.effort
        // colours: a muscle in a colour of the app keeps its fibers and light, only its red changes (setTint in 70_embed.js)
        val tint = if (p.effort) null else FloatArray(m.NR * 4).also { t ->
            val def = BodyColors.lerpColor(p.defaultColor, 0xFF15171D.toInt(), if (p.focusGroup != null) .78f else 0f)
            for (r in m.rows) {
                if (r.ten || r.id in NOT_MUSCLE) continue
                val c = MuscleCatalog.get(r.id)?.let { BodyColors.muscleColor(p, it, 0f) } ?: def
                val a = argb(c)
                t[r.i * 4] = a[0]; t[r.i * 4 + 1] = a[1]; t[r.i * 4 + 2] = a[2]; t[r.i * 4 + 3] = 1f
            }
        }
        // muscles that cover others, left out in the deep view: layer 2 and up, except the plantaris
        val hidden = BooleanArray(m.NR) { p.deep && p.layer == LAYER_MUSCLE && m.rows[it].L >= 2 && m.rows[it].id != "plant" }
        look = Look(tint, hidden, p.blink?.let { Triple(it, p.blinkColor, p.defaultColor) })
        // the camera: to the focused group, or the whole body from the asked side on first show
        val face = p.blink ?: p.selected?.takeIf { !shown }
        val fk = p.focusGroup?.let { "${it.name}/${p.blink}" } ?: ""
        if (focusKey != fk && !(p.focusGroup == null && mot != null && p.frameMotion)) {
            focusKey = fk
            val ids = p.focusGroup?.let { g -> MuscleCatalog.inGroup(g).map { it.id } } ?: emptyList()
            flyTo(ids, if (p.focusGroup == null && !shown) initialYaw else null, !shown, face)
        }
        shown = true
        dirty = true
        AvatarEngine.wake()
    }

    private fun argb(c: Int) = floatArrayOf(lin((c shr 16) and 255), lin((c shr 8) and 255), lin(c and 255))
    private fun lin(c: Int) = (c / 255.0).pow(2.2).toFloat() * .62f

    /** live values for this frame: activation, strain, state, k | tint (pushRows and embTint) */
    private var dynA = FloatArray(0)
    fun dyn(f: AvatarFrame): FloatArray {
        val m = AvatarEngine.meta!!
        val n = m.NR
        if (dynA.size != n * 8) dynA = FloatArray(n * 8)
        val a = dynA
        val l = look
        val off = opts.eff || opts.layer != LAYER_MUSCLE
        for (i in 0 until n) {
            for (k in 0 until 4) a[i * 8 + k] = f.DYN[i * 8 + k]
            a[i * 8 + 2] = if (l.hidden?.get(i) == true) 9f else 0f
            for (k in 0 until 4) a[i * 8 + 4 + k] = if (off || l.tint == null) 0f else l.tint[i * 4 + k]
        }
        val b = l.blink
        if (b != null && !off) {
            val k = .5f + .5f * sin(SystemClock.uptimeMillis() / 1000.0 * 2 * PI * 1.4).toFloat()
            val c0 = argb(b.third); val c1 = argb(b.second)
            for (r in m.rows) if (r.id == b.first && !r.ten) { for (q in 0 until 3) a[r.i * 8 + 4 + q] = c0[q] + (c1[q] - c0[q]) * k; a[r.i * 8 + 7] = 1f }
        }
        return a
    }

    /** the blinking muscle needs every frame */
    fun live() = look.blink != null || simLive || (mot?.frames ?: 0) > 1 && clock?.running != false

    // ---------- camera ----------
    /** one frame of the camera easing to its goal; true while it moves */
    fun step(dt: Float): Boolean {
        val k = AvatarEngine.camK(dt)
        var mv = false
        synchronized(lock) {
            val c = opts.cam
            fun ease(cur: Float, to: Float, az: Boolean = false): Float {
                val d = to - cur
                return when {
                    abs(d) > 2e-4f -> { mv = true; if (az) shDirty = true; cur + d * k }
                    d != 0f -> { mv = true; to }
                    else -> cur
                }
            }
            c.az = ease(c.az, goal.az, true); c.el = ease(c.el, goal.el); c.dist = ease(c.dist, goal.dist)
            c.tx = ease(c.tx, goal.tx); c.ty = ease(c.ty, goal.ty); c.tz = ease(c.tz, goal.tz)
        }
        return mv
    }

    private fun nearAz(a0: Float): Float {
        var a = a0
        while (a - opts.cam.az > PI) a -= (2 * PI).toFloat()
        while (a - opts.cam.az < -PI) a += (2 * PI).toFloat()
        return a
    }

    /** the whole body in view (fit in 60_app.js, for a view without the page's controls) */
    internal fun fit(az: Float?, el: Float?) {
        val m = AvatarEngine.meta ?: return
        val H = height / density; val W = width / density
        val h = opts.height / 180f
        val t = 16f; val b = 16f
        val k = max(.45f, 1 - (t + b) / H)
        val vis = 1.86f * h / k
        val tf = tan(m.FOV / 2)
        val d = max(vis / (2 * tf), 1.05f * h / (2 * tf * max(.3f, W / H)))
        synchronized(lock) {
            goal.dist = d; goal.tx = 0f; goal.tz = 0f; goal.ty = .905f * h - (b - t) / 2 / H * 2 * d * tf
            if (az != null) goal.az = az
            if (el != null) goal.el = el
        }
    }

    /** turn to a set of muscles, from the side they face (or the side muscle [face] is on) */
    fun flyTo(ids: List<String>, yaw: Float?, snap: Boolean, face: String?) {
        val m = AvatarEngine.meta ?: return
        val f = AvatarEngine.restFrame() ?: return
        if (ids.isEmpty()) {
            if (yaw == null) fit(null, null) else fit(nearAz(yaw), .05f)
            if (snap) synchronized(lock) { opts.cam.set(goal) }
            return
        }
        val lo = floatArrayOf(9f, 9f, 9f); val hi = floatArrayOf(-9f, -9f, -9f); val n = FloatArray(3); val fn = FloatArray(3)
        var cnt = 0
        for (r in m.rows) {
            if (r.id !in ids || r.ten) continue
            val fibers = if (r.sheet) listOf(r.f0 + 1, r.f0 + 2, r.f0 + 3) else listOf(r.f0)
            for (fi in fibers) for (j in 0 until m.NU) {
                val a = (fi * m.NU + j) * 3
                for (k in 0 until 3) {
                    lo[k] = min(lo[k], f.X[a + k]); hi[k] = max(hi[k], f.X[a + k]); n[k] += f.XN[a + k]
                    if (r.id == face) fn[k] += f.XN[a + k]
                }
                cnt++
            }
        }
        if (fn[0] != 0f || fn[2] != 0f) for (k in 0 until 3) n[k] = fn[k]
        if (cnt == 0) return flyTo(emptyList(), yaw, snap, null)
        val c = FloatArray(3) { (lo[it] + hi[it]) / 2 }
        val aspect = max(.3f, width.toFloat() / max(1, height))
        val t = tan(m.FOV / 2)
        val d = (max(max((hi[1] - lo[1] + .12f) / (2 * t), (hi[0] - lo[0] + .12f) / (2 * t * aspect)), (hi[2] - lo[2]) * 1.2f) * 1.2f + .3f).coerceIn(.7f, 4.2f)
        val az = yaw ?: if (abs(n[2]) > abs(n[0]) * .6f) (if (n[2] >= 0) 0f else PI.toFloat()) else atan2(n[0], n[2]) * .6f
        synchronized(lock) {
            goal.az = nearAz(az); goal.el = if (c[1] < .55f) .18f else .06f; goal.dist = d; goal.tx = c[0]; goal.ty = c[1]; goal.tz = c[2] * .5f
            if (snap) opts.cam.set(goal)
        }
        dirty = true
    }

    // ---------- touch ----------
    private val ptr = HashMap<Int, FloatArray>()
    private var moved = 0f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val m = AvatarEngine.meta ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                // a joint dot of the editor: drag the joint (the nearest dot, as they can overlap)
                val d = dots
                if (e.actionMasked == MotionEvent.ACTION_DOWN && d != null) {
                    val x = e.x / density; val y = e.y / density; val w = width / density; val h = height / density
                    var best = -1; var bd = 24f
                    for (k in 0 until d.size / 2) { if (d[k * 2] < 0) continue; val q = hypot(d[k * 2] * w - x, d[k * 2 + 1] * h - y); if (q < bd) { bd = q; best = k } }
                    if (best >= 0) { dragBone = dotBones[best]; dragAt[0] = x; dragAt[1] = y; AvatarEngine.ed("joint", dragBone); return true }
                }
                val i = e.actionIndex
                ptr[e.getPointerId(i)] = floatArrayOf(e.getX(i) / density, e.getY(i) / density)
                if (ptr.size == 1) moved = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragBone >= 0) {
                    val x = e.x / density; val y = e.y / density
                    AvatarEngine.ed("drag", mapOf("i" to dragBone, "dx" to (x - dragAt[0]).toDouble(), "dy" to (y - dragAt[1]).toDouble()))
                    dragAt[0] = x; dragAt[1] = y
                    return true
                }
                if (ptr.size == 2 && e.pointerCount >= 2) {
                    val ids = ptr.keys.toList()
                    val a = ptr[ids[0]]!!; val b = ptr[ids[1]]!!
                    val ia = e.findPointerIndex(ids[0]); val ib = e.findPointerIndex(ids[1])
                    if (ia < 0 || ib < 0) return true
                    val na = floatArrayOf(e.getX(ia) / density, e.getY(ia) / density); val nb = floatArrayOf(e.getX(ib) / density, e.getY(ib) / density)
                    val d0 = hypot(a[0] - b[0], a[1] - b[1]); val d1 = hypot(na[0] - nb[0], na[1] - nb[1])
                    val dx = ((na[0] - a[0]) + (nb[0] - b[0])) / 2; val dy = ((na[1] - a[1]) + (nb[1] - b[1])) / 2
                    moved += abs(dx) + abs(dy) + abs(d1 - d0)
                    synchronized(lock) { goal.dist = (goal.dist * d0 / (if (d1 > 0) d1 else 1f)).coerceIn(.4f, 7f) }
                    pan(dx / 2, dy / 2, m)
                    ptr[ids[0]] = na; ptr[ids[1]] = nb
                } else if (ptr.size == 1) {
                    val id = ptr.keys.first()
                    val i = e.findPointerIndex(id)
                    if (i < 0) return true
                    val p = ptr[id]!!
                    val x = e.getX(i) / density; val y = e.getY(i) / density
                    val dx = x - p[0]; val dy = y - p[1]
                    moved += abs(dx) + abs(dy)
                    synchronized(lock) { goal.az -= dx * .0085f; goal.el = (goal.el + dy * .006f).coerceIn(-1.2f, 1.35f) }
                    ptr[id] = floatArrayOf(x, y)
                }
                AvatarEngine.wake()
            }
            MotionEvent.ACTION_POINTER_UP -> ptr.remove(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_UP -> {
                if (dragBone >= 0) { dragBone = -1; parent?.requestDisallowInterceptTouchEvent(false); return true }
                ptr.clear()
                if (moved < 7) AvatarEngine.pick(this, (e.x * scale).toInt(), (e.y * scale).toInt())
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL -> { ptr.clear(); dragBone = -1; parent?.requestDisallowInterceptTouchEvent(false) }
        }
        return true
    }

    private fun pan(dx: Float, dy: Float, m: AvatarMeta) {
        synchronized(lock) {
            val s = goal.dist * 2 * tan(m.FOV / 2) / max(1f, height / density)
            val a = opts.cam.az
            goal.tx -= kotlin.math.cos(a) * dx * s; goal.tz += sin(a) * dx * s; goal.ty += dy * s
        }
    }

    /** a pick came back from the GL thread */
    fun picked(row: Int) {
        val m = AvatarEngine.meta ?: return
        onPick(if (row >= 0) m.rows[row].id else null)
    }

    companion object {
        val NOT_MUSCLE = setOf("hext", "paln", "lalba", "itb", "qten", "achi", "fext", "patt")
    }
}
