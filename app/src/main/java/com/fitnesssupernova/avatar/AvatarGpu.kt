package com.fitnesssupernova.avatar

import android.opengl.GLES30.*
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** What one view of the avatar shows (the page's opt, sel and cam). */
class ViewOpts {
    var layer = "muscle"
    /** where the light comes from, degrees (NaN: the page's default) */
    var lightAz = Float.NaN
    var lightEl = Float.NaN
    var fib = true
    var sh = true
    var eff = false
    var half = false
    var line = false
    var iso = false
    var breast = true
    var tone = .3f
    var fem = 0f
    var height = 180f
    /** a muscle is selected (shows through the skin) */
    var anySel = false
    var kg = false
    var w = 1
    var h = 1
    val cam = Cam()
}

class Cam(var az: Float = .5f, var el: Float = .05f, var dist: Float = 3.75f, var tx: Float = 0f, var ty: Float = .93f, var tz: Float = 0f) {
    fun set(o: Cam) { az = o.az; el = o.el; dist = o.dist; tx = o.tx; ty = o.ty; tz = o.tz }
    fun eye() = floatArrayOf(tx + dist * sin(az) * cos(el), ty + dist * sin(el), tz + dist * cos(az) * cos(el))
}

/**
 * The avatar on the GPU: the generator page's WebGL2 pipeline (40_gl.js, 45_skin.js, 50_scene.js) with OpenGL ES 3.0 and the same
 * shaders. Bones and fiber grid come in as data textures; transform feedback turns them into the posed core, muscles and skin;
 * the draw passes are the shadow map, the depth for ambient occlusion and its blur, the muscles, the floor and the skin or fat.
 * Must be used on the thread that holds the GL context.
 */
class AvatarGpu(private val m: AvatarMeta) {
    class Prog(val id: Int, val u: Map<String, Int>) {
        operator fun get(n: String) = u[n] ?: -1
    }

    class Part(val nv: Int, val n: Int, val nLow: Int, val prog: Prog?) {
        var out = 0; var vs = 0; var tf = 0
        val va = HashMap<Prog, Int>()
        var rg: IntArray? = null
        // skin only
        var v0 = 0; var ve = 0; var v3 = 0; var tmp = 0; var rows = 0; var nb = 0; var pos = 0
        var O0: FloatArray? = null; var bJ: IntArray? = null; var bW: FloatArray? = null
    }

    class Tex(val t: Int, val unit: Int, val w: Int, val h: Int)

    lateinit var pMus: Prog; lateinit var pCore: Prog; lateinit var pDepth: Prog; lateinit var pPick: Prog; lateinit var pMain: Prog
    lateinit var pAO: Prog; lateinit var pBlur: Prog; lateinit var pS0: Prog; lateinit var pS1: Prog; lateinit var pS3: Prog; lateinit var pSkin: Prog
    private lateinit var tB: Tex; private lateinit var tG: Tex; private lateinit var tP: Tex; private lateinit var tD: Tex
    private lateinit var txd: Tex; private lateinit var txf: Tex; private lateinit var txa: Tex
    lateinit var CORE: Part; lateinit var MUS: Part; lateinit var GRP: Part; lateinit var SKIN: Part
    private val parts = ArrayList<Part>()
    private var floorVA = 0
    private var shT = 0; private var shF = 0
    private class Screen(val w: Int, val h: Int, val aw: Int, val ah: Int, val z: Int, val zf: Int, val a: List<IntArray>)
    private var sc: Screen? = null
    var shDirty = true
    /** the layer and look the skin was last carried to */
    var skinFor = ""
    private var told = false
    private val vao = IntArray(1)

    /** log GL errors and what the skin passes produce (the debug demo turns it on) */
    var debug = false
    private fun check(tag: String) {
        if (!debug) return
        var e = glGetError()
        while (e != GL_NO_ERROR) { android.util.Log.w("Avatar", "GL error 0x${Integer.toHexString(e)} at $tag"); e = glGetError() }
    }
    /** min, max and NaNs of xyz in a buffer of [stride]-float records */
    private fun probe(tag: String, buf: Int, n: Int, stride: Int) {
        if (!debug) return
        glBindBuffer(GL_ARRAY_BUFFER, buf)
        val m = glMapBufferRange(GL_ARRAY_BUFFER, 0, n * stride * 4, GL_MAP_READ_BIT) as? ByteBuffer
        if (m == null) { android.util.Log.w("Avatar", "$tag: could not map"); check(tag); return }
        val f = m.order(ByteOrder.nativeOrder()).asFloatBuffer()
        val lo = FloatArray(4) { 1e9f }; val hi = FloatArray(4) { -1e9f }; var nan = 0
        for (i in 0 until n) for (k in 0 until 4) { val v = f.get(i * stride + k); if (v.isNaN()) nan++ else { lo[k] = minOf(lo[k], v); hi[k] = maxOf(hi[k], v) } }
        // the fat under the skin: q1.w of the skin passes holds min(t, .9) + whole millimetres of bust
        var fat = 0; var tMax = 0f; var tSum = 0.0
        if (stride == 8) for (i in 0 until n) { val w = f.get(i * 8 + 7); val t = w - kotlin.math.floor(w); if (t > .001f) fat++; tMax = maxOf(tMax, t); tSum += t }
        android.util.Log.i("Avatar", "$tag: lo=${lo.joinToString()} hi=${hi.joinToString()} nan=$nan fat>1mm=$fat/$n tMax=$tMax tMean=${tSum / n}")
        glUnmapBuffer(GL_ARRAY_BUFFER)
        glBindBuffer(GL_ARRAY_BUFFER, 0)
    }

    // ---------- programs and buffers ----------
    private fun program(name: String): Prog {
        val s = m.shaders[name] ?: error("no shader $name")
        val p = glCreateProgram()
        for ((t, src) in listOf(GL_VERTEX_SHADER to s.vs, GL_FRAGMENT_SHADER to s.fs)) {
            val sh = glCreateShader(t)
            glShaderSource(sh, m.glh + src)
            glCompileShader(sh)
            val ok = IntArray(1)
            glGetShaderiv(sh, GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) error("$name: " + glGetShaderInfoLog(sh))
            glAttachShader(p, sh)
        }
        s.tf?.let { glTransformFeedbackVaryings(p, it.toTypedArray(), GL_INTERLEAVED_ATTRIBS) }
        glLinkProgram(p)
        val ok = IntArray(1)
        glGetProgramiv(p, GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) error("$name: " + glGetProgramInfoLog(p))
        val n = IntArray(1)
        glGetProgramiv(p, GL_ACTIVE_UNIFORMS, n, 0)
        val u = HashMap<String, Int>()
        val size = IntArray(1); val type = IntArray(1)
        for (i in 0 until n[0]) {
            val nm = glGetActiveUniform(p, i, size, 0, type, 0)
            u[nm.replace("[0]", "")] = glGetUniformLocation(p, nm)
        }
        return Prog(p, u)
    }

    private fun gen(f: (Int, IntArray, Int) -> Unit): Int { val a = IntArray(1); f(1, a, 0); return a[0] }
    private fun newVao() = gen(::glGenVertexArrays)
    private fun newBuf() = gen(::glGenBuffers)

    private fun vbo(b: Buffer, bytes: Int, usage: Int = GL_STATIC_DRAW): Int {
        val id = newBuf()
        glBindBuffer(GL_ARRAY_BUFFER, id)
        glBufferData(GL_ARRAY_BUFFER, bytes, b, usage)
        return id
    }
    private fun vbo(b: FloatBuffer) = vbo(b.position(0), b.capacity() * 4)

    private fun attr(p: Prog, n: String, b: Int, s: Int, st: Int = 0, of: Int = 0) {
        val l = glGetAttribLocation(p.id, n)
        if (l < 0) return
        glBindBuffer(GL_ARRAY_BUFFER, b)
        glEnableVertexAttribArray(l)
        glVertexAttribPointer(l, s, GL_FLOAT, false, st, of)
    }

    private fun elements(idx: IntBuffer): Int {
        glBindVertexArray(0)
        val id = newBuf()
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, id)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, idx.capacity() * 4, idx.position(0), GL_STATIC_DRAW)
        return id
    }

    private fun dataTex(unit: Int, w: Int, h: Int): Tex {
        val t = gen(::glGenTextures)
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, t)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, w, h, 0, GL_RGBA, GL_FLOAT, null)
        texP(GL_NEAREST)
        return Tex(t, unit, w, h)
    }

    private fun texP(f: Int) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, f)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, f)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
    }

    private var scratch: FloatBuffer? = null
    private fun floats(a: FloatArray): FloatBuffer {
        var s = scratch
        if (s == null || s.capacity() < a.size) { s = direct(a.size); scratch = s }
        s.clear(); s.put(a); s.position(0)
        return s
    }

    private fun fillTex(t: Tex, a: FloatArray) {
        glActiveTexture(GL_TEXTURE0 + t.unit)
        glBindTexture(GL_TEXTURE_2D, t.t)
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, t.w, t.h, GL_RGBA, GL_FLOAT, floats(a))
    }

    /** a body part: source attributes -> computed once per pose into `out` (48 bytes a point) -> drawn by every pass */
    private fun part(prog: Prog, src: List<Triple<String, FloatBuffer, Int>>, row: FloatBuffer, col: FloatBuffer, idx: IntBuffer, low: IntBuffer?): Part {
        val nv = row.capacity()
        val o = Part(nv, idx.capacity(), (low ?: idx).capacity(), prog)
        val ib = elements(idx)
        val il = if (low != null) elements(low) else ib
        o.out = newBuf()
        glBindBuffer(GL_ARRAY_BUFFER, o.out)
        glBufferData(GL_ARRAY_BUFFER, nv * 48, null, GL_DYNAMIC_COPY)
        o.vs = newVao()
        glBindVertexArray(o.vs)
        for ((n, a, s) in src) attr(prog, n, vbo(a), s)
        glBindVertexArray(0)
        val br = vbo(row)
        val bc = vbo(col)
        for (p in listOf(pMain, pDepth, pPick)) {
            val v = newVao()
            glBindVertexArray(v)
            for (k in 0 until 3) attr(p, "a$k", o.out, 4, 48, k * 16)
            attr(p, "aRow", br, 1)
            attr(p, "aC", bc, 4)
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, if (p == pDepth) il else ib)
            o.va[p] = v
        }
        glBindVertexArray(0)
        o.tf = gen(::glGenTransformFeedbacks)
        return o
    }

    private fun runTF(o: Part) {
        val p = o.prog!!
        glUseProgram(p.id)
        if (p["uB"] >= 0) glUniform1i(p["uB"], 1)
        if (p["uG"] >= 0) glUniform1i(p["uG"], 2)
        if (p["uPar"] >= 0) glUniform1i(p["uPar"], 3)
        glBindVertexArray(o.vs)
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glEnable(GL_RASTERIZER_DISCARD)
        glBindTransformFeedback(GL_TRANSFORM_FEEDBACK, o.tf)
        glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, o.out)
        glBeginTransformFeedback(GL_POINTS)
        glDrawArrays(GL_POINTS, 0, o.nv)
        glEndTransformFeedback()
        glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0)
        glBindTransformFeedback(GL_TRANSFORM_FEEDBACK, 0)
        glDisable(GL_RASTERIZER_DISCARD)
        glBindVertexArray(0)
    }

    // ---------- building ----------
    /** everything on the GPU: programs, data textures, the parts from body.bin and the muscle mesh */
    fun build(body: Fsnb) {
        pMus = program("pMus"); pCore = program("pCore"); pDepth = program("pDepth"); pPick = program("pPick"); pMain = program("pMain")
        pAO = program("pAO"); pBlur = program("pBlur"); pS0 = program("pS0"); pS1 = program("pS1"); pS3 = program("pS3"); pSkin = program("pSkin")
        tB = dataTex(1, 3, m.NB); tG = dataTex(2, m.GW, m.NR); tP = dataTex(3, m.PW, m.NR); tD = dataTex(4, 2, m.NR)
        txd = dataTex(9, m.GW, m.NR); txf = dataTex(10, m.GW, m.NR); txa = dataTex(11, m.GW, m.NR)
        // the bones' body
        val cn = body.value("core", "n")!!.jsonPrimitive.int
        CORE = part(pCore, listOf(Triple("aP", body.floats("core", "aP"), 3), Triple("aN", body.floats("core", "aN"), 3),
            Triple("aJ", body.floats("core", "aJ"), 4), Triple("aW", body.floats("core", "aW"), 4)),
            fill(cn, -1f), body.floats("core", "aC"), body.ints("core", "I"), null)
        CORE.rg = body.value("core", "rg")!!.jsonArray.map { it.jsonPrimitive.int }.toIntArray()
        MUS = musclePart()
        parts.add(CORE); parts.add(MUS)
        GRP = gripPart()
        SKIN = skinPart(body)
        // the floor
        floorVA = newVao()
        val fb = vbo(direct(floatArrayOf(-2f, 0f, -2f, 1f, 2f, 0f, -2f, 1f, 2f, 0f, 2f, 1f, -2f, 0f, 2f, 1f)))
        val fnb = vbo(direct(floatArrayOf(0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f)))
        val fib = elements(ints(intArrayOf(0, 2, 1, 0, 3, 2)))
        glBindVertexArray(floorVA)
        attr(pMain, "a0", fb, 4); attr(pMain, "a1", fnb, 4); attr(pMain, "a2", fnb, 4)
        val r = glGetAttribLocation(pMain.id, "aRow")
        if (r >= 0) glDisableVertexAttribArray(r)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, fib)
        glBindVertexArray(0)
        shT = depthTex(m.SM, m.SM)
        shF = depthFB(shT)
    }

    /** the muscles' surfaces: a mesh per row of points along (u) and around (angle), placed by pMus from the fiber grid */
    private fun musclePart(): Part {
        var nvt = 0; var ni = 0; var nl = 0
        for (r in m.rows) { nvt += (r.nu + 1) * r.na; ni += r.nu * r.na * 6; nl += (r.nu / 2) * (r.na / 2) * 6 }
        val ua = FloatArray(nvt * 2); val rw = FloatArray(nvt); val I = IntArray(ni); val LO = IntArray(nl)
        var v = 0; var ii = 0; var li = 0
        for (r in m.rows) {
            val nu = r.nu; val na = r.na; val b0 = v
            for (i in 0..nu) {
                val t = i.toDouble() / nu
                val u = if (t < .5) .5 * Math.pow(2 * t, 1.12) else 1 - .5 * Math.pow(2 - 2 * t, 1.12)
                for (a in 0 until na) { ua[v * 2] = u.toFloat(); ua[v * 2 + 1] = ((a + .5) / na * 2 * Math.PI).toFloat(); rw[v] = r.i.toFloat(); v++ }
            }
            for (i in 0 until nu) for (a in 0 until na) {
                val p = b0 + i * na + a; val n = b0 + i * na + (a + 1) % na
                if (r.sg > 0) { I[ii++] = p; I[ii++] = n; I[ii++] = p + na; I[ii++] = n; I[ii++] = n + na; I[ii++] = p + na }
                else { I[ii++] = p; I[ii++] = p + na; I[ii++] = n; I[ii++] = n; I[ii++] = p + na; I[ii++] = n + na }
            }
            var i = 0
            while (i < nu) {
                var a = 0
                while (a < na) {
                    val p = b0 + i * na + a; val n = b0 + i * na + (a + 2) % na
                    LO[li++] = p; LO[li++] = p + 2 * na; LO[li++] = n; LO[li++] = n; LO[li++] = p + 2 * na; LO[li++] = n + 2 * na
                    a += 2
                }
                i += 2
            }
        }
        return part(pMus, listOf(Triple("aUA", direct(ua), 2), Triple("aRow", direct(rw), 1)), direct(rw), direct(FloatArray(nvt * 4)), ints(I), ints(LO))
    }

    /** the dumbbells, one in each hand, carried by the grip bones */
    private fun gripPart(): Part {
        val A = ArrayList<Float>(); val N = ArrayList<Float>(); val J = ArrayList<Float>(); val W = ArrayList<Float>(); val C = ArrayList<Float>(); val I = ArrayList<Int>()
        val n = 40
        val pr = arrayOf(floatArrayOf(-.098f, 0f), floatArrayOf(-.098f, .030f), floatArrayOf(-.094f, .035f), floatArrayOf(-.090f, .036f), floatArrayOf(-.066f, .050f), floatArrayOf(-.063f, .0505f),
            floatArrayOf(-.060f, .050f), floatArrayOf(-.0585f, .047f), floatArrayOf(-.058f, .016f), floatArrayOf(-.055f, .0125f), floatArrayOf(0f, .0145f), floatArrayOf(.055f, .0125f),
            floatArrayOf(.058f, .016f), floatArrayOf(.0585f, .047f), floatArrayOf(.060f, .050f), floatArrayOf(.063f, .0505f), floatArrayOf(.066f, .050f), floatArrayOf(.090f, .036f),
            floatArrayOf(.094f, .035f), floatArrayOf(.098f, .030f), floatArrayOf(.098f, 0f))
        val HU = m.HU; val HN = m.HN; val HL = m.HL; val G = m.GRIP
        for ((s, S) in listOf(1f to "L", -1f to "R")) {
            val b = m.bone["grip$S"]!!.toFloat()
            for (k in 0 until pr.size - 1) {
                val (a0, r0) = pr[k].let { it[0] to it[1] }; val (a1, r1) = pr[k + 1].let { it[0] to it[1] }
                val o = A.size / 3
                val dn = norm(floatArrayOf(-(r1 - r0), a1 - a0, 0f))
                val st = abs(a0 + a1) < .111f
                for ((a, r) in listOf(a0 to r0, a1 to r1)) for (i in 0 until n) {
                    val t = i.toDouble() / n * 2 * Math.PI
                    val d = FloatArray(3) { (HU[it] * cos(t) + HN[it] * sin(t)).toFloat() }
                    val p = FloatArray(3) { G[it] + HL[it] * a + d[it] * r }
                    A.add(p[0] * s); A.add(p[1]); A.add(p[2])
                    val nn = FloatArray(3) { HL[it] * dn[0] + d[it] * dn[1] }
                    N.add(nn[0] * s); N.add(nn[1]); N.add(nn[2])
                    J.addAll(listOf(b, 0f, 0f, 0f)); W.addAll(listOf(1f, 0f, 0f, 0f))
                    if (st) C.addAll(listOf(.16f, .16f, .17f, 0f)) else C.addAll(listOf(.030f, .030f, .034f, 0f))
                }
                for (i in 0 until n) { val p = o + i; val q = o + (i + 1) % n; I.addAll(listOf(p, q, p + n, q, q + n, p + n)) }
            }
        }
        return part(pCore, listOf(Triple("aP", direct(A.toFloatArray()), 3), Triple("aN", direct(N.toFloatArray()), 3), Triple("aJ", direct(J.toFloatArray()), 4),
            Triple("aW", direct(W.toFloatArray()), 4)), fill(A.size / 3, -1f), direct(C.toFloatArray()), ints(I.toIntArray()), null)
    }

    private val SKA = linkedMapOf("aP" to 3, "aN" to 3, "aE" to 3, "aNs" to 3, "aJ" to 4, "aW" to 4, "aI" to 4, "aI2" to 4, "aG" to 4, "aG2" to 4, "aF" to 4, "aBr" to 4, "aFf" to 4, "aZ" to 3)

    /** the skin: one surface over the whole body, carried by bones and muscles (pS0), smoothed (pS1) and finished (pS3) */
    private fun skinPart(d: Fsnb): Part {
        val n = d.value("skin", "n")!!.jsonPrimitive.int
        val T = d.ints("skin", "T")
        val o = Part(n, T.capacity(), T.capacity(), null)
        o.rows = (n + m.SW - 1) / m.SW
        o.rg = d.value("skin", "rg")!!.jsonArray.map { it.jsonPrimitive.int }.toIntArray()
        o.O0 = d.floatArray("skin", "O0"); o.bW = d.floatArray("skin", "bW")
        o.bJ = d.ints("skin", "bJ").let { b -> IntArray(b.capacity()) { b.get(it) } }
        o.v0 = newVao()
        glBindVertexArray(o.v0)
        for ((k, s) in SKA) attr(pS0, k, vbo(d.floats("skin", k)), s)
        o.ve = newVao()
        o.v3 = newVao()
        glBindVertexArray(o.v3)
        attr(pS3, "aSi", vbo(d.floats("skin", "aSi")), 4)
        attr(pS3, "aSb", vbo(d.floats("skin", "aSb")), 2)
        glBindVertexArray(0)
        val size = m.SW * o.rows * 32
        o.tmp = newBuf(); glBindBuffer(GL_ARRAY_BUFFER, o.tmp); glBufferData(GL_ARRAY_BUFFER, size, null, GL_DYNAMIC_COPY)
        o.out = newBuf(); glBindBuffer(GL_ARRAY_BUFFER, o.out); glBufferData(GL_ARRAY_BUFFER, n * 48, null, GL_DYNAMIC_COPY)
        o.nb = gen(::glGenTextures)
        glActiveTexture(GL_TEXTURE7); glBindTexture(GL_TEXTURE_2D, o.nb)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, m.SW * 2, o.rows, 0, GL_RGBA, GL_FLOAT, d.floats("skin", "NB4").position(0))
        texP(GL_NEAREST)
        // one layer: OpenGL ES 3.0 fills a texture from a buffer only with texSubImage3D
        o.pos = gen(::glGenTextures)
        glBindTexture(GL_TEXTURE_2D_ARRAY, o.pos)
        glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA32F, m.SW * 2, o.rows, 1, 0, GL_RGBA, GL_FLOAT, null)
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
        val ib = elements(T)
        val q = vbo(d.floats("skin", "aQ"))
        val c = vbo(d.floats("skin", "aC"))
        for (p in listOf(pSkin, pDepth)) {
            val v = newVao()
            glBindVertexArray(v)
            attr(p, "a0", o.out, 4, 48, 0); attr(p, "a1", o.out, 4, 48, 16); attr(p, "aQ", q, 3); attr(p, "aC", c, 4)
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ib)
            o.va[p] = v
        }
        glBindVertexArray(0)
        o.tf = gen(::glGenTransformFeedbacks)
        return o
    }

    // ---------- per pose ----------
    private var paSet = false

    /** bones and fiber grid in, then the core, muscles (and dumbbells) are posed */
    /** the equipment of a movement: boxes and cylinders placed on the CPU (AvatarSim.propUpdate) */
    var PROP: Part? = null
        private set
    private var propOf: AvatarSim.Props? = null
    fun setProps(P: AvatarSim.Props?) {
        if (P === propOf) { P?.let { updateProps(it) }; return }
        propOf = P
        PROP?.let { o -> glDeleteBuffers(1, intArrayOf(o.out), 0); o.va.values.forEach { glDeleteVertexArrays(1, intArrayOf(it), 0) }; o.rows.takeIf { it != 0 }?.let { glDeleteBuffers(1, intArrayOf(it), 0) }; o.tmp.takeIf { it != 0 }?.let { glDeleteBuffers(1, intArrayOf(it), 0) }; o.nb.takeIf { it != 0 }?.let { glDeleteBuffers(1, intArrayOf(it), 0) } }
        PROP = null
        if (P == null) return
        val nv = P.nv
        val o = Part(nv, nv, nv, null)
        o.out = newBuf(); glBindBuffer(GL_ARRAY_BUFFER, o.out); glBufferData(GL_ARRAY_BUFFER, nv * 48, null, GL_DYNAMIC_DRAW)
        o.rows = vbo(fill(nv, -1f)); o.tmp = vbo(direct(P.C))
        o.nb = elements(ints(IntArray(nv) { it }))
        for (p in listOf(pMain, pDepth, pPick)) {
            val v = newVao(); glBindVertexArray(v)
            for (k in 0 until 3) attr(p, "a$k", o.out, 4, 48, k * 16)
            attr(p, "aRow", o.rows, 1); attr(p, "aC", o.tmp, 4)
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, o.nb)
            o.va[p] = v
        }
        glBindVertexArray(0)
        PROP = o
        updateProps(P)
    }
    private fun updateProps(P: AvatarSim.Props) {
        val o = PROP ?: return
        glBindBuffer(GL_ARRAY_BUFFER, o.out); glBufferSubData(GL_ARRAY_BUFFER, 0, P.D.size * 4, direct(P.D))
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        shDirty = true
    }

    fun updateBody(f: AvatarFrame, kg: Boolean) {
        skinFor = ""
        if (!paSet) { fillTex(tP, f.PA); paSet = true }
        fillTex(tB, f.BM)
        fillTex(tG, f.GRID)
        for (o in parts) runTF(o)
        if (kg) runTF(GRP)
        check("updateBody"); probe("core out", CORE.out, CORE.nv, 12); probe("mus out", MUS.out, MUS.nv, 12)
        shDirty = true
    }

    /** live values of the muscles: activation, strain, state, colour */
    fun pushRows(dyn: FloatArray) = fillTex(tD, dyn)

    /** carry the skin to the current pose and build (updateSkin in 45_skin.js; the CPU half is done by the caller) */
    fun updateSkin(f: AvatarFrame, U: SkinU) {
        val o = SKIN
        val df = U.uDf[0]
        fillTex(txd, f.DEL); fillTex(txf, f.FAT); if (df > 0) fillTex(txa, f.ACD)
        glEnable(GL_RASTERIZER_DISCARD)
        fun run(va: Int, buf: Int) {
            glBindVertexArray(va)
            glBindBuffer(GL_ARRAY_BUFFER, 0)
            glBindTransformFeedback(GL_TRANSFORM_FEEDBACK, o.tf)
            glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, buf)
            glBeginTransformFeedback(GL_POINTS)
            glDrawArrays(GL_POINTS, 0, o.nv)
            glEndTransformFeedback()
            glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0)
            glBindTransformFeedback(GL_TRANSFORM_FEEDBACK, 0)
        }
        fun load() {
            glActiveTexture(GL_TEXTURE7)
            glBindTexture(GL_TEXTURE_2D_ARRAY, o.pos)
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, o.tmp)
            glTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, 0, m.SW * 2, o.rows, 1, GL_RGBA, GL_FLOAT, 0)
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0)
        }
        val u0 = pS0
        glUseProgram(u0.id)
        glUniform1i(u0["uB"], 1); glUniform1i(u0["uD"], 9); glUniform1i(u0["uF"], 10); glUniform1i(u0["uA"], 11)
        glUniform2fv(u0["uDf"], 1, U.uDf, 0); glUniform1f(u0["uFat"], U.uFat); glUniform1f(u0["uEv"], U.uEv); glUniform3fv(u0["uFc"], 1, U.uFc, 0)
        glUniform1f(u0["uFem"], U.uFem); glUniform1f(u0["uPush"], U.uPush); glUniform2fv(u0["uBust"], 1, U.uBust, 0); glUniform2fv(u0["uPl"], 1, U.uPl, 0)
        glUniform4fv(u0["uBend"], 1, U.uBend, 0); glUniform4fv(u0["uBend2"], 1, U.uBend2, 0)
        check("skin uniforms")
        if (debug && !told) {
            told = true
            val mx = IntArray(1); glGetIntegerv(GL_MAX_VERTEX_ATTRIBS, mx, 0)
            android.util.Log.i("Avatar", "skin: max attribs ${mx[0]}, pS0 attributes ${SKA.keys.joinToString { "$it@" + glGetAttribLocation(u0.id, it) }}, " +
                "uFc ${U.uFc.joinToString()}@${u0["uFc"]} uFem ${U.uFem}@${u0["uFem"]} uFat ${U.uFat}@${u0["uFat"]}")
        }
        run(o.v0, o.tmp); check("pS0"); probe("pS0 tmp", o.tmp, o.nv, 8); load(); check("load")
        bind(8, o.nb)
        val u = pS1
        glUseProgram(u.id)
        glUniform1i(u["uT"], 7); glUniform1i(u["uNb"], 8)
        for (s in U.steps) {
            val k = s[0].toInt()
            if (k == 1) { glUniform1f(u["uOff"], U.uOff); glUniform3fv(u["uSag"], 1, U.uSag, 0) }
            glUniform1i(u["uStep"], k); glUniform2f(u["uK"], s[1], s[2])
            run(o.ve, o.tmp); load()
        }
        check("pS1"); probe("pS1 tmp", o.tmp, o.nv, 8)
        glUseProgram(pS3.id)
        glUniform1i(pS3["uT"], 7); glUniform1i(pS3["uNb"], 8)
        run(o.v3, o.out)
        glBindVertexArray(0)
        glDisable(GL_RASTERIZER_DISCARD)
        check("pS3"); probe("pS3 out", o.out, o.nv, 12)
        shDirty = true
    }

    // ---------- drawing ----------
    private fun depthTex(w: Int, h: Int): Int {
        val t = gen(::glGenTextures)
        glActiveTexture(GL_TEXTURE7)
        glBindTexture(GL_TEXTURE_2D, t)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, w, h, 0, GL_DEPTH_COMPONENT, GL_UNSIGNED_INT, null)
        texP(GL_NEAREST)
        return t
    }

    private fun depthFB(t: Int): Int {
        val f = gen(::glGenFramebuffers)
        glBindFramebuffer(GL_FRAMEBUFFER, f)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, t, 0)
        glDrawBuffers(1, intArrayOf(GL_NONE), 0)
        glReadBuffer(GL_NONE)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        return f
    }

    private fun screenBuffers(w: Int, h: Int) {
        val aw = Math.ceil((w / m.AOS).toDouble()).toInt(); val ah = Math.ceil((h / m.AOS).toDouble()).toInt()
        val s = sc
        if (s != null && s.w == w && s.h == h && s.aw == aw) return
        if (s != null) {
            glDeleteTextures(1, intArrayOf(s.z), 0); glDeleteFramebuffers(1, intArrayOf(s.zf), 0)
            for (q in s.a) { glDeleteTextures(1, intArrayOf(q[0]), 0); glDeleteFramebuffers(1, intArrayOf(q[1]), 0) }
        }
        fun col(): IntArray {
            val t = gen(::glGenTextures)
            glActiveTexture(GL_TEXTURE7); glBindTexture(GL_TEXTURE_2D, t)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, aw, ah, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
            texP(GL_LINEAR)
            val f = gen(::glGenFramebuffers)
            glBindFramebuffer(GL_FRAMEBUFFER, f)
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, t, 0)
            return intArrayOf(t, f)
        }
        val z = depthTex(aw, ah)
        sc = Screen(w, h, aw, ah, z, depthFB(z), listOf(col(), col()))
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }

    private fun bind(u: Int, t: Int) { glActiveTexture(GL_TEXTURE0 + u); glBindTexture(GL_TEXTURE_2D, t) }

    private fun drawPart(o: Part, p: Prog, fem: Float) {
        glBindVertexArray(o.va[p] ?: return)
        var a = 0
        var c = if (p == pDepth) o.nLow else o.n
        o.rg?.let { rg -> if (fem > .5f) { a = rg[0]; c = rg[1] + rg[2] } else c = rg[0] + rg[1] } // hair (rg[3]) is never drawn
        glDrawElements(GL_TRIANGLES, c, GL_UNSIGNED_INT, a * 4)
    }

    fun lightDir(v: ViewOpts): FloatArray {
        val a = Math.toRadians((if (v.lightAz.isNaN()) m.lightAz else v.lightAz).toDouble()) + v.cam.az; val e = Math.toRadians((if (v.lightEl.isNaN()) m.lightEl else v.lightEl).toDouble())
        return floatArrayOf((sin(a) * cos(e)).toFloat(), sin(e).toFloat(), (cos(a) * cos(e)).toFloat())
    }

    private fun lightVP(v: ViewOpts): FloatArray {
        val L = lightDir(v); val H = v.height / 180f
        val c = floatArrayOf(0f, .95f * H, 0f); val r = 1.28f * H
        val e = FloatArray(3) { c[it] + L[it] * 3.2f }
        return Mat.mul(Mat.ortho(-r, r, -r, r, .5f, 6.5f), Mat.look(e, c, if (abs(L[1]) > .95f) floatArrayOf(0f, 0f, 1f) else floatArrayOf(0f, 1f, 0f)))
    }

    fun viewProj(v: ViewOpts): FloatArray {
        val c = v.cam
        return Mat.mul(Mat.persp(m.FOV, v.w.toFloat() / v.h, m.NEAR, m.FARZ), Mat.look(c.eye(), floatArrayOf(c.tx, c.ty, c.tz), floatArrayOf(0f, 1f, 0f)))
    }

    private fun tone(t: Float) = ramp(m.tones, t)
    private fun ramp(T: List<FloatArray>, t: Float): FloatArray {
        val x = t.coerceIn(0f, 1f) * (T.size - 1); val i = minOf(x.toInt(), T.size - 2); val k = x - i
        return FloatArray(3) { T[i][it] + (T[i + 1][it] - T[i][it]) * k }
    }

    fun tissue(v: ViewOpts) = v.breast && v.fem > .5f && !v.line && (v.layer == "muscle" || v.half)

    private fun drawSkin(v: ViewOpts, VP: FloatArray, LVP: FloatArray, kind: String, veil: Boolean, tis: Boolean) {
        val u = pSkin
        glUseProgram(u.id)
        bind(5, shT); bind(6, sc!!.a[0][0])
        glUniformMatrix4fv(u["uVP"], 1, false, VP, 0); glUniformMatrix4fv(u["uLVP"], 1, false, LVP, 0)
        glUniform1i(u["uSh"], 5); glUniform1i(u["uAO"], 6)
        glUniform1i(u["uMode"], when (kind) { "line" -> 0; "skin" -> 1; else -> 2 })
        glUniform2f(u["uRes"], v.w.toFloat(), v.h.toFloat())
        glUniform3fv(u["uCam"], 1, v.cam.eye(), 0); glUniform3fv(u["uL"], 1, lightDir(v), 0)
        glUniform3fv(u["uTone"], 1, tone(v.tone), 0); glUniform3fv(u["uHair"], 1, ramp(m.hairs, .28f), 0)
        glUniform1f(u["uShOn"], if (v.sh) 1f else 0f); glUniform1f(u["uA"], if (veil) .4f else 1f)
        glUniform1f(u["uCut"], if (tis) (if (v.half) 0f else -9f) else if (v.half) 0f else 9f); glUniform1i(u["uTis"], if (tis) 1 else 0)
        val solid = tis || kind == "skin" && !veil
        if (!solid) { // see-through: settle first which part is in front
            glColorMask(false, false, false, false); drawPart(SKIN, pSkin, v.fem); glColorMask(true, true, true, true); glDepthFunc(GL_LEQUAL)
        }
        glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        drawPart(SKIN, pSkin, v.fem)
        glDisable(GL_BLEND); glDepthFunc(GL_LESS); glBindVertexArray(0)
    }

    /**
     * One frame into the bound framebuffer (draw() in 50_scene.js). [skin] carries the skin to the frame first when the layer
     * or look changed since it last was.
     */
    fun draw(v: ViewOpts, frame: AvatarFrame, skinU: SkinU, target: Int = 0) {
        val w = v.w; val h = v.h
        screenBuffers(w, h)
        val VP = viewProj(v); val LVP = lightVP(v)
        glEnable(GL_DEPTH_TEST); glDisable(GL_BLEND); glDisable(GL_CULL_FACE); glDepthMask(true)
        val lay = v.layer; val cover = lay != "muscle"; val veil = cover && v.anySel; val mus = lay != "skin" || veil || v.half
        val shell = cover || v.line; val tis = tissue(v) && !veil && !v.eff
        val key = lay + (if (tis) "t" else "") + (if (v.line) "l" else "")
        if ((shell || tis) && skinFor != key) { updateSkin(frame, skinU); skinFor = key }
        val noRow = { p: Prog -> val l = glGetAttribLocation(p.id, "aRow"); if (l >= 0) glVertexAttrib1f(l, -1f) }
        fun dp(vp: FloatArray, no: Boolean, main: Boolean) {
            glUseProgram(pDepth.id)
            glUniformMatrix4fv(pDepth["uVP"], 1, false, vp, 0); glUniform1i(pDepth["uDyn"], 4)
            glUniform1f(pDepth["uHf"], if (cover && v.half && !veil && main) 1f else 0f)
            if (no) { noRow(pDepth); drawPart(SKIN, pDepth, v.fem) } else for (o in parts) drawPart(o, pDepth, v.fem)
            if (v.kg) drawPart(GRP, pDepth, v.fem)
            PROP?.let { drawPart(it, pDepth, v.fem) }
        }
        if (shDirty && v.sh) {
            glBindFramebuffer(GL_FRAMEBUFFER, shF); glViewport(0, 0, m.SM, m.SM); glClear(GL_DEPTH_BUFFER_BIT)
            dp(LVP, cover && !v.half, false)
            shDirty = false
        }
        val s = sc!!
        val t = tan(m.FOV / 2)
        val pj = floatArrayOf(t * w / h, t, -(m.FARZ + m.NEAR) / (m.FARZ - m.NEAR), -2 * m.FARZ * m.NEAR / (m.FARZ - m.NEAR))
        glEnable(GL_DEPTH_TEST)
        glBindFramebuffer(GL_FRAMEBUFFER, s.zf); glViewport(0, 0, s.aw, s.ah); glClear(GL_DEPTH_BUFFER_BIT)
        dp(VP, cover && !veil && !v.half, true)
        glViewport(0, 0, s.aw, s.ah); glDisable(GL_DEPTH_TEST); glBindVertexArray(vaoEmpty())
        glBindFramebuffer(GL_FRAMEBUFFER, s.a[0][1])
        glUseProgram(pAO.id); bind(5, s.z); glUniform1i(pAO["uZ"], 5); glUniform2f(pAO["uPx"], 1f / s.aw, 1f / s.ah); glUniform4fv(pAO["uPj"], 1, pj, 0)
        glDrawArrays(GL_TRIANGLES, 0, 3)
        glUseProgram(pBlur.id); glUniform1i(pBlur["uZ"], 5); glUniform1i(pBlur["uA"], 6); glUniform4fv(pBlur["uPj"], 1, pj, 0)
        for (k in 0 until 2) {
            glBindFramebuffer(GL_FRAMEBUFFER, s.a[1 - k][1]); bind(6, s.a[k][0])
            glUniform2f(pBlur["uD"], if (k == 1) 0f else 1f / s.aw, if (k == 1) 1f / s.ah else 0f)
            glDrawArrays(GL_TRIANGLES, 0, 3)
        }
        glBindFramebuffer(GL_FRAMEBUFFER, target); glViewport(0, 0, w, h)
        glClearColor(0f, 0f, 0f, 0f); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST)
        val u = pMain
        glUseProgram(u.id)
        glUniformMatrix4fv(u["uVP"], 1, false, VP, 0); glUniformMatrix4fv(u["uLVP"], 1, false, LVP, 0)
        glUniform1i(u["uDyn"], 4); glUniform1i(u["uPar"], 3); bind(5, shT); glUniform1i(u["uSh"], 5); bind(6, s.a[0][0]); glUniform1i(u["uAO"], 6)
        glUniform2f(u["uRes"], w.toFloat(), h.toFloat()); glUniform3fv(u["uCam"], 1, v.cam.eye(), 0); glUniform3fv(u["uL"], 1, lightDir(v), 0)
        glUniform3f(u["uSel"], .05f, .50f, .95f); glUniform1f(u["uFib"], if (v.fib) 1f else 0f); glUniform1f(u["uShOn"], if (v.sh) 1f else 0f)
        glUniform1f(u["uEff"], if (v.eff) 1f else 0f); glUniform1f(u["uDim"], if (v.iso && v.anySel) 1f else 0f)
        fun floor() {
            glUseProgram(u.id); glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA); glDepthMask(false)
            glUniform1i(u["uK"], 2); glUniform1f(u["uHf"], 0f); noRow(u)
            glBindVertexArray(floorVA); glDrawElements(GL_TRIANGLES, 6, GL_UNSIGNED_INT, 0)
            glDepthMask(true); glDisable(GL_BLEND); glBindVertexArray(0)
        }
        // in the fat view no muscle may show outside the body's outline: open the depth only where the body is, and draw the floor before that
        val inside = lay == "fat" && !veil && !v.half
        if (inside) {
            floor()
            glClearDepthf(0f); glClear(GL_DEPTH_BUFFER_BIT); glClearDepthf(1f)
            glColorMask(false, false, false, false); glDepthRangef(1f, 1f); glDepthFunc(GL_ALWAYS)
            dp(VP, true, true)
            glDepthFunc(GL_LESS); glDepthRangef(0f, 1f); glColorMask(true, true, true, true); glUseProgram(u.id)
        }
        glUniform1f(u["uHf"], if (cover && v.half && !veil) 1f else 0f); glUniform1i(u["uK"], 0)
        if (mus) for (o in parts) drawPart(o, pMain, v.fem)
        if (v.kg) { glUniform1f(u["uEff"], 0f); drawPart(GRP, pMain, v.fem) }
        PROP?.let { glUniform1f(u["uEff"], 0f); glUniform1f(u["uHf"], 0f); drawPart(it, pMain, v.fem) }
        if (tis) drawSkin(v, VP, LVP, "fat", false, true)
        if (shell) drawSkin(v, VP, LVP, if (cover) lay else "line", veil, false)
        if (!inside) floor()
        check("draw $lay")
    }

    private var emptyVa = 0
    private fun vaoEmpty(): Int { if (emptyVa == 0) emptyVa = newVao(); return emptyVa }

    private var pkF = 0; private var pkW = 0; private var pkH = 0

    /** the row under a point of the view (in its pixels), or -1 */
    fun pick(v: ViewOpts, x: Int, y: Int): Int {
        val w = v.w; val h = v.h
        if (pkW != w || pkH != h) {
            if (pkF != 0) glDeleteFramebuffers(1, intArrayOf(pkF), 0)
            pkW = w; pkH = h
            pkF = gen(::glGenFramebuffers)
            glBindFramebuffer(GL_FRAMEBUFFER, pkF)
            for ((f, a) in listOf(GL_RGBA8 to GL_COLOR_ATTACHMENT0, GL_DEPTH_COMPONENT24 to GL_DEPTH_ATTACHMENT)) {
                val r = gen(::glGenRenderbuffers)
                glBindRenderbuffer(GL_RENDERBUFFER, r); glRenderbufferStorage(GL_RENDERBUFFER, f, w, h)
                glFramebufferRenderbuffer(GL_FRAMEBUFFER, a, GL_RENDERBUFFER, r)
            }
        }
        glBindFramebuffer(GL_FRAMEBUFFER, pkF); glViewport(0, 0, w, h)
        glEnable(GL_SCISSOR_TEST); glScissor(x - 1, h - y - 1, 3, 3)
        glClearColor(0f, 0f, 0f, 0f); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glEnable(GL_DEPTH_TEST); glDisable(GL_BLEND)
        glUseProgram(pPick.id); glUniformMatrix4fv(pPick["uVP"], 1, false, viewProj(v), 0); glUniform1i(pPick["uDyn"], 4)
        for (o in parts) drawPart(o, pPick, v.fem)
        val px = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        glReadPixels(x, h - y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, px)
        glDisable(GL_SCISSOR_TEST); glBindVertexArray(0); glBindFramebuffer(GL_FRAMEBUFFER, 0)
        val id = (px.get(0).toInt() and 0xFF) + ((px.get(1).toInt() and 0xFF) shl 8)
        return if (id in 1..m.NR) id - 1 else -1
    }

    /** the shadow map and screen buffers follow a new surface */
    fun lost() { sc = null; pkW = 0; pkH = 0; shDirty = true; skinFor = "" }

    companion object {
        fun direct(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fun direct(a: FloatArray): FloatBuffer = direct(a.size).put(a).also { it.position(0) }
        fun ints(a: IntArray): IntBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().put(a).also { it.position(0) }
        fun fill(n: Int, v: Float) = direct(FloatArray(n) { v })
        fun norm(v: FloatArray): FloatArray { val l = Math.sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble()).toFloat(); return if (l > 0) FloatArray(3) { v[it] / l } else v }
    }
}

/** 4x4 matrices as WebGL takes them, column by column (40_gl.js) */
object Mat {
    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (i in 0 until 4) for (j in 0 until 4) { var s = 0f; for (k in 0 until 4) s += a[k * 4 + j] * b[i * 4 + k]; o[i * 4 + j] = s }
        return o
    }
    fun persp(f: Float, a: Float, n: Float, fa: Float): FloatArray {
        val t = 1f / tan(f / 2)
        return floatArrayOf(t / a, 0f, 0f, 0f, 0f, t, 0f, 0f, 0f, 0f, (fa + n) / (n - fa), -1f, 0f, 0f, 2 * fa * n / (n - fa), 0f)
    }
    fun ortho(l: Float, r: Float, b: Float, t: Float, n: Float, f: Float) =
        floatArrayOf(2 / (r - l), 0f, 0f, 0f, 0f, 2 / (t - b), 0f, 0f, 0f, 0f, -2 / (f - n), 0f, -(r + l) / (r - l), -(t + b) / (t - b), -(f + n) / (f - n), 1f)
    fun look(e: FloatArray, c: FloatArray, up: FloatArray): FloatArray {
        val z = AvatarGpu.norm(floatArrayOf(e[0] - c[0], e[1] - c[1], e[2] - c[2]))
        val x = AvatarGpu.norm(cross(up, z)); val y = cross(z, x)
        return floatArrayOf(x[0], y[0], z[0], 0f, x[1], y[1], z[1], 0f, x[2], y[2], z[2], 0f, -dot(x, e), -dot(y, e), -dot(z, e), 1f)
    }
    fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
}

