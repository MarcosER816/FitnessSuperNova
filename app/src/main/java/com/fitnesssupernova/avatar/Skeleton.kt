package com.fitnesssupernova.avatar

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

const val RAD = PI / 180

internal fun clamp(x: Double, a: Double, b: Double) = min(b, max(a, x))
internal fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t
internal fun sst(a: Double, b: Double, x: Double): Double { val t = clamp((x - a) / (b - a), 0.0, 1.0); return t * t * (3 - 2 * t) }
internal fun nrm(a: DoubleArray): DoubleArray { val l = hypot(hypot(a[0], a[1]), a[2]).takeIf { it != 0.0 } ?: 1.0; return doubleArrayOf(a[0] / l, a[1] / l, a[2] / l) }
internal fun vlen(a: DoubleArray) = hypot(hypot(a[0], a[1]), a[2])
internal fun JsonObject.d(k: String) = this[k]!!.jsonPrimitive.double
internal fun JsonObject.da(k: String) = this[k]!!.jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()

/** A joint angle set in degrees; absent axes are 0 (the page's {x,y,z,g} objects). */
class Ang(var x: Double = 0.0, var y: Double = 0.0, var z: Double = 0.0, var g: Double = 0.0) {
    fun copy() = Ang(x, y, z, g)
    fun set(o: Ang) { x = o.x; y = o.y; z = o.z; g = o.g }
}

class Bone(
    val i: Int, val k: String, val p: DoubleArray, val par: Int, val t: String?, val sx: Int,
    /** the bone whose angles this one follows (spine), or the shoulder for the swing bones */
    val src: Int, val swing: Int, val turn: Double, val half: Int, val twist: Int, val f: Double,
    val dig: DoubleArray?, val di: Int, val ax: DoubleArray?, val toe: Boolean, val scap: Boolean,
) {
    var a = Ang()
    var s = doubleArrayOf(1.0, 1.0, 1.0)
    var bend = 0.0
    var up = 0.0; var tip = 0.0; var yaw = 0.0; var hang = 0.0
}

/**
 * The page's skeleton (10_core.js): bones with angles, forward kinematics to joint positions and skinning matrices, the shoulder
 * blade seated on the ribs, standing on the lowest part of the feet. All in doubles as the page computes, the matrices kept in
 * floats as it uploads them.
 */
class Skeleton(st: JsonObject) {
    val bones: List<Bone>
    val NB: Int
    val bi: Map<String, Int>
    private val jt: Map<String, Map<String, Any>>
    private val trk: List<DoubleArray> // c(3), r(3), k, bc(3), bR
    val RM: Array<DoubleArray>
    val JP: Array<DoubleArray>
    val BM: FloatArray
    var share = .2
    var armOut = 0.0
    var legIn = 0.0
    var posture = 0.0
    var pf = 0.0
    /** kilograms in each hand (L, R) */
    var kgL = 0.0; var kgR = 0.0
    /** a movement says what each hand holds (75_motion.js HANDS.side) */
    var handsSet = false
    /** placed by a movement instead of standing (75_motion.js ROOT) */
    var rootOn = false
    val rootR = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
    val rootJ = doubleArrayOf(0.0, .93, 0.0)
    var anchorShift: (() -> DoubleArray)? = null
    private val SR = arrayOf(DoubleArray(9), DoubleArray(9))

    init {
        val raw = st["BONES"]!!.jsonArray.map { it.jsonObject }
        val keys = raw.map { it["k"]!!.jsonPrimitive.content }
        bi = keys.withIndex().associate { it.value to it.index }
        fun idx(o: JsonObject, k: String) = o[k]?.jsonPrimitive?.contentOrNull?.let { bi[it] } ?: -1
        bones = raw.mapIndexed { n, o ->
            Bone(n, keys[n], o.da("p"), o["par"]!!.jsonPrimitive.int, o["t"]?.jsonPrimitive?.contentOrNull, o["sx"]!!.jsonPrimitive.int,
                idx(o, "src"), idx(o, "swing"), o.d("turn"), idx(o, "half"), idx(o, "twist"), o.d("f"),
                (o["dig"] as? kotlinx.serialization.json.JsonArray)?.map { it.jsonPrimitive.double }?.toDoubleArray(), o["i"]!!.jsonPrimitive.int,
                (o["ax"] as? kotlinx.serialization.json.JsonArray)?.map { it.jsonPrimitive.double }?.toDoubleArray(), o["toe"]!!.jsonPrimitive.boolean, o["scap"]!!.jsonPrimitive.boolean)
        }
        NB = bones.size
        jt = st["JT"]!!.jsonObject.mapValues { (_, v) ->
            v.jsonArray.associate { q -> val a = q.jsonArray; a[0].jsonPrimitive.content to (a[4].jsonPrimitive.let { p -> if (p.isString) p.content else p.double }) }
        }
        trk = st["TRK"]!!.jsonArray.map { e -> val o = e.jsonObject; o.da("c") + o.da("r") + doubleArrayOf(o.d("k")) + o.da("bc") + doubleArrayOf(o.d("bR")) }
        RM = Array(NB) { DoubleArray(9) }
        JP = Array(NB) { DoubleArray(3) }
        BM = FloatArray(NB * 12)
    }

    fun bone(k: String) = bones[bi[k]!!]
    fun kgIn(left: Boolean) = if (left) kgL else kgR

    // ---------- 3x3 rotations, row-major ----------
    private fun mul3(a: DoubleArray, b: DoubleArray, o: DoubleArray): DoubleArray {
        for (i in 0 until 3) for (j in 0 until 3) o[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
        return o
    }
    private fun axis3(k: DoubleArray, a: Double, o: DoubleArray): DoubleArray {
        val c = cos(a); val s = sin(a); val t = 1 - c; val x = k[0]; val y = k[1]; val z = k[2]
        o[0] = t * x * x + c; o[1] = t * x * y - s * z; o[2] = t * x * z + s * y; o[3] = t * x * y + s * z; o[4] = t * y * y + c; o[5] = t * y * z - s * x
        o[6] = t * x * z - s * y; o[7] = t * y * z + s * x; o[8] = t * z * z + c
        return o
    }
    private val _a = DoubleArray(9); private val _b = DoubleArray(9); private val _c = DoubleArray(9); private val _d = DoubleArray(9); private val _L = DoubleArray(9)
    private val X3 = doubleArrayOf(1.0, 0.0, 0.0); private val Y3 = doubleArrayOf(0.0, 1.0, 0.0); private val Z3 = doubleArrayOf(0.0, 0.0, 1.0)

    // ---------- range of motion ----------
    private class Rom(val G: Double, val ext: Double, val ext2: Double, val zr: Double)
    private val ROM = mapOf("shoulder" to Rom(180.0, 60.0, 2.0, 180.0), "hip" to Rom(125.0, 20.0, 8.0, 60.0))
    /** how far in an arm may come at a given forward raise (25_range.js armIn) */
    fun armIn(x: Double) = -6 - 44 * sst(5.0, 70.0, x) + 22 * sst(110.0, 170.0, x)

    fun romFix(t: String, a: Ang, keep: String? = null) {
        val R = ROM[t] ?: return
        var x = a.x; var z = a.z
        val xmin = -R.ext + (R.ext - R.ext2) * clamp(z, 0.0, R.zr) / R.zr
        if (x < xmin) {
            if (keep == "x") { z = min(z, R.zr * (x + R.ext) / (R.ext - R.ext2)); x = max(x, -R.ext) } else x = xmin
        }
        if (x > 0 && z > 0 && hypot(x, z) > R.G) {
            if (keep == "z") x = sqrt(max(R.G * R.G - z * z, 0.0))
            else if (keep == "x") z = sqrt(max(R.G * R.G - x * x, 0.0))
            else { val f = R.G / hypot(x, z); x *= f; z *= f }
        }
        if (t == "shoulder") z = max(z, armIn(x))
        a.x = x; a.z = z
    }

    private val S0 = doubleArrayOf(.19, 1.415, -.012); private val E0 = doubleArrayOf(.255, 1.13, -.03); private val W0 = doubleArrayOf(.315, .88, 0.0)
    private fun twAx(sx: Int) = nrm(doubleArrayOf(sx * (W0[0] - E0[0]), W0[1] - E0[1], W0[2] - E0[2]))
    private val shAx = arrayOf(nrm(doubleArrayOf(1 * (S0[0] - E0[0]), S0[1] - E0[1], S0[2] - E0[2])), nrm(doubleArrayOf(-1 * (S0[0] - E0[0]), S0[1] - E0[1], S0[2] - E0[2])))
    private val twA = arrayOf(twAx(1), twAx(-1))

    /** rotation of one bone relative to its parent */
    private fun localRot(b: Bone, o: DoubleArray, ang: Ang?): DoubleArray {
        if (b.half >= 0) { val s = bones[b.half]; return axis3(X3, -(if (s.t == "knee") -1 else 1) * s.a.x * .5 * RAD, o) }
        if (b.twist >= 0) return axis3(twA[if (b.sx > 0) 0 else 1], b.sx * bones[b.twist].a.y * b.f * RAD, o)
        if (b.dig != null) {
            val w = bone("wrist" + (if (b.sx > 0) "L" else "R"))
            val g = clamp(w.a.g / 100, if (kgIn(b.sx > 0) > 0) .86 else 0.0, 1.0)
            return axis3(b.ax!!, b.dig[b.di] * g * RAD, o)
        }
        if (b.toe) return axis3(X3, b.bend, o)
        if (b.scap) { mul3(axis3(Z3, b.up, _a), axis3(X3, -b.tip, _b), _c); return mul3(_c, axis3(Y3, b.yaw, _d), o) }
        val src = if (b.src >= 0) bones[b.src] else if (b.swing >= 0) bones[b.swing] else b
        val t = src.t ?: return axis3(X3, 0.0, o)
        val dv = when (t) { "waist", "chest" -> 3.0; "neck" -> 2.0; else -> 1.0 }
        val tab = jt[t]!!
        fun sg(k: String): Double = when (val d = tab[k]) { null -> 0.0; "s" -> src.sx.toDouble(); "-s" -> -src.sx.toDouble(); is Double -> d; else -> 0.0 }
        val A = ang ?: src.a
        val rx = A.x * sg("x") * RAD / dv * (if (src.k == "waist") 1 - share else 1.0)
        val rz = A.z * sg("z") * RAD / dv
        val ry = if (t == "elbow") 0.0 else A.y * sg("y") * RAD / dv
        if (t == "shoulder" || t == "hip") {
            val g = hypot(rx, rz)
            if (g > 1e-6) axis3(doubleArrayOf(rx / g, 0.0, rz / g), g, _a) else axis3(X3, 0.0, _a)
            return mul3(_a, axis3(if (t == "shoulder") shAx[if (src.sx > 0) 0 else 1] else Y3, ry, _b), o)
        }
        mul3(axis3(Z3, rz, _a), axis3(X3, rx, _b), _c)
        return mul3(_c, axis3(Y3, ry, _d), o)
    }

    private val LORD = mapOf("waist" to -2.3, "l2" to -2.3, "l3" to -1.4, "chest" to .3, "t2" to .6, "t3" to .9, "neck" to -.3, "head" to -.5)
    private fun outTurn(e: Double, sd: Double) = 90 * sst(95.0, 148.0, e) * sst(.35, .95, sd)

    // ---------- the shoulder blade on the ribs ----------
    private val BLADE = arrayOf(doubleArrayOf(.097, 1.292, -.119), doubleArrayOf(.078, 1.424, -.106), doubleArrayOf(.140, 1.345, -.092))
    private var BLC: DoubleArray? = null

    /** the smooth trunk's distance field (sdfL over the trunk's ellipsoids) */
    fun sdfTrunk(x: Double, y: Double, z: Double): Double {
        var b = 1e9
        for (o in trk) {
            val lb = sqrt((x - o[7]) * (x - o[7]) + (y - o[8]) * (y - o[8]) + (z - o[9]) * (z - o[9])) - o[10]
            val k = o[6]
            if (lb > b + k) continue
            val px = (x - o[0]) / o[3]; val py = (y - o[1]) / o[4]; val pz = (z - o[2]) / o[5]
            val k0 = sqrt(px * px + py * py + pz * pz)
            val a = px / o[3]; val bb = py / o[4]; val c = pz / o[5]
            val k1 = sqrt(a * a + bb * bb + c * c)
            val d = if (k1 > 1e-9) k0 * (k0 - 1) / k1 else -min(o[3], min(o[4], o[5]))
            val h = max(k - abs(b - d), 0.0) / k
            b = min(b, d) - h * h * k * .25
        }
        return b
    }

    fun toRest(i: Int, p: DoubleArray): DoubleArray {
        val s = bones[i].s; val q = bones[i].p; val R = RM[i]; val J = JP[i]
        val x = p[0] - J[0]; val y = p[1] - J[1]; val z = p[2] - J[2]
        return doubleArrayOf((R[0] * x + R[3] * y + R[6] * z) / s[0] + q[0], (R[1] * x + R[4] * y + R[7] * z) / s[1] + q[1], (R[2] * x + R[5] * y + R[8] * z) / s[2] + q[2])
    }

    private fun seatBlade(i: Int, b: Bone) {
        val R = RM[i]; val R0 = SR[if (b.sx > 0) 0 else 1]
        System.arraycopy(R, 0, R0, 0, 9)
        val blc = BLC ?: BLADE.map { sdfTrunk(it[0], it[1], it[2]) }.toDoubleArray().also { BLC = it }
        val T3 = bi["t3"]!!
        fun at(t: Double, w: Double): DoubleArray {
            mul3(axis3(X3, t, _a), axis3(Y3, w * b.sx, _b), _c); mul3(R0, _c, R); setBM(i)
            return DoubleArray(3) { k -> val q = BLADE[k]; val r = toRest(T3, ptB(i, doubleArrayOf(b.sx * q[0], q[1], q[2]))); sdfTrunk(r[0], r[1], r[2]) - blc[k] }
        }
        var t = 0.0; var w = 0.0
        for (n in 0 until 5) {
            val f = at(t, w); val h = .01; val A = at(t + h, w); val B = at(t, w + h)
            var aa = 6e-3; var ab = 0.0; var bb = 6e-3; var ga = 6e-3 * t; var gb = 6e-3 * w
            for (k in 0 until 3) { val m = if (f[k] < 0) 6.0 else 1.0; val u = (A[k] - f[k]) / h; val v = (B[k] - f[k]) / h; aa += m * u * u; ab += m * u * v; bb += m * v * v; ga += m * u * f[k]; gb += m * v * f[k] }
            val D = aa * bb - ab * ab
            t = clamp(t - (ga * bb - gb * ab) / D, -.5, .5); w = clamp(w - (gb * aa - ga * ab) / D, -.5, .5)
        }
        at(t, w)
    }

    // ---------- forward kinematics ----------
    private val SOLE = arrayOf(doubleArrayOf(.115, 0.0, -.06, 0.0), doubleArrayOf(.1, 0.0, .12, 0.0), doubleArrayOf(.16, 0.0, .1, 0.0), doubleArrayOf(.1, .002, .2, 1.0), doubleArrayOf(.15, .002, .16, 1.0))

    fun solveFK() {
        val wx = bone("waist").a.x
        share = if (wx > 0) .4 else .2
        pf = (wx * share + posture * 4.6) * RAD
        for (i in 0 until NB) solveBone(i)
        if (rootOn) {
            val d = anchorShift?.invoke() ?: doubleArrayOf(0.0, 0.0, 0.0)
            for (i in 0 until NB) for (k in 0 until 3) { JP[i][k] += d[k]; BM[i * 12 + k * 4 + 3] = (BM[i * 12 + k * 4 + 3] + d[k]).toFloat() }
            return
        }
        // stand on whichever part of the feet is lowest
        var y = 1e9
        for (S in listOf("L", "R")) for (q in SOLE) y = min(y, ptB(bi[(if (q[3] > 0) "toes" else "ankle") + S]!!, doubleArrayOf(if (S == "L") q[0] else -q[0], q[1], q[2]))[1])
        for (i in 0 until NB) { JP[i][1] -= y; BM[i * 12 + 7] = (BM[i * 12 + 7] - y).toFloat() }
    }

    /** one arm again, on the shoulder blade where it is */
    fun solveArm(S: String) { for (k in listOf("shoulder", "elbowH", "elbow", "tw1", "tw2", "tw3", "wrist")) solveBone(bi[k + S]!!) }

    fun solveBone(i: Int) {
        val b = bones[i]; val R = RM[i]; val J = JP[i]
        var ang: Ang? = null
        if (b.t == "girdle" || b.t == "shoulder" || b.scap || b.swing >= 0) {
            val S = if (b.sx > 0) "L" else "R"
            val sh = bone("shoulder$S").a.copy()
            romFix("shoulder", sh)
            val e = hypot(max(sh.x, 0.0), max(sh.z, 0.0)); val up = max(0.0, e - 20) * .25
            val sd = clamp(sh.z / (if (e != 0.0) e else 1.0), 0.0, 1.0); val f = if (e > 1) (e - up * mix(.8, .72, sd)) / e else 1.0
            if (b.t == "girdle") {
                ang = b.a.copy()
                ang.z = clamp(ang.z + up * .5 + posture * 4, -10.0, 38.0); ang.y = clamp(ang.y - up * .2 * sd + up * .12 * (1 - sd), -17.0, 27.0)
            } else if (b.scap) {
                val g = bone("girdle$S").a
                b.up = (up * mix(.12, .22, sd) - g.z * .25) * b.sx * RAD; b.hang = g.z * .5 * b.sx * RAD; b.tip = 0.0; b.yaw = -g.y * .2 * b.sx * RAD
            } else {
                ang = sh
                ang.z = ang.z + armOut * clamp(1 - e / 45, 0.0, 1.0) - posture * 4
                if (ang.x > 0) ang.x *= f
                if (ang.z > 0) ang.z *= f
                val y0 = ang.y; val q = if (b.swing >= 0) b.turn else 1.0
                ang.y = y0 * q + outTurn(e, sd) * (1 - clamp(y0 / 90, 0.0, 1.0)) * mix(.55, 1.0, q)
            }
        } else if (b.t == "hip") {
            ang = b.a.copy()
            ang.z = ang.z - legIn * clamp(1 - abs(ang.x) / 60, 0.0, 1.0)
            romFix("hip", ang)
        }
        if (b.par < 0) {
            if (rootOn) { mul3(rootR, axis3(X3, posture * 4.6 * RAD, _d), R); J[0] = rootJ[0]; J[1] = rootJ[1]; J[2] = rootJ[2] }
            else { axis3(X3, pf, R); J[0] = 0.0; J[1] = b.p[1]; J[2] = 0.0 }
        } else {
            localRot(b, _L, ang)
            val lord = LORD[b.k]
            if (posture != 0.0 && lord != null) { mul3(axis3(X3, lord * posture * RAD, _d), _L, _c); System.arraycopy(_c, 0, _L, 0, 9) }
            if (b.t == "hip") { mul3(axis3(X3, -pf, _d), _L, _c); System.arraycopy(_c, 0, _L, 0, 9) }
            mul3(if (b.t == "shoulder" || b.swing >= 0) SR[if (b.sx > 0) 0 else 1] else RM[b.par], _L, R)
            val p = ptB(b.par, b.p); J[0] = p[0]; J[1] = p[1]; J[2] = p[2]
        }
        setBM(i)
        if (b.scap) {
            seatBlade(i, b)
            if (b.hang != 0.0) { b.up -= b.hang; localRot(b, _L, null); mul3(RM[b.par], _L, SR[if (b.sx > 0) 0 else 1]) }
        }
    }

    fun setBM(i: Int) {
        val R = RM[i]; val J = JP[i]; val s = bones[i].s; val p = bones[i].p; val o = i * 12
        for (r in 0 until 3) {
            val a = R[r * 3] * s[0]; val b = R[r * 3 + 1] * s[1]; val c = R[r * 3 + 2] * s[2]
            BM[o + r * 4] = a.toFloat(); BM[o + r * 4 + 1] = b.toFloat(); BM[o + r * 4 + 2] = c.toFloat()
            BM[o + r * 4 + 3] = (J[r] - a * p[0] - b * p[1] - c * p[2]).toFloat()
        }
    }

    fun ptB(i: Int, p: DoubleArray): DoubleArray {
        val o = i * 12; val M = BM
        return doubleArrayOf(M[o] * p[0] + M[o + 1] * p[1] + M[o + 2] * p[2] + M[o + 3], M[o + 4] * p[0] + M[o + 5] * p[1] + M[o + 6] * p[2] + M[o + 7],
            M[o + 8] * p[0] + M[o + 9] * p[1] + M[o + 10] * p[2] + M[o + 11])
    }

    /** when the heel lifts off a standing foot, the toes stay flat */
    fun plantToes() {
        var moved = false
        for (S in listOf("L", "R")) {
            val t = bone("toes$S"); val R = RM[bi["ankle$S"]!!]
            val down = asin(clamp(-R[5], -1.0, 1.0))
            val low = ptB(t.i, doubleArrayOf(t.sx * .1, .002, .2))[1]
            val o = t.bend
            t.bend = if (low < .03 && down > .02) -min(down, 1.0) else 0.0
            if (abs(o - t.bend) > 1e-4) moved = true
        }
        if (moved) solveFK()
    }

    companion object {
        fun num(e: kotlinx.serialization.json.JsonElement?) = (e as? JsonPrimitive)?.double ?: 0.0
    }
}
