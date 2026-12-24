package com.fitnesssupernova.avatar

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A muscle surface on one side, as the simulation keeps it (30_sim.js ROWS). */
class SimRow(
    val i: Int, val id: String, val k: Int, val sx: Int, val S: String, val sheet: Boolean, val nf: Int, val f0: Int,
    val W: DoubleArray?, val H: DoubleArray, val wm: Double, val L0: Double, val ten: Boolean, val type: String,
    /** tendon shares at each end: one number, or a list across the sheet */
    val ta: DoubleArray, val tb: DoubleArray, val sl: Double, val L: Double, val grp: String,
) {
    var Lr = 0.0
    /** strength, newtons (35_effort.js) */
    var F0 = 0.0
    var fd: FloatArray? = null
    var wd0: DoubleArray? = null
    var g = 1.0; var fs = 0.0; var df = 0.0; var e = 1.0
    /** a set activation (posed by hand), or NaN */
    var act = Double.NaN
    var own = 0.0
    var ff = Double.NaN
    var fo: DoubleArray? = null
    var jig: DoubleArray? = null
    var fk: DoubleArray? = null
    var fp: DoubleArray? = null
}

class Obstacle(val b: Int, val sx: Int, val p: DoubleArray?, val q: DoubleArray?, val R: Double, val c: DoubleArray?, val r: DoubleArray?, val cl: FloatArray) {
    var far = false
}

class Fiber(val r: SimRow, val v: Int, val n0: Int, val ch: FloatArray, val cs: FloatArray, val bA: Int, val bB: Int, val ob: List<Obstacle>) {
    var L0 = 0.0
    var L = 0.0
    var cb = 0.0
    var tw0 = 0.0
    var ls = 1.0
    val B = FloatArray(NU * 3)
    val sl = FloatArray(NU)
    companion object { const val NU = 14 }
}

internal fun lerpA(A: DoubleArray, t: Double): Double {
    if (A.size == 1) return A[0]
    val f = clamp(t, 0.0, 1.0) * (A.size - 1); val i = min(f.toInt(), A.size - 2)
    return A[i] + (A[i + 1] - A[i]) * (f - i)
}

/**
 * The muscles as bundles of fibers (30_sim.js): every node rides on its bones, the line is pulled taut, kept off the bones it wraps
 * around, unfolded and untwisted; then each belly gets the thickness that keeps its volume, as a grid of points per muscle.
 */
class Fibers(st: JsonObject, val sk: Skeleton) {
    val NU = 14; val NV = 5; val GW = NU * NV
    val NN: Int
    val RP: FloatArray; val RN: FloatArray; val RB: FloatArray; val RR: FloatArray; val WI: IntArray; val WW: FloatArray; val KS: FloatArray
    val X: FloatArray; val XS: FloatArray; val XN: FloatArray; private val DV: FloatArray
    val rows: List<SimRow>
    val fib: List<Fiber>
    val NR: Int
    val GRID: FloatArray; val SWL: FloatArray; val ACTV: FloatArray; val STR: FloatArray
    var glideOn = false
    var glideMore = false
    private val FLEX: Map<String, DoubleArray>
    private val RNG: Map<String, DoubleArray?>
    private val FIST: Map<String, Double>
    val build = Build(st["build"]!!.jsonObject)
    private val FEMB: Map<String, DoubleArray>
    private val FEMM: Map<String, Double>
    private val regOf: Map<String, String>

    init {
        fun fa(k: String) = st[k]!!.jsonArray.let { a -> FloatArray(a.size) { a[it].jsonPrimitive.double.toFloat() } }
        NN = st["NN"]!!.jsonPrimitive.int
        RP = fa("RP"); RN = fa("RN"); RB = fa("RB"); RR = fa("RR"); WW = fa("WW"); KS = fa("KS")
        WI = st["WI"]!!.jsonArray.let { a -> IntArray(a.size) { a[it].jsonPrimitive.int } }
        X = FloatArray(NN * 3); XS = FloatArray(NN * 3); XN = FloatArray(NN * 3); DV = FloatArray(NN * 3)
        fun arr(e: kotlinx.serialization.json.JsonElement?): DoubleArray = when (e) {
            is JsonArray -> e.map { it.jsonPrimitive.double }.toDoubleArray()
            is JsonPrimitive -> doubleArrayOf(e.double)
            else -> doubleArrayOf(0.0)
        }
        rows = st["ROWS"]!!.jsonArray.mapIndexed { i, e ->
            val o = e.jsonObject
            SimRow(i, o["id"]!!.jsonPrimitive.content, o["k"]!!.jsonPrimitive.int, o["sx"]!!.jsonPrimitive.int, o["S"]!!.jsonPrimitive.content,
                o["sheet"]!!.jsonPrimitive.boolean, o["nf"]!!.jsonPrimitive.int, o["f0"]!!.jsonPrimitive.int, (o["W"] as? JsonArray)?.let { arr(it) }, arr(o["H"]),
                o.d("wm"), o.d("L0"), o["ten"]!!.jsonPrimitive.boolean, o["type"]!!.jsonPrimitive.content, arr(o["ta"]), arr(o["tb"]), o.d("sl"), o.d("L"),
                o["grp"]!!.jsonPrimitive.content).also { r -> r.F0 = o["F0"]?.jsonPrimitive?.double ?: 0.0 }
        }
        NR = rows.size
        fib = st["FIB"]!!.jsonArray.map { e ->
            val o = e.jsonObject
            fun f32(k: String) = o[k]!!.jsonArray.let { a -> FloatArray(a.size) { a[it].jsonPrimitive.double.toFloat() } }
            val ob = o["ob"]!!.jsonArray.map { q ->
                val b = q.jsonObject
                val cl = b["cl"]!!.jsonArray.let { a -> FloatArray(a.size) { a[it].jsonPrimitive.double.toFloat() } }
                if (b.containsKey("R")) Obstacle(b["b"]!!.jsonPrimitive.int, b["sx"]!!.jsonPrimitive.int, b.da("p"), b.da("q"), b.d("R"), null, null, cl)
                else Obstacle(b["b"]!!.jsonPrimitive.int, b["sx"]!!.jsonPrimitive.int, null, null, 0.0, b.da("c"), b.da("r"), cl)
            }
            Fiber(rows[o["r"]!!.jsonPrimitive.int], o["v"]!!.jsonPrimitive.int, o["n0"]!!.jsonPrimitive.int, f32("ch"), f32("cs"), o["bA"]!!.jsonPrimitive.int, o["bB"]!!.jsonPrimitive.int, ob)
        }
        GRID = FloatArray(GW * NR * 4); SWL = FloatArray(GW * NR); ACTV = FloatArray(NR); STR = FloatArray(NR)
        FLEX = st["FLEX"]!!.jsonObject.mapValues { (_, v) -> arr(v) }
        RNG = st["RNG"]!!.jsonObject.mapValues { (_, v) -> if (v is JsonArray) arr(v) else null }
        FIST = st["FIST"]!!.jsonObject.mapValues { (_, v) -> v.jsonPrimitive.double }
        FEMB = st["FEMB"]!!.jsonObject.mapValues { (_, v) -> arr(v) }
        FEMM = st["FEMM"]!!.jsonObject.mapValues { (_, v) -> v.jsonPrimitive.double }
        regOf = st["REG"]!!.jsonObject.flatMap { (r, gs) -> gs.jsonArray.map { it.jsonPrimitive.content to r } }.toMap()
    }

    private val M get() = sk.BM

    // ---------- obstacles ----------
    private val _q = DoubleArray(3)
    private fun obDist(o: Obstacle, x: Double, y: Double, z: Double, out: DoubleArray): Double {
        if (o.p != null) {
            val p = o.p; val q = o.q!!; val sx = o.sx
            val ax = p[0] * sx; val dx = q[0] * sx - ax; val dy = q[1] - p[1]; val dz = q[2] - p[2]
            val t = clamp(((x - ax) * dx + (y - p[1]) * dy + (z - p[2]) * dz) / (dx * dx + dy * dy + dz * dz), 0.0, 1.0)
            val a = x - ax - dx * t; val b = y - p[1] - dy * t; val c = z - p[2] - dz * t
            val l = sqrt(a * a + b * b + c * c).takeIf { it != 0.0 } ?: 1e-6
            out[0] = a / l; out[1] = b / l; out[2] = c / l
            return l - o.R
        }
        val c0 = o.c!!; val r = o.r!!
        val a = (x - c0[0]) / r[0]; val b = (y - c0[1]) / r[1]; val c = (z - c0[2]) / r[2]
        val k0 = sqrt(a * a + b * b + c * c).takeIf { it != 0.0 } ?: 1e-6
        val ga = a / r[0]; val gb = b / r[1]; val gc = c / r[2]
        val k1 = sqrt(ga * ga + gb * gb + gc * gc).takeIf { it != 0.0 } ?: 1e-6
        out[0] = ga / k1; out[1] = gb / k1; out[2] = gc / k1
        return k0 * (k0 - 1) / k1
    }

    private fun pushOut(f: Fiber, o: Obstacle) {
        val n0 = f.n0; var gap = 1.0
        val s = sk.bones[o.b].s; val R = sk.RM[o.b]; val J = sk.JP[o.b]; val bp = sk.bones[o.b].p
        for (j in 1 until NU - 1) {
            val cl = o.cl[j].toDouble(); val p = (n0 + j) * 3
            val dx = X[p] - J[0]; val dy = X[p + 1] - J[1]; val dz = X[p + 2] - J[2]
            val lx = (R[0] * dx + R[3] * dy + R[6] * dz) / s[0] + bp[0]; val ly = (R[1] * dx + R[4] * dy + R[7] * dz) / s[1] + bp[1]; val lz = (R[2] * dx + R[5] * dy + R[8] * dz) / s[2] + bp[2]
            val d = obDist(o, lx, ly, lz, _q)
            if (d - cl < gap) gap = d - cl
            if (d < cl) {
                val e = (cl - d) * .6; val a = _q[0] * e; val b = _q[1] * e; val c = _q[2] * e
                X[p] = (X[p] + R[0] * a + R[1] * b + R[2] * c).toFloat(); X[p + 1] = (X[p + 1] + R[3] * a + R[4] * b + R[5] * c).toFloat(); X[p + 2] = (X[p + 2] + R[6] * a + R[7] * b + R[8] * c).toFloat()
            }
        }
        o.far = gap > .012
    }

    // ---------- shape keeping ----------
    private fun bendAt(p: Int): Double {
        val ax = X[p] - X[p - 3].toDouble(); val ay = X[p + 1] - X[p - 2].toDouble(); val az = X[p + 2] - X[p - 1].toDouble()
        val bx = X[p + 3] - X[p].toDouble(); val by = X[p + 4] - X[p + 1].toDouble(); val bz = X[p + 5] - X[p + 2].toDouble()
        val l = sqrt((ax * ax + ay * ay + az * az) * (bx * bx + by * by + bz * bz))
        return (ax * bx + ay * by + az * bz) / (if (l != 0.0) l else 1e-9)
    }

    private fun glideStrands() {
        val lim = .006
        for (p in 0 until NN * 3 step 3) {
            var dx = X[p] - XS[p].toDouble(); var dy = X[p + 1] - XS[p + 1].toDouble(); var dz = X[p + 2] - XS[p + 2].toDouble()
            if (glideOn) {
                val ex = dx - DV[p]; val ey = dy - DV[p + 1]; val ez = dz - DV[p + 2]; val l = sqrt(ex * ex + ey * ey + ez * ez)
                if (l > lim) {
                    val k = max(lim / l, .3)
                    dx = DV[p] + ex * k; dy = DV[p + 1] + ey * k; dz = DV[p + 2] + ez * k
                    X[p] = (XS[p] + dx).toFloat(); X[p + 1] = (XS[p + 1] + dy).toFloat(); X[p + 2] = (XS[p + 2] + dz).toFloat()
                    glideMore = true
                }
            }
            DV[p] = dx.toFloat(); DV[p + 1] = dy.toFloat(); DV[p + 2] = dz.toFloat()
        }
    }

    private fun tauten(f: Fiber) {
        val n0 = f.n0 * 3; var L = 0.0
        for (j in 1 until NU) { val a = n0 + j * 3; L += len3(X[a] - X[a - 3].toDouble(), X[a + 1] - X[a - 2].toDouble(), X[a + 2] - X[a - 1].toDouble()) }
        val s = clamp((.99 - L / f.L0) / .16, 0.0, 1.0)
        if (s == 0.0) return
        for (it in 0 until 14) {
            for (j in 1 until NU - 1) { val p = n0 + j * 3; for (c in 0 until 3) X[p + c] = (X[p + c] + ((X[p + c - 3] + X[p + c + 3].toDouble()) * .5 - X[p + c]) * .8 * s).toFloat() }
            if (it % 2 == 1) for (o in f.ob) pushOut(f, o)
        }
    }

    private val _w = DoubleArray(NU)
    private fun unfold(f: Fiber, late: Boolean = false) {
        val n0 = f.n0
        if (f.L0 == 0.0) {
            var c = 1.0
            for (j in 1 until NU - 1) c = min(c, bendAt((n0 + j) * 3))
            f.cb = cos(clamp(acos(clamp(c, -1.0, 1.0)) + .30, .62, 1.3))
            return
        }
        val w = _w
        for (it in 0 until 90) {
            var any = false
            w.fill(0.0)
            for (j in 1 until NU - 1) if (bendAt((n0 + j) * 3) < f.cb) {
                any = true
                for (q in max(1, j - 3)..min(NU - 2, j + 3)) w[q] = max(w[q], 1 - abs(q - j) * .2)
            }
            if (!any) return
            for (r in 0 until (if (it < 24) 1 else 3)) for (j in 1 until NU - 1) if (w[j] != 0.0) {
                val q = (n0 + j) * 3
                for (c in 0 until 3) X[q + c] = (X[q + c] + ((X[q + c - 3] + X[q + c + 3].toDouble()) * .5 - X[q + c]) * .7 * w[j]).toFloat()
            }
            if (!late && it < 20 && it % 4 == 3) for (o in f.ob) pushOut(f, o)
        }
    }

    private val _m0 = DoubleArray(3); private val _bad = DoubleArray(NU)
    private fun unflip(r: SimRow): Boolean {
        fun N0(v: Int) = fib[r.f0 + v].n0 * 3
        val bad = _bad; val first = fib[r.f0].L0 == 0.0
        var hit = false
        if (first) r.fd = FloatArray(NU * NV) { 1f }
        val fd = r.fd!!
        for (it in 0 until 4) {
            var any = false
            bad.fill(0.0)
            for (j in 0 until NU - 1) {
                var has = false
                for (v in 0 until NV - 1) {
                    val a = N0(v) + j * 3; val b = N0(v + 1) + j * 3
                    val ux = X[a + 3] - X[a].toDouble(); val uy = X[a + 4] - X[a + 1].toDouble(); val uz = X[a + 5] - X[a + 2].toDouble()
                    val wx = X[b] - X[a].toDouble(); val wy = X[b + 1] - X[a + 1].toDouble(); val wz = X[b + 2] - X[a + 2].toDouble()
                    val mx = uy * wz - uz * wy; val my = uz * wx - ux * wz; val mz = ux * wy - uy * wx; val l = len3(mx, my, mz)
                    val wd = len3(wx, wy, wz)
                    if (l < 1e-9) continue
                    val d = if (has) (mx * _m0[0] + my * _m0[1] + mz * _m0[2]) / l else 1.0
                    if (first) fd[j * NV + v] = d.toFloat()
                    else if (d < .15 && d < fd[j * NV + v] - .75 && l / (len3(ux, uy, uz) * wd + 1e-9) > .2) { bad[j] = 1.0; any = true }
                    if (l / (len3(ux, uy, uz) * wd + 1e-9) > .12) { _m0[0] = mx / l; _m0[1] = my / l; _m0[2] = mz / l; has = true }
                }
            }
            if (!any || first) return hit
            hit = true
            for (j in 1 until NU - 1) {
                val k = min(1.0, min(j / 3.0, (NU - 1 - j) / 3.0)) * max(bad[j], max(.7 * max(bad[j - 1], if (j < NU - 1) bad[j + 1] else 0.0),
                    .35 * max(if (j > 1) bad[j - 2] else 0.0, if (j < NU - 2) bad[j + 2] else 0.0))) * .8
                if (k == 0.0) continue
                for (q in 0 until 3) for (v in 1 until NV - 1) {
                    val p = N0(v) + j * 3; val a = N0(v - 1) + j * 3; val b = N0(v + 1) + j * 3
                    for (c in 0 until 3) X[p + c] = mix(X[p + c].toDouble(), (X[a + c] + X[b + c].toDouble()) * .5, k).toFloat()
                }
            }
        }
        return hit
    }

    private val TW = DoubleArray(NU); private val TA = DoubleArray(NU * 3); private val TB = DoubleArray(NU * 3)
    private fun untwist(f: Fiber) {
        val n0 = f.n0 * 3
        var ux = 0.0; var uy = 0.0; var uz = 0.0; var mxs = 0.0
        for (j in 0 until NU) {
            val p = n0 + j * 3; val a = if (j > 0) p - 3 else p; val b = if (j < NU - 1) p + 3 else p
            var tx = X[b] - X[a].toDouble(); var ty = X[b + 1] - X[a + 1].toDouble(); var tz = X[b + 2] - X[a + 2].toDouble()
            var l = len3(tx, ty, tz).takeIf { it != 0.0 } ?: 1e-9
            tx /= l; ty /= l; tz /= l
            if (j == 0) { val d = XN[p] * tx + XN[p + 1] * ty + XN[p + 2] * tz; ux = XN[p] - d * tx; uy = XN[p + 1] - d * ty; uz = XN[p + 2] - d * tz }
            else { val d = ux * tx + uy * ty + uz * tz; ux -= d * tx; uy -= d * ty; uz -= d * tz }
            l = len3(ux, uy, uz)
            if (l < 1e-6) { ux = ty; uy = -tx; uz = 0.0; l = Math.hypot(ux, uy).takeIf { it != 0.0 } ?: 1.0 }
            ux /= l; uy /= l; uz /= l
            val vx = ty * uz - tz * uy; val vy = tz * ux - tx * uz; val vz = tx * uy - ty * ux
            TA[j * 3] = ux; TA[j * 3 + 1] = uy; TA[j * 3 + 2] = uz; TB[j * 3] = vx; TB[j * 3 + 1] = vy; TB[j * 3 + 2] = vz
            var w = atan2(XN[p] * vx + XN[p + 1] * vy + XN[p + 2] * vz, XN[p] * ux + XN[p + 1] * uy + XN[p + 2] * uz)
            if (j > 0) {
                while (w - TW[j - 1] > PI) w -= 2 * PI
                while (w - TW[j - 1] < -PI) w += 2 * PI
                mxs = max(mxs, abs(w - TW[j - 1]))
            }
            TW[j] = w
        }
        if (f.L0 == 0.0) { f.tw0 = mxs; return }
        val lim = max(.40, f.tw0 + .12)
        if (mxs <= lim) return
        var e = TW[NU - 1] - TW[0]
        while (e > PI) e -= 2 * PI
        while (e < -PI) e += 2 * PI
        val k = e - (TW[NU - 1] - TW[0])
        for (j in 0 until NU) TW[j] += k * j / (NU - 1)
        for (it in 0 until 60) {
            var m = 0.0
            for (j in 1 until NU) m = max(m, abs(TW[j] - TW[j - 1]))
            if (m <= lim) break
            for (j in 1 until NU - 1) TW[j] = mix(TW[j], (TW[j - 1] + TW[j + 1]) * .5, .8)
        }
        for (j in 0 until NU) { val c = cos(TW[j]); val q = sin(TW[j]); for (kk in 0 until 3) XN[n0 + j * 3 + kk] = (TA[j * 3 + kk] * c + TB[j * 3 + kk] * q).toFloat() }
    }

    // ---------- the solve ----------
    fun solveFibers() {
        val BM = M
        for (n in 0 until NN) {
            var x = 0.0; var y = 0.0; var z = 0.0; var a = 0.0; var b = 0.0; var c = 0.0
            val p = n * 3
            val px = RP[p].toDouble(); val py = RP[p + 1].toDouble(); val pz = RP[p + 2].toDouble(); val nx = RN[p].toDouble(); val ny = RN[p + 1].toDouble(); val nz = RN[p + 2].toDouble()
            for (q in 0 until 4) {
                val w = WW[n * 4 + q].toDouble(); if (w == 0.0) continue
                val o = WI[n * 4 + q] * 12
                x += w * (BM[o] * px + BM[o + 1] * py + BM[o + 2] * pz + BM[o + 3]); y += w * (BM[o + 4] * px + BM[o + 5] * py + BM[o + 6] * pz + BM[o + 7]); z += w * (BM[o + 8] * px + BM[o + 9] * py + BM[o + 10] * pz + BM[o + 11])
                a += w * (BM[o] * nx + BM[o + 1] * ny + BM[o + 2] * nz); b += w * (BM[o + 4] * nx + BM[o + 5] * ny + BM[o + 6] * nz); c += w * (BM[o + 8] * nx + BM[o + 9] * ny + BM[o + 10] * nz)
            }
            X[p] = x.toFloat(); XS[p] = X[p]; X[p + 1] = y.toFloat(); XS[p + 1] = X[p + 1]; X[p + 2] = z.toFloat(); XS[p + 2] = X[p + 2]
            val l = len3(a, b, c).takeIf { it != 0.0 } ?: 1.0
            XN[p] = (a / l).toFloat(); XN[p + 1] = (b / l).toFloat(); XN[p + 2] = (c / l).toFloat()
        }
        // the calf slides up its tendon as the toes point
        for (f in fib) if (f.r.sl != 0.0) {
            val S = f.r.S; val R = sk.RM[sk.bi["knee$S"]!!]
            val th = sk.bone("ankle$S").a.x * RAD * .048
            if (th != 0.0) for (j in 0 until NU) {
                val u = j.toDouble() / (NU - 1); val k = th * (if (f.r.sl > 0) u * u else 1 - u); val p = (f.n0 + j) * 3
                for (c in 0 until 3) { val d = R[c * 3 + 1] * k; X[p + c] = (X[p + c] + d).toFloat(); XS[p + c] = (XS[p + c] + d).toFloat() }
            }
        }
        for (f in fib) {
            val n0 = f.n0; var Ls = 0.0
            val A = sk.RM[f.bA]; val B_ = sk.RM[f.bB]
            var tr = 0.0
            for (q in 0 until 9) tr += A[q] * B_[q]
            val lam = sst(.55, -.35, (tr - 1) / 2)
            val turn = if (lam > 0 && f.bA != f.bB) lam else 0.0
            if (turn > 0) {
                val a = n0 * 3; val z = (n0 + NU - 1) * 3
                for (j in 1 until NU - 1) {
                    val p = (n0 + j) * 3; val t = turn * (1 - clamp((KS[n0 + j] - .1) / .4, 0.0, 1.0)); val s = f.cs[j].toDouble(); val h = f.ch[j].toDouble()
                    if (t > 0) for (c in 0 until 3) {
                        val g = X[a + c] * (1 - s) + X[z + c] * s + XN[p + c] * h
                        X[p + c] = mix(X[p + c].toDouble(), g, t).toFloat(); XS[p + c] = mix(XS[p + c].toDouble(), g, t).toFloat()
                    }
                }
            }
            for (j in 1 until NU) { val a = (n0 + j) * 3; Ls += len3(X[a] - X[a - 3].toDouble(), X[a + 1] - X[a - 2].toDouble(), X[a + 2] - X[a - 1].toDouble()) }
            val ta = clamp((Ls / (if (f.L0 != 0.0) f.L0 else f.r.L0) - 1) * 3, 0.0, .75)
            val B = f.B
            for (j in 1 until NU - 1) {
                val n = n0 + j; val p = n * 3
                var a = 0.0; var b = 0.0; var c = 0.0
                for (q in 0 until 4) {
                    val w = WW[n * 4 + q].toDouble(); if (w == 0.0) continue
                    val o = WI[n * 4 + q] * 12
                    a += w * (BM[o] * RB[p] + BM[o + 1] * RB[p + 1] + BM[o + 2] * RB[p + 2]); b += w * (BM[o + 4] * RB[p] + BM[o + 5] * RB[p + 1] + BM[o + 6] * RB[p + 2])
                    c += w * (BM[o + 8] * RB[p] + BM[o + 9] * RB[p + 1] + BM[o + 10] * RB[p + 2])
                }
                B[j * 3] = (a * (1 - ta)).toFloat(); B[j * 3 + 1] = (b * (1 - ta)).toFloat(); B[j * 3 + 2] = (c * (1 - ta)).toFloat()
            }
            val nI = if (turn > 0) 18 else 10
            for (it in 0 until nI) {
                for (j in 1 until NU - 1) {
                    val p = (n0 + j) * 3; val k = KS[n0 + j] * .5
                    for (c in 0 until 3) { val t = (X[p + c - 3] + X[p + c + 3].toDouble()) * .5 + B[j * 3 + c]; X[p + c] = (X[p + c] * .3 + .7 * (t * (1 - k) + XS[p + c] * k)).toFloat() }
                }
                for (o in f.ob) { if (it == 0) o.far = false else if (o.far && it % 4 != 0) continue; pushOut(f, o) }
            }
            if (f.r.sheet && f.L0 != 0.0) tauten(f)
            unfold(f)
        }
        for (r in rows) {
            if (r.sheet && r.id != "eobl" && r.id != "addm" && unflip(r)) for (v in 0 until NV) unfold(fib[r.f0 + v], true)
            for (v in 0 until r.nf) untwist(fib[r.f0 + v])
        }
        glideStrands()
        for (f in fib) {
            var L = 0.0
            for (j in 1 until NU) { val a = (f.n0 + j) * 3; L += len3(X[a] - X[a - 3].toDouble(), X[a + 1] - X[a - 2].toDouble(), X[a + 2] - X[a - 1].toDouble()) }
            f.L = L
        }
    }

    // ---------- build ----------
    /** how thick a muscle is for the build */
    fun growth(r: SimRow): Double {
        val reg = regOf[r.grp]
        val m = build.mass / 50 - 1
        val femm = reg?.let { FEMM[it] } ?: 0.0
        val t = m + (reg?.let { build.reg[it] } ?: 0.0) / 100 * .9 - build.fem * femm * (1 + (if (reg == "glutes") 1.2 else -.62) * max(0.0, m))
        val k = if (r.ten) .25 else if (r.type == "neck") .6 else 1.0
        return if (t >= 0) 1 + t * .62 * k else 1 + mix(t, -min(-t, .55 - t * .3), build.fem) * .52 * k
    }

    fun fatF() = clamp((build.fat - 4) / 41, 0.0, 1.0)
    fun fatMax() = .074 * Math.pow(fatF(), 1.55)
    private fun bulk() = max(0.0, (build.mass - 50) / 50 + ((build.reg["back"] ?: 0.0) + (build.reg["arms"] ?: 0.0) * .5) / 160) * 9 +
        fatMax() * (300 - build.place) * .72 + max(0.0, (build.fr["hips"] ?: 0.0) - (build.fr["shoulders"] ?: 0.0)) * .03

    fun gripScale() {
        for (S in listOf("L", "R")) {
            val kg = sk.kgIn(S == "L")
            val k = if (kg > 0 || !sk.handsSet) clamp(Math.cbrt(kg / 9), .62, 1.5) else 1e-4
            sk.bone("grip$S").s = doubleArrayOf(k, k, k)
        }
    }

    fun applyFrame() {
        val f = build.fr
        fun p(k: String) = (f[k] ?: 0.0) / 100
        fun set(k: String, s: DoubleArray) { sk.bone(k).s = s }
        val H = f["height"]!! / 180
        val q = build.fem
        val T = 1 + p("torso") * .09; val Lg = 1 + p("legs") * .11; val A = 1 + p("arms") * .11
        val Sh = (1 + p("shoulders") * .17) * (1 - .105 * q); val Hp = (1 + p("hips") * .15) * (1 + .060 * q); val hd = (1 + p("head") * .13) * (1 + .015 * q)
        for (b in sk.bones) b.s = doubleArrayOf(H, H, H)
        for (k in listOf("waist", "l2", "l3")) set(k, doubleArrayOf(H * mix(1.0, (Sh + Hp) / 2, .45), H * T, H))
        for (k in listOf("chest", "t2", "t3")) set(k, doubleArrayOf(H * mix(1.0, Sh, .62), H * T, H * mix(1.0, Sh, .35)))
        set("pelvis", doubleArrayOf(H * Hp, H * mix(1.0, T, .4), H))
        set("neck", doubleArrayOf(H * mix(1.0, Sh, .2), H, H)); set("head", doubleArrayOf(H * hd, H * hd, H * hd))
        for (S in listOf("L", "R")) {
            set("girdle$S", doubleArrayOf(H * Sh, H, H * mix(1.0, Sh, .3))); set("scap$S", doubleArrayOf(H * mix(1.0, Sh, .6), H, H))
            for (k in listOf("shoulder", "elbow", "elbowH", "tw1", "tw2", "tw3")) set(k + S, doubleArrayOf(H, H * A, H))
            for (k in listOf("hip", "kneeH", "knee")) set(k + S, doubleArrayOf(H * mix(1.0, Hp, .35), H * Lg, H))
        }
        if (q != 0.0) for ((b, v) in FEMB) for (S in if (sk.bi[b] == null) listOf("L", "R") else listOf("")) {
            val s = sk.bone(b + S).s
            for (k in 0 until 3) s[k] *= 1 + (v[k] - 1) * q
        }
        gripScale()
        sk.armOut = bulk(); sk.legIn = q * 3.2; sk.posture = q
    }

    /** lengths and joint positions of the unposed figure, needed whenever the frame changes */
    fun rebase() {
        val gl = glideOn; glideOn = false
        applyFrame()
        val keep = sk.bones.map { it.a }
        for (b in sk.bones) { b.a = Ang(); b.bend = 0.0 }
        sk.solveFK()
        for (f in fib) f.L0 = 0.0
        solveFibers()
        for (f in fib) f.L0 = f.L
        for (r in rows) { var s = 0.0; for (v in 0 until r.nf) s += fib[r.f0 + v].L0; r.Lr = s / r.nf }
        sk.bones.forEachIndexed { i, b -> b.a = keep[i] }
        glideOn = gl
    }

    // ---------- from fibers to a surface patch per muscle ----------
    private val Pn = FloatArray(NU * 3 * NV); private val Nn = FloatArray(NU * 3); private val cum = DoubleArray(NU)
    private fun taOf(r: SimRow, v: Double) = lerpA(r.ta, v)
    private fun tbOf(r: SimRow, v: Double) = lerpA(r.tb, v)
    fun flexed(a: Double) = (1 - Math.exp(-a / .17)) / (1 - Math.exp(-1 / .17))

    private fun bellyLen(r: SimRow): Double {
        val n = if (r.sheet) NV else 1
        var e = 0.0
        for (v in 0 until n) {
            val f = fib[r.f0 + v]; val t = if (r.sheet) v.toDouble() / (NV - 1) else .5
            val Lt = (taOf(r, t) + tbOf(r, t)) * f.L0; val B = max(f.L0 - Lt, 1e-4)
            e += max(f.L - Lt, .4 * B) / B / n
        }
        return e
    }

    fun roomOf(r: SimRow): Double {
        if (!RNG.containsKey(r.id) || r.ten) return 1.0
        val q = RNG[r.id]
        var p = if (q != null) (q[1] - bellyLen(r)) / (q[1] - q[0]) else .3
        FIST[r.id]?.let { g -> p += g * sk.bone("wrist${r.S}").a.g / 100 }
        return .35 + .65 * clamp(p, 0.0, 1.0)
    }

    private fun flexK(r: SimRow): DoubleArray = r.fk ?: (if (r.ten) doubleArrayOf(0.0, 0.0) else FLEX[r.id] ?: doubleArrayOf(.26, .06)).also { r.fk = it }
    private fun bell(u: Double, e: Double = .93): Double { val b = sin(PI * Math.pow(u, e)); return b * b }
    private fun flexShape(r: SimRow): DoubleArray {
        r.fp?.let { return it }
        val fk = flexK(r); val G = fk[0]
        val P = DoubleArray(NU) { j -> if (fk.size > 2) bell(j.toDouble() / (NU - 1), fk[2]) else bell(j.toDouble() / (NU - 1)) }
        var a = 0.0; var b = 0.0
        for (j in 0 until NU) { val m = r.H[j] * (if (r.sheet) 1.0 else r.W!![j]); a += m; b += m * (1 + G * P[j]) * (if (r.sheet) 1.0 else 1 - .05 * P[j]) }
        val k = a / b
        return DoubleArray(NU) { k * (1 + G * P[it]) - 1 }.also { r.fp = it }
    }

    /** node positions at fixed shares of tendon and belly */
    private fun resample(f: Fiber, ta: Double, tb: Double, out: FloatArray, o0: Int, nout: FloatArray?, sh: Double = 0.0): Double {
        val n0 = f.n0; val L = f.L
        cum[0] = 0.0
        for (j in 1 until NU) { val a = (n0 + j) * 3; cum[j] = cum[j - 1] + len3(X[a] - X[a - 3].toDouble(), X[a + 1] - X[a - 2].toDouble(), X[a + 2] - X[a - 1].toDouble()) }
        val L0 = f.L0; val Lt = (ta + tb) * L0; val B0 = max(L0 - Lt, 1e-4); val Lb0 = max(L - Lt, .4 * B0)
        val c0 = if (Lt > 1e-5) (L - Lb0) / Lt else 1.0
        val c = if (Lt > 1e-5) min(c0 + Lb0 * sh / Lt, c0 + .5) else 1.0
        val Lb = if (Lt > 1e-5) L - Lt * c else Lb0
        f.ls = Lb / Lb0
        val sl = f.sl
        var i = 0
        for (j in 0 until NU) {
            val u = j.toDouble() / (NU - 1)
            var s = if (u < ta) u * L0 * c else if (u <= 1 - tb) ta * L0 * c + (u - ta) / (1 - ta - tb) * Lb else L - (1 - u) * L0 * c
            s = clamp(s, 0.0, L)
            sl[j] = if (c == c0) 0f else (s - clamp(if (u < ta) u * L0 * c0 else if (u <= 1 - tb) ta * L0 * c0 + (u - ta) / (1 - ta - tb) * Lb0 else L - (1 - u) * L0 * c0, 0.0, L)).toFloat()
            while (i < NU - 2 && cum[i + 1] < s) i++
            val t = clamp((s - cum[i]) / (if (cum[i + 1] - cum[i] != 0.0) cum[i + 1] - cum[i] else 1.0), 0.0, 1.0)
            val a = (n0 + i) * 3; val z = if (i > 0) a - 3 else a; val y = if (i < NU - 2) a + 6 else a + 3
            val t2 = t * t; val t3 = t2 * t
            for (k in 0 until 3) {
                val p1 = X[a + k].toDouble(); val p2 = X[a + 3 + k].toDouble()
                val m1 = if (i > 0) (p2 - X[z + k]) * .5 else p2 - p1; val m2 = if (i < NU - 2) (X[y + k] - p1) * .5 else p2 - p1
                out[o0 + j * 3 + k] = (p1 * (2 * t3 - 3 * t2 + 1) + m1 * (t3 - 2 * t2 + t) + p2 * (3 * t2 - 2 * t3) + m2 * (t3 - t2)).toFloat()
                if (nout != null) nout[j * 3 + k] = (XN[a + k] * (1 - t) + XN[a + 3 + k] * t).toFloat()
            }
        }
        return Lb0 / B0
    }

    fun buildGrid() {
        val H = sk.bones[0].s[2]
        for (r in rows) {
            val g = growth(r)
            val a = (if (r.act.isNaN()) flexed(ACTV[r.i].toDouble()) else r.act) * roomOf(r)
            val gi = r.i * GW * 4; val J = r.jig; val FP = flexShape(r); val sh = flexK(r)[1] * a
            r.g = g; r.fs = a
            r.df = if (r.ten || r.act.isNaN()) 0.0 else max(sst(.30, .95, flexed(r.own)), .6 * sst(.55, 1.0, ACTV[r.i].toDouble()) * (1 - sst(12.0, 19.0, build.fat))) * (.55 + .45 * roomOf(r))
            if (!r.sheet) {
                val f = fib[r.f0]
                val e = resample(f, taOf(r, .5), tbOf(r, .5), Pn, 0, Nn, sh)
                r.e = if (r.ten) 1.0 else e
                val ec = clamp(r.e, .55, 1.9); val ls = if (r.ten) 1.0 else f.ls
                val ws = H * Math.pow(g, .55) * Math.pow(ec, -.34); val hs = H * g * Math.pow(ec, -.66) / ls
                val W = r.W!!
                for (j in 0 until NU) {
                    val p = j * 3; val q = min(j + 1, NU - 1) * 3; val z = max(j - 1, 0) * 3
                    var tx = Pn[q] - Pn[z].toDouble(); var ty = Pn[q + 1] - Pn[z + 1].toDouble(); var tz = Pn[q + 2] - Pn[z + 2].toDouble()
                    var l = len3(tx, ty, tz).takeIf { it != 0.0 } ?: 1.0
                    tx /= l; ty /= l; tz /= l
                    var nx = Nn[p].toDouble(); var ny = Nn[p + 1].toDouble(); var nz = Nn[p + 2].toDouble()
                    val k = nx * tx + ny * ty + nz * tz
                    nx -= k * tx; ny -= k * ty; nz -= k * tz
                    l = len3(nx, ny, nz).takeIf { it != 0.0 } ?: 1.0
                    nx /= l; ny /= l; nz /= l
                    val sx = ty * nz - tz * ny; val sy = tz * nx - tx * nz; val sz = tx * ny - ty * nx
                    val u = j.toDouble() / (NU - 1); val b = sin(PI * u); val sw = r.H[j] * hs * FP[j]; val h = r.H[j] * hs + sw * a
                    val w = W[j] * ws * (1 - .05 * a * bell(u))
                    val lift = r.H[j] * (H * (g - 1) * .62 + (hs * ls - H * g) * .35) + max(0.0, sw) * a * .35 + H * (r.L - 1) * .0042 * (g - 1) * b
                    val R = RR[f.n0 + j] * H; val jw = if (J != null) Math.pow(b, 1.4) else 0.0
                    for (v in 0 until NV) {
                        val X_ = v / 2.0 - 1; val m = X_ * w; val c = lift - m * m / (2 * R); val o = gi + (v * NU + j) * 4
                        GRID[o] = (Pn[p] + sx * m + nx * c + (if (J != null) J[0] * jw else 0.0)).toFloat()
                        GRID[o + 1] = (Pn[p + 1] + sy * m + ny * c + (if (J != null) J[1] * jw else 0.0)).toFloat()
                        GRID[o + 2] = (Pn[p + 2] + sz * m + nz * c + (if (J != null) J[2] * jw else 0.0)).toFloat()
                        GRID[o + 3] = h.toFloat(); SWL[o shr 2] = (sw * 1.35).toFloat()
                    }
                }
            } else {
                var e = 0.0
                val es = DoubleArray(NV)
                for (v in 0 until NV) { val t = v.toDouble() / (NV - 1); val q = resample(fib[r.f0 + v], taOf(r, t), tbOf(r, t), Pn, v * NU * 3, null, sh); es[v] = q; e += q / NV }
                r.e = if (r.ten) 1.0 else e
                for (j in 0 until NU) {
                    val u = j.toDouble() / (NU - 1); val b = sin(PI * u); val A = j * 3; val Z = (4 * NU + j) * 3
                    val wd = len3(Pn[Z] - Pn[A].toDouble(), Pn[Z + 1] - Pn[A + 1].toDouble(), Pn[Z + 2] - Pn[A + 2].toDouble())
                    val w0 = r.wd0?.get(j) ?: wd
                    val ws = clamp(wd / (if (w0 != 0.0) w0 else 1.0), .5, 1.8)
                    for (v in 0 until NV) {
                        val p = (v * NU + j) * 3; val n = (fib[r.f0 + v].n0 + j) * 3
                        val ec = clamp(if (r.ten) 1.0 else es[v], .45, 1.9)
                        val h0 = r.H[j] * H * g * clamp(Math.pow(ec * ws, -.75), .45, if (r.id == "gmax") 1.08 else 1.75) / (if (r.ten) 1.0 else mix(1.0, fib[r.f0 + v].ls, .35))
                        val sw = h0 * FP[j]; val h = h0 + sw * a
                        val lift = H * ((r.L - 1) * .0042 + .0) * (g - 1) * b + max(0.0, sw) * a * .35
                        val o = gi + (v * NU + j) * 4; val jw = if (J != null) Math.pow(b, 1.4) else 0.0
                        GRID[o] = (Pn[p] + XN[n] * lift + (if (J != null) J[0] * jw else 0.0)).toFloat()
                        GRID[o + 1] = (Pn[p + 1] + XN[n + 1] * lift + (if (J != null) J[1] * jw else 0.0)).toFloat()
                        GRID[o + 2] = (Pn[p + 2] + XN[n + 2] * lift + (if (J != null) J[2] * jw else 0.0)).toFloat()
                        GRID[o + 3] = h.toFloat(); SWL[o shr 2] = (sw * 1.35).toFloat()
                    }
                }
            }
            STR[r.i] = r.e.toFloat()
        }
    }

    fun restWidths() {
        for (r in rows) if (r.sheet) {
            r.wd0 = null
            for (v in 0 until NV) resample(fib[r.f0 + v], taOf(r, v / 4.0), tbOf(r, v / 4.0), Pn, v * NU * 3, null)
            r.wd0 = DoubleArray(NU) { j -> val A = j * 3; val Z = (4 * NU + j) * 3; max(.004, len3(Pn[Z] - Pn[A].toDouble(), Pn[Z + 1] - Pn[A + 1].toDouble(), Pn[Z + 2] - Pn[A + 2].toDouble())) }
        }
    }

    companion object {
        fun len3(a: Double, b: Double, c: Double) = sqrt(a * a + b * b + c * c)
    }
}

/** The body's build (30_sim.js build): sex, bust, muscle, fat and where it goes, region sizes and the frame. */
class Build(o: JsonObject) {
    var fem = o.d("fem"); var bust = o.d("bust"); var mass = o.d("mass"); var fat = o.d("fat"); var place = o.d("place")
    val reg = o["reg"]!!.jsonObject.mapValues { it.value.jsonPrimitive.double }.toMutableMap()
    val fr = o["fr"]!!.jsonObject.mapValues { it.value.jsonPrimitive.double }.toMutableMap()
}
