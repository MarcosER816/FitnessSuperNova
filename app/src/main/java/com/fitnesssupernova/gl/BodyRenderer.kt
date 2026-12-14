package com.fitnesssupernova.gl

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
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
    /** muscles drawn highlighted while the rest is dimmed (e.g. muscle editor) */
    val dimOthers: Boolean = false,
)

/** One drawn ellipsoid. */
class Instance(
    val muscleId: String,
    val group: MuscleGroup,
    val deep: Boolean,
    val cx: Float, val cy: Float, val cz: Float,
    val sx: Float, val sy: Float, val sz: Float,
    val rot: FloatArray, // 4x4 rotation
) {
    val model = FloatArray(16).also { m ->
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, cx, cy, cz)
        val t = FloatArray(16)
        Matrix.multiplyMM(t, 0, m, 0, rot, 0)
        Matrix.scaleM(t, 0, sx, sy, sz)
        System.arraycopy(t, 0, m, 0, 16)
    }
    val rot3 = floatArrayOf(rot[0], rot[1], rot[2], rot[4], rot[5], rot[6], rot[8], rot[9], rot[10])

    /** distance along the ray to the ellipsoid surface, or -1 */
    fun intersect(o: FloatArray, d: FloatArray): Float {
        // into local space: S^-1 R^T (p - c)
        val px = o[0] - cx; val py = o[1] - cy; val pz = o[2] - cz
        fun local(x: Float, y: Float, z: Float, out: FloatArray) {
            out[0] = (rot[0] * x + rot[1] * y + rot[2] * z) / sx
            out[1] = (rot[4] * x + rot[5] * y + rot[6] * z) / sy
            out[2] = (rot[8] * x + rot[9] * y + rot[10] * z) / sz
        }
        val lo = FloatArray(3); val ld = FloatArray(3)
        local(px, py, pz, lo); local(d[0], d[1], d[2], ld)
        val a = ld[0] * ld[0] + ld[1] * ld[1] + ld[2] * ld[2]
        val b = 2 * (lo[0] * ld[0] + lo[1] * ld[1] + lo[2] * ld[2])
        val c = lo[0] * lo[0] + lo[1] * lo[1] + lo[2] * lo[2] - 1
        val disc = b * b - 4 * a * c
        if (disc < 0) return -1f
        val t = (-b - sqrt(disc)) / (2 * a)
        return if (t > 0) t else -1f
    }
}

object BodyModel {
    val instances: List<Instance> by lazy {
        val out = ArrayList<Instance>()
        MuscleCatalog.muscles.forEach { m ->
            m.parts.forEach { p ->
                out += make(m.id, m.group, m.deep, p.x, p.y, p.z, p.rx, p.ry, p.rz, p.ax, p.ay, p.az)
                if (m.mirror) out += make(m.id, m.group, m.deep, -p.x, p.y, p.z, p.rx, p.ry, p.rz, p.ax, -p.ay, -p.az)
            }
        }
        out
    }

    private fun make(id: String, g: MuscleGroup, deep: Boolean, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, ax: Float, ay: Float, az: Float): Instance {
        val r = FloatArray(16)
        Matrix.setIdentityM(r, 0)
        Matrix.rotateM(r, 0, az, 0f, 0f, 1f)
        Matrix.rotateM(r, 0, ay, 0f, 1f, 0f)
        Matrix.rotateM(r, 0, ax, 1f, 0f, 0f)
        return Instance(id, g, deep, x, y, z, rx, ry, rz, r)
    }

    fun groupCenter(g: MuscleGroup): FloatArray {
        val list = instances.filter { it.group == g }
        return floatArrayOf(0f, list.map { it.cy }.average().toFloat(), list.map { it.cz }.average().toFloat())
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
        return abs(yaw - gYaw) + abs(pitch - gPitch) + abs(dist - gDist) + abs(ty - gty) + abs(tz - gtz) > 0.001f
    }

    fun eye(): FloatArray = floatArrayOf(
        tx + dist * cos(pitch) * sin(yaw),
        ty + dist * sin(pitch),
        tz + dist * cos(pitch) * cos(yaw),
    )
}

class BodyRenderer(private val context: Context) : GLSurfaceView.Renderer {
    @Volatile var props = BodyProps()
    val camera = Camera()
    private val lock = Any()
    var view: GLSurfaceView? = null

    private var program = 0
    private val meshes = HashMap<String, GpuMesh>()
    private val proj = FloatArray(16)
    private val viewM = FloatArray(16)
    private val vp = FloatArray(16)
    private val mvp = FloatArray(16)
    private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val ident3 = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    @Volatile private var width = 1
    @Volatile private var height = 1

    private class GpuMesh(val vbo: Int, val nbo: Int, val ibo: Int, val count: Int)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = buildProgram(VS, FS)
        meshes.clear()
        Glb.load(context).forEach { (name, m) -> meshes[name] = upload(m) }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glFrontFace(GLES20.GL_CW)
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

    override fun onDrawFrame(gl: GL10?) {
        val p = props
        val animating: Boolean
        val eye: FloatArray
        synchronized(lock) {
            animating = camera.step(0.16f)
            computeMatrices()
            eye = camera.eye()
        }
        val bg = p.background
        GLES20.glClearColor(((bg shr 16) and 0xFF) / 255f, ((bg shr 8) and 0xFF) / 255f, (bg and 0xFF) / 255f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)
        val uMVP = GLES20.glGetUniformLocation(program, "uMVP")
        val uModel = GLES20.glGetUniformLocation(program, "uModel")
        val uRot = GLES20.glGetUniformLocation(program, "uRot")
        val uScale = GLES20.glGetUniformLocation(program, "uScale")
        val uColor = GLES20.glGetUniformLocation(program, "uColor")
        val uEye = GLES20.glGetUniformLocation(program, "uEye")
        GLES20.glUniform3f(uEye, eye[0], eye[1], eye[2])

        // skin
        meshes["body"]?.let { m ->
            GLES20.glUniformMatrix4fv(uMVP, 1, false, vp, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, ident, 0)
            GLES20.glUniformMatrix3fv(uRot, 1, false, ident3, 0)
            GLES20.glUniform3f(uScale, 1f, 1f, 1f)
            val dim = p.focusGroup != null
            GLES20.glUniform4f(uColor, 0.2f, 0.22f, 0.27f, 1f)
            if (dim) GLES20.glUniform4f(uColor, 0.13f, 0.14f, 0.17f, 1f)
            draw(m)
        }

        val sphere = meshes["sphere"] ?: return
        val t = SystemClock.uptimeMillis() / 1000.0
        val blinkK = (0.5 + 0.5 * sin(t * 2 * PI * 1.4)).toFloat()
        val transparent = ArrayList<Pair<Instance, FloatArray>>()
        for (inst in BodyModel.instances) {
            val inFocus = p.focusGroup == null || inst.group == p.focusGroup
            if (inst.deep && p.focusGroup != inst.group) continue
            var c = p.colors[inst.muscleId] ?: p.defaultColor
            var a = 1f
            if (p.blink != null) {
                if (inst.muscleId == p.blink) c = lerpColor(p.defaultColor, p.blinkColor, blinkK) else { c = p.defaultColor; a = 0.35f }
            }
            if (!inFocus) a = 0.12f
            if (p.dimOthers && p.colors[inst.muscleId] == null && inFocus) a = minOf(a, 0.55f)
            if (p.selected != null && inst.muscleId != p.selected && inFocus) c = lerpColor(c, 0xFF000000.toInt(), 0.35f)
            if (p.selected != null && inst.muscleId == p.selected) c = lerpColor(c, 0xFFFFFFFF.toInt(), 0.25f)
            val rgba = floatArrayOf(((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f, a)
            if (a < 1f) transparent += inst to rgba else drawInstance(inst, rgba, sphere, uMVP, uModel, uRot, uScale, uColor)
        }
        if (transparent.isNotEmpty()) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            transparent.forEach { (inst, rgba) -> drawInstance(inst, rgba, sphere, uMVP, uModel, uRot, uScale, uColor) }
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
        if (animating || p.blink != null) view?.requestRender()
    }

    private fun drawInstance(inst: Instance, rgba: FloatArray, m: GpuMesh, uMVP: Int, uModel: Int, uRot: Int, uScale: Int, uColor: Int) {
        Matrix.multiplyMM(mvp, 0, vp, 0, inst.model, 0)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, inst.model, 0)
        GLES20.glUniformMatrix3fv(uRot, 1, false, inst.rot3, 0)
        GLES20.glUniform3f(uScale, inst.sx, inst.sy, inst.sz)
        GLES20.glUniform4f(uColor, rgba[0], rgba[1], rgba[2], rgba[3])
        draw(m)
    }

    private fun draw(m: GpuMesh) {
        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        val aNor = GLES20.glGetAttribLocation(program, "aNormal")
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, m.vbo)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, m.nbo)
        GLES20.glEnableVertexAttribArray(aNor)
        GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.ibo)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.count, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    // ---------- camera control (UI thread) ----------
    fun rotate(dx: Float, dy: Float) = synchronized(lock) {
        // drag right → body turns right (camera orbits left); drag down → see from above
        camera.gYaw += dx * 0.008f
        camera.gPitch = (camera.gPitch - dy * 0.006f).coerceIn(-1.2f, 1.2f)
        camera.yaw = camera.gYaw; camera.pitch = camera.gPitch
    }

    fun zoom(factor: Float) = synchronized(lock) {
        camera.gDist = (camera.gDist / factor).coerceIn(0.5f, 5f)
        camera.dist = camera.gDist
    }

    fun focus(group: MuscleGroup?, keepYaw: Boolean = false) = synchronized(lock) {
        if (group == null) {
            camera.gtx = 0f; camera.gty = 0.92f; camera.gtz = 0f; camera.gDist = 3.2f
            if (!keepYaw) { camera.gPitch = 0.08f }
        } else {
            val c = BodyModel.groupCenter(group)
            camera.gtx = 0f; camera.gty = c[1]; camera.gtz = c[2]
            val list = BodyModel.instances.filter { it.group == group }
            val span = (list.maxOf { it.cy + it.sy } - list.minOf { it.cy - it.sy }).coerceAtLeast(0.25f)
            camera.gDist = (span * 2.6f + 0.35f).coerceIn(0.8f, 2.6f)
            if (!keepYaw) {
                val back = group == MuscleGroup.BACK
                val curYaw = camera.yaw
                // turn the shortest way to face the group
                val target = if (back) PI.toFloat() else 0f
                var diff = ((target - curYaw) % (2 * PI.toFloat()))
                if (diff > PI) diff -= 2 * PI.toFloat()
                if (diff < -PI) diff += 2 * PI.toFloat()
                camera.gYaw = curYaw + diff
                camera.gPitch = 0.1f
            }
        }
    }

    fun setYaw(y: Float) = synchronized(lock) { camera.gYaw = y }

    /** Returns the muscle id under a tap at view coordinates, honouring focus rules. */
    fun pick(x: Float, y: Float, filter: (Instance) -> Boolean): String? {
        val inv = FloatArray(16)
        synchronized(lock) {
            computeMatrices()
            if (!Matrix.invertM(inv, 0, vp, 0)) return null
        }
        val nx = 2f * x / width - 1f
        val ny = 1f - 2f * y / height
        fun unproject(z: Float): FloatArray {
            val v = floatArrayOf(nx, ny, z, 1f)
            val r = FloatArray(4)
            Matrix.multiplyMV(r, 0, inv, 0, v, 0)
            return floatArrayOf(r[0] / r[3], r[1] / r[3], r[2] / r[3])
        }
        val near = unproject(-1f); val far = unproject(1f)
        val d = floatArrayOf(far[0] - near[0], far[1] - near[1], far[2] - near[2])
        val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
        d[0] /= len; d[1] /= len; d[2] /= len
        val p = props
        var best: Instance? = null
        var bestT = Float.MAX_VALUE
        for (inst in BodyModel.instances) {
            if (inst.deep && p.focusGroup != inst.group) continue
            if (!filter(inst)) continue
            val t = inst.intersect(near, d)
            if (t in 0f..bestT) { bestT = t; best = inst }
        }
        return best?.muscleId
    }

    // ---------- GL helpers ----------
    private fun upload(m: MeshData): GpuMesh {
        val ids = IntArray(3)
        GLES20.glGenBuffers(3, ids, 0)
        fun fbuf(a: FloatArray) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(a).also { it.position(0) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.positions.size * 4, fbuf(m.positions), GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[1])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.normals.size * 4, fbuf(m.normals), GLES20.GL_STATIC_DRAW)
        val sb = ByteBuffer.allocateDirect(m.indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(m.indices).also { it.position(0) }
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[2])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.indices.size * 2, sb, GLES20.GL_STATIC_DRAW)
        return GpuMesh(ids[0], ids[1], ids[2], m.indices.size)
    }

    private fun buildProgram(vs: String, fs: String): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) error("Shader error: " + GLES20.glGetShaderInfoLog(s))
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        fun lerpColor(a: Int, b: Int, k: Float): Int {
            fun ch(s: Int) = ((((a shr s) and 0xFF) * (1 - k) + ((b shr s) and 0xFF) * k).toInt() and 0xFF) shl s
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }

        private const val VS = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform mat3 uRot;
            uniform vec3 uScale;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            varying vec3 vN;
            varying vec3 vW;
            void main() {
                vW = (uModel * vec4(aPos, 1.0)).xyz;
                vN = uRot * (aNormal / uScale);
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """
        private const val FS = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uEye;
            varying vec3 vN;
            varying vec3 vW;
            void main() {
                vec3 n = normalize(vN);
                vec3 v = normalize(uEye - vW);
                vec3 l1 = normalize(vec3(0.4, 0.8, 0.9));
                vec3 l2 = normalize(vec3(-0.6, 0.3, -0.8));
                float d = max(dot(n, l1), 0.0) * 0.7 + max(dot(n, l2), 0.0) * 0.3 + 0.28;
                float rim = pow(1.0 - max(dot(n, v), 0.0), 2.5) * 0.3;
                vec3 h = normalize(l1 + v);
                float spec = pow(max(dot(n, h), 0.0), 24.0) * 0.22;
                gl_FragColor = vec4(uColor.rgb * d + vec3(rim + spec), uColor.a);
            }
        """
    }
}
