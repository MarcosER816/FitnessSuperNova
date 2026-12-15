package com.fitnesssupernova.gl

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.anim.Props
import com.fitnesssupernova.anim.Poser
import com.fitnesssupernova.data.Muscle
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.Part
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** What the 3D body should show. Colours are ARGB ints. */
data class BodyProps(
    val colors: Map<String, Int> = emptyMap(),
    val defaultColor: Int = 0xFF6B7280.toInt(),
    val background: Int = 0xFF0D0F14.toInt(),
    val focusGroup: MuscleGroup? = null,
    val selected: String? = null,
    val blink: String? = null,
    val blinkColor: Int = 0xFF3B82F6.toInt(),
    /** muscles without a colour are dimmed (e.g. muscle editor) */
    val dimOthers: Boolean = false,
    /** show the deep layer: muscles that cover others are peeled away */
    val deep: Boolean = false,
    /** a baked exercise movement to play in a loop (or one still pose); null = standing */
    val motion: Baked? = null,
    /** move the camera to frame the movement (and its best side) when a new one arrives */
    val frameMotion: Boolean = true,
    /** who keeps the movement's time (follow-along in a workout); null = it loops from when it appears */
    val clock: MotionClock? = null,
    /** every muscle in its own anatomy colour instead of [colors] / [defaultColor] */
    val anatomy: Boolean = false,
)

/** Muscle positions for the camera, from the catalogue's fitted ellipsoids. */
object BodyModel {
    fun groupCenter(g: MuscleGroup): FloatArray {
        val parts = MuscleCatalog.inGroup(g).flatMap { it.parts }
        if (parts.isEmpty()) return floatArrayOf(0f, 0.92f, 0f)
        return floatArrayOf(0f, parts.map { it.y }.average().toFloat(), parts.map { it.z }.average().toFloat())
    }

    /** vertical extent of a group, in metres */
    fun groupSpan(g: MuscleGroup): Float {
        val parts = MuscleCatalog.inGroup(g).flatMap { it.parts }
        if (parts.isEmpty()) return 0.5f
        fun ext(p: Part) = maxOf(p.rx, p.ry, p.rz)
        return parts.maxOf { it.y + ext(it) } - parts.minOf { it.y - ext(it) }
    }
}

class Camera {
    var yaw = 0f; var pitch = 0.08f; var dist = 3.2f
    var tx = 0f; var ty = 0.92f; var tz = 0f
    // goals for smooth transitions
    var gYaw = 0f; var gPitch = 0.08f; var gDist = 3.2f
    var gtx = 0f; var gty = 0.92f; var gtz = 0f

    fun step(k: Float): Boolean {
        fun l(a: Float, b: Float) = a + (b - a) * k
        yaw = l(yaw, gYaw); pitch = l(pitch, gPitch); dist = l(dist, gDist)
        tx = l(tx, gtx); ty = l(ty, gty); tz = l(tz, gtz)
        return abs(yaw - gYaw) + abs(pitch - gPitch) + abs(dist - gDist) + abs(tx - gtx) + abs(ty - gty) + abs(tz - gtz) > 0.001f
    }

    fun snap() { yaw = gYaw; pitch = gPitch; dist = gDist; tx = gtx; ty = gty; tz = gtz }

    fun eye(): FloatArray = floatArrayOf(
        tx + dist * cos(pitch) * sin(yaw),
        ty + dist * sin(pitch),
        tz + dist * cos(pitch) * cos(yaw),
    )
}

/**
 * Draws assets/body.glb. Every vertex carries the index of the muscle it belongs to and
 * how much of it is muscle (vs tendon or skin). The vertex shader looks the muscle's colour
 * up in a uniform array, so recolouring the whole body is one glUniform4fv call.
 * The GLB holds two variants of the same topology: the superficial surface and the
 * "deep layer" with the covering muscles removed.
 */
class BodyRenderer(private val context: Context) : GLSurfaceView.Renderer {
    @Volatile var props = BodyProps()
    val camera = Camera()
    private val lock = Any()
    var view: GLSurfaceView? = null

    private var program = 0
    private var chunks: List<GpuChunk> = emptyList()
    private val proj = FloatArray(16)
    private val viewM = FloatArray(16)
    private val vp = FloatArray(16)
    private val musColors = FloatArray(NK * 4)
    private var skin = false
    private val boneRows = FloatArray(Poser.NB * 12)
    private val bulge = FloatArray(NMS * 4)
    private var playing: Baked? = null
    private var playStart = 0L
    private var propProgram = 0
    private var cylVbo = 0; private var cylCount = 0
    private var boxVbo = 0; private var boxCount = 0
    private var propRows = FloatArray(0)
    private val floorRows = FloatArray(12)
    /** the movement view the camera was last moved to (centre, radius, yaw) */
    private var framed: FloatArray? = null
    /** set by Body3D on first show: jump to the first movement's view instead of flying there */
    @Volatile var snapNextFrame = true
    @Volatile private var width = 1
    @Volatile private var height = 1

    private class Buf(val vbo: Int, val size: Int, val type: Int, val normalized: Boolean)
    private class GpuChunk(val buffers: Map<String, Buf>, val ibo: Int, val count: Int)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // skinning needs ~190 vertex uniform vectors (every GLES 3 phone has 256); otherwise the body stands still
        val max = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_VERTEX_UNIFORM_VECTORS, max, 0)
        skin = max[0] >= Poser.NB * 3 + NMS + NK + 8
        program = buildProgram(asset("shaders/body.vert"), asset("shaders/body.frag"))
        chunks = Glb.load(context).map { upload(it) }
        propProgram = buildProgram(asset("shaders/prop.vert"), asset("shaders/body.frag"))
        fun vbo(data: FloatArray): Int {
            val id = IntArray(1).also { GLES20.glGenBuffers(1, it, 0) }[0]
            val fb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).also { it.position(0) }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, fb, GLES20.GL_STATIC_DRAW)
            return id
        }
        PropMeshes.cylinder().let { cylVbo = vbo(it); cylCount = it.size / 6 }
        PropMeshes.box().let { boxVbo = vbo(it); boxCount = it.size / 6 }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glFrontFace(GLES20.GL_CCW)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
        GLES20.glViewport(0, 0, w, h)
    }

    private fun computeMatrices() {
        val e = camera.eye()
        Matrix.perspectiveM(proj, 0, 32f, width.toFloat() / height.coerceAtLeast(1), 0.05f, 20f)
        Matrix.setLookAtM(viewM, 0, e[0], e[1], e[2], camera.tx, camera.ty, camera.tz, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, viewM, 0)
    }

    /** Final colour of every muscle for this frame. Returns the brightness of non-muscle tissue. */
    private fun fillColors(p: BodyProps): Float {
        val t = SystemClock.uptimeMillis() / 1000.0
        val blinkK = (0.5 + 0.5 * sin(t * 2 * PI * 1.4)).toFloat()
        MuscleCatalog.muscles.forEachIndexed { i, m ->
            val c = muscleColor(p, m, blinkK)
            musColors[i * 4] = ((c shr 16) and 0xFF) / 255f
            musColors[i * 4 + 1] = ((c shr 8) and 0xFF) / 255f
            musColors[i * 4 + 2] = (c and 0xFF) / 255f
            musColors[i * 4 + 3] = 1f
        }
        return when {
            p.focusGroup != null || p.blink != null || p.selected != null -> 0.45f
            p.deep -> 0.6f
            else -> 0.85f
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val p = props
        val animating: Boolean
        val eye: FloatArray
        val motion = p.motion
        if (motion != null && p.frameMotion && motion !== playing) frameView(motion.view)
        synchronized(lock) {
            animating = camera.step(0.16f)
            computeMatrices()
            eye = camera.eye()
        }
        val bg = p.background
        GLES20.glClearColor(((bg shr 16) and 0xFF) / 255f, ((bg shr 8) and 0xFF) / 255f, (bg and 0xFF) / 255f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0) return
        GLES20.glUseProgram(program)
        val tissue = fillColors(p)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uVP"), 1, false, vp, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uEye"), eye[0], eye[1], eye[2])
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uTissue"), tissue, tissue, tissue)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "uMus"), NK, musColors, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uDesat"), if (p.deep) 0.75f else 0f)
        if (motion !== playing) { playing = motion; playStart = SystemClock.uptimeMillis() }
        val np = motion?.pieces?.size ?: 0
        if (propRows.size < np * 12) propRows = FloatArray(np * 12)
        if (skin) {
            if (motion != null) motion.sample(p.clock?.now() ?: ((SystemClock.uptimeMillis() - playStart) / 1000.0), boneRows, bulge, propRows)
            else { boneRows.fill(0f); for (b in 0 until Poser.NB) { boneRows[b * 12] = 1f; boneRows[b * 12 + 5] = 1f; boneRows[b * 12 + 10] = 1f }; bulge.fill(0f) }
            GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "uB"), Poser.NB * 3, boneRows, 0)
            GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "uMs"), NMS, bulge, 0)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uGrip"), motion?.grip?.get(0) ?: 0f, motion?.grip?.get(1) ?: 0f)
        }

        val keys = if (p.deep) DEEP_KEYS else SURFACE_KEYS
        for (c in chunks) {
            for (a in ATTR_NAMES.indices) {
                val loc = GLES20.glGetAttribLocation(program, ATTR_NAMES[a])
                val b = c.buffers[keys[a]] ?: continue
                if (loc < 0) continue
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b.vbo)
                GLES20.glEnableVertexAttribArray(loc)
                // glTF component types use the GL constants (FLOAT, UNSIGNED_BYTE, SHORT)
                GLES20.glVertexAttribPointer(loc, b.size, b.type, b.normalized, 0, 0)
            }
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, c.ibo)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, c.count, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        // equipment and the floor, only with a movement on a GPU that can play it
        if (skin && motion != null && propProgram != 0) drawProps(motion, np, eye, bg)
        if (animating || p.blink != null || (skin && motion != null && motion.frames > 1)) view?.requestRender()
    }

    private fun drawProps(motion: Baked, np: Int, eye: FloatArray, bg: Int) {
        GLES20.glUseProgram(propProgram)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(propProgram, "uVP"), 1, false, vp, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(propProgram, "uEye"), eye[0], eye[1], eye[2])
        val uR = GLES20.glGetUniformLocation(propProgram, "uR")
        val uColor = GLES20.glGetUniformLocation(propProgram, "uColor")
        val aPos = GLES20.glGetAttribLocation(propProgram, "aPos")
        val aNor = GLES20.glGetAttribLocation(propProgram, "aNor")
        // GL state left by the body: turn off its other attribute arrays
        for (i in 2 until 8) GLES20.glDisableVertexAttribArray(i)
        var bound = -1
        fun draw(shape: Int, rows: FloatArray, off: Int, color: Int) {
            if (bound != shape) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, if (shape == Props.BOX) boxVbo else cylVbo)
                GLES20.glEnableVertexAttribArray(aPos)
                GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, 0)
                GLES20.glEnableVertexAttribArray(aNor)
                GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 24, 12)
                bound = shape
            }
            GLES20.glUniform4fv(uR, 3, rows, off)
            GLES20.glUniform3f(uColor, ((color shr 16) and 0xFF) / 255f, ((color shr 8) and 0xFF) / 255f, (color and 0xFF) / 255f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, if (shape == Props.BOX) boxCount else cylCount)
        }
        // floor: a thin disc under the movement, a little lighter than the background
        val v = motion.view
        val r = maxOf(1.1f, v[3] * 1.25f)
        floorRows.fill(0f)
        floorRows[0] = r; floorRows[3] = v[0]; floorRows[5] = .01f; floorRows[7] = -.006f; floorRows[10] = r; floorRows[11] = v[2]
        draw(Props.CYL, floorRows, 0, lerpColor(bg, 0xFF5A6070.toInt(), .22f))
        for (i in 0 until np) { val pc = motion.pieces[i]; draw(pc.shape, propRows, i * 12, pc.color) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    /** Moves the camera to see the whole movement from its best side (only when the view really changed). */
    private fun frameView(v: FloatArray) = synchronized(lock) {
        val last = framed
        val moved = last == null || abs(last[0] - v[0]) + abs(last[1] - v[1]) + abs(last[2] - v[2]) > .15f ||
            v[3] / last[3] !in .83f..1.2f
        val turned = last == null || abs(last[4] - v[4]) > .01f
        if (!moved && !turned) return@synchronized
        framed = v
        if (moved) {
            val aspect = width.toFloat() / height.coerceAtLeast(1)
            val half = minOf(16f, Math.toDegrees(kotlin.math.atan(kotlin.math.tan(Math.toRadians(16.0)) * aspect)).toFloat())
            camera.gtx = v[0]; camera.gty = v[1]; camera.gtz = v[2]
            camera.gDist = (v[3] * .92f / sin(Math.toRadians(half.toDouble())).toFloat()).coerceIn(.8f, MAX_DIST)
            camera.gPitch = .12f
        }
        if (turned) {
            var diff = (v[4] - camera.yaw) % (2 * PI.toFloat())
            if (diff > PI) diff -= 2 * PI.toFloat()
            if (diff < -PI) diff += 2 * PI.toFloat()
            camera.gYaw = camera.yaw + diff
        }
        if (snapNextFrame) { camera.snap(); snapNextFrame = false }
    }

    // ---------- camera control (UI thread) ----------
    fun rotate(dx: Float, dy: Float) = synchronized(lock) {
        // drag right → body turns right (camera orbits left); drag down → see from above
        camera.gYaw += dx * 0.008f
        camera.gPitch = (camera.gPitch - dy * 0.006f).coerceIn(-1.2f, 1.2f)
        camera.yaw = camera.gYaw; camera.pitch = camera.gPitch
    }

    fun zoom(factor: Float) = synchronized(lock) {
        camera.gDist = (camera.gDist / factor).coerceIn(0.4f, MAX_DIST)
        camera.dist = camera.gDist
    }

    fun focus(group: MuscleGroup?, keepYaw: Boolean = false) = synchronized(lock) {
        framed = null
        if (group == null) {
            camera.gtx = 0f; camera.gty = 0.92f; camera.gtz = 0f; camera.gDist = 3.2f
            if (!keepYaw) camera.gPitch = 0.08f
        } else {
            val c = BodyModel.groupCenter(group)
            camera.gtx = 0f; camera.gty = c[1]; camera.gtz = c[2]
            val span = BodyModel.groupSpan(group).coerceAtLeast(0.2f)
            camera.gDist = (span * 2.2f + 0.45f).coerceIn(0.8f, 3.0f)
            if (!keepYaw) {
                val target = if (group == MuscleGroup.BACK) PI.toFloat() else 0f
                // turn the shortest way to face the group
                var diff = (target - camera.yaw) % (2 * PI.toFloat())
                if (diff > PI) diff -= 2 * PI.toFloat()
                if (diff < -PI) diff += 2 * PI.toFloat()
                camera.gYaw = camera.yaw + diff
                camera.gPitch = 0.1f
            }
        }
    }

    /** The muscle id under a tap at view coordinates, or null (background, tendon, filtered out). */
    fun pick(x: Float, y: Float, filter: (Muscle) -> Boolean): String? {
        if (props.motion != null) return null // picking works on the standing body
        val inv = FloatArray(16)
        synchronized(lock) {
            computeMatrices()
            if (!Matrix.invertM(inv, 0, vp, 0)) return null
        }
        val nx = 2f * x / width - 1f
        val ny = 1f - 2f * y / height
        fun unproject(z: Float): FloatArray {
            val r = FloatArray(4)
            Matrix.multiplyMV(r, 0, inv, 0, floatArrayOf(nx, ny, z, 1f), 0)
            return floatArrayOf(r[0] / r[3], r[1] / r[3], r[2] / r[3])
        }
        val o = unproject(-1f); val far = unproject(1f)
        val d = floatArrayOf(far[0] - o[0], far[1] - o[1], far[2] - o[2])
        val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
        d[0] /= len; d[1] /= len; d[2] /= len
        val hit = PickMesh.get(context, props.deep).raycast(o, d) ?: return null
        val m = MuscleCatalog.muscles.getOrNull(hit) ?: return null
        return if (filter(m)) m.id else null
    }

    // ---------- GL helpers ----------
    private fun asset(path: String) = context.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }

    private fun upload(m: MeshData): GpuChunk {
        val keys = m.attrs.keys.toList()
        val ids = IntArray(keys.size + 1)
        GLES20.glGenBuffers(ids.size, ids, 0)
        val map = HashMap<String, Buf>()
        keys.forEachIndexed { i, k ->
            val a = m.attrs.getValue(k)
            val buf = a.data.duplicate().also { it.position(0) }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[i])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, buf.capacity(), buf, GLES20.GL_STATIC_DRAW)
            map[k] = Buf(ids[i], a.size, a.glType, a.normalized)
        }
        val sb = ByteBuffer.allocateDirect(m.indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(m.indices).also { it.position(0) }
        val ibo = ids.last()
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.indices.size * 2, sb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return GpuChunk(map, ibo, m.indices.size)
    }

    private fun buildProgram(vs: String, fs: String): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            val defs = "#define NK $NK\n#define NB ${Poser.NB}\n#define NMS $NMS\n#define BULGE_SCALE 0.04\n#define BULGE_N_SCALE 4.0\n" +
                if (skin) "#define SKIN\n" else ""
            GLES20.glShaderSource(s, defs + src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) error("Shader error: " + GLES20.glGetShaderInfoLog(s))
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glBindAttribLocation(p, 0, "aPos")
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) error("Link error: " + GLES20.glGetProgramInfoLog(p))
        return p
    }

    companion object {
        val NK = MuscleCatalog.muscles.size
        private const val MAX_DIST = 7f
        /** bulge uniforms: two sides per muscle, four per vec4 */
        val NMS = (NK * 2 + 3) / 4
        private val ATTR_NAMES = arrayOf("aPos", "aNor", "aCol", "aMus", "aJ", "aW", "aBl", "aBn")
        private val SURFACE_KEYS = arrayOf("POSITION", "NORMAL", "COLOR_0", "_MUSC", "JOINTS_0", "WEIGHTS_0", "_BULGE", "_BULGE_N")
        private val DEEP_KEYS = arrayOf("_POSITION_DEEP", "_NORMAL_DEEP", "_COLOR_DEEP", "_MUSC_DEEP", "JOINTS_0", "WEIGHTS_0", "_BULGE_DEEP", "_BULGE_N_DEEP")
        private const val DARK = 0xFF15171D.toInt()

        /** Colour of one muscle under the given props (blinkK = blink phase 0..1). */
        fun muscleColor(p: BodyProps, m: Muscle, blinkK: Float): Int {
            var c = if (p.anatomy) m.color.toInt() else shade(p.colors[m.id] ?: p.defaultColor, m.shade)
            val inFocus = p.focusGroup == null || m.group == p.focusGroup
            if (p.blink != null) {
                c = if (m.id == p.blink) lerpColor(p.defaultColor, p.blinkColor, blinkK) else lerpColor(p.defaultColor, DARK, 0.55f)
            }
            if (!inFocus) c = lerpColor(c, DARK, 0.78f)
            else if (p.dimOthers && p.colors[m.id] == null) c = lerpColor(c, DARK, 0.5f)
            if (p.selected != null) {
                c = if (m.id == p.selected) lerpColor(c, 0xFFFFFFFF.toInt(), 0.25f) else lerpColor(c, DARK, 0.4f)
            }
            return c
        }

        /** lightness steps of a status colour by [Muscle.shade], so muscles that touch never share the exact colour */
        private val SHADE_K = floatArrayOf(0f, 0.16f, -0.16f, 0.3f, -0.28f)

        fun shade(c: Int, s: Int): Int {
            val k = SHADE_K[s.coerceIn(0, SHADE_K.size - 1)]
            return if (k >= 0) lerpColor(c, 0xFFFFFFFF.toInt(), k) else lerpColor(c, 0xFF000000.toInt(), -k)
        }

        fun lerpColor(a: Int, b: Int, k: Float): Int {
            fun ch(s: Int) = ((((a shr s) and 0xFF) * (1 - k) + ((b shr s) and 0xFF) * k).toInt() and 0xFF) shl s
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }
    }
}

/** CPU copy of the mesh for tap picking: positions and the muscle index per vertex. */
class PickMesh private constructor(
    private val pos: List<FloatArray>,
    private val mus: List<ByteArray>,
    private val idx: List<ShortArray>,
    /** bytes per vertex in [mus] (_MUSC is x index, y amount, z border distance, w unused) */
    private val stride: List<Int>,
) {
    /** Muscle index of the nearest triangle the ray hits, or null. */
    fun raycast(o: FloatArray, d: FloatArray): Int? {
        var bestT = Float.MAX_VALUE
        var best = -1
        for (c in pos.indices) {
            val p = pos[c]; val ix = idx[c]; val mu = mus[c]; val st = stride[c]
            var i = 0
            while (i < ix.size) {
                val a = ix[i].toInt() and 0xFFFF
                val b = ix[i + 1].toInt() and 0xFFFF
                val v3 = ix[i + 2].toInt() and 0xFFFF
                val t = rayTri(o, d, p, a * 3, b * 3, v3 * 3)
                if (t > 0f && t < bestT) {
                    bestT = t
                    // the triangle's muscle: the first vertex that is clearly muscle
                    best = 255
                    for (v in intArrayOf(a, b, v3)) {
                        val id = mu[v * st].toInt() and 0xFF
                        val amount = mu[v * st + 1].toInt() and 0xFF
                        if (id != 255 && amount > 40) { best = id; break }
                    }
                }
                i += 3
            }
        }
        return if (best in 0 until 255) best else null
    }

    /** Möller–Trumbore; returns the distance along the ray or -1. */
    private fun rayTri(o: FloatArray, d: FloatArray, p: FloatArray, a: Int, b: Int, c: Int): Float {
        val e1x = p[b] - p[a]; val e1y = p[b + 1] - p[a + 1]; val e1z = p[b + 2] - p[a + 2]
        val e2x = p[c] - p[a]; val e2y = p[c + 1] - p[a + 1]; val e2z = p[c + 2] - p[a + 2]
        val px = d[1] * e2z - d[2] * e2y
        val py = d[2] * e2x - d[0] * e2z
        val pz = d[0] * e2y - d[1] * e2x
        val det = e1x * px + e1y * py + e1z * pz
        if (abs(det) < 1e-12f) return -1f
        val inv = 1f / det
        val tx = o[0] - p[a]; val ty = o[1] - p[a + 1]; val tz = o[2] - p[a + 2]
        val u = (tx * px + ty * py + tz * pz) * inv
        if (u < 0f || u > 1f) return -1f
        val qx = ty * e1z - tz * e1y
        val qy = tz * e1x - tx * e1z
        val qz = tx * e1y - ty * e1x
        val v = (d[0] * qx + d[1] * qy + d[2] * qz) * inv
        if (v < 0f || u + v > 1f) return -1f
        return (e2x * qx + e2y * qy + e2z * qz) * inv
    }

    companion object {
        private var surface: PickMesh? = null
        private var deep: PickMesh? = null

        fun get(context: Context, deepLayer: Boolean): PickMesh = synchronized(this) {
            (if (deepLayer) deep else surface) ?: run {
                val meshes = Glb.load(context)
                val pk = if (deepLayer) "_POSITION_DEEP" else "POSITION"
                val mk = if (deepLayer) "_MUSC_DEEP" else "_MUSC"
                PickMesh(meshes.map { it.floats(pk) }, meshes.map { it.bytes(mk) }, meshes.map { it.indices }, meshes.map { it.attrs.getValue(mk).size })
                    .also { if (deepLayer) deep = it else surface = it }
            }
        }
    }
}
