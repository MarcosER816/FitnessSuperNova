package com.fitnesssupernova.anim

import com.fitnesssupernova.data.MuscleCatalog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A pose as written by people: joint ("elbow" = both sides) or bone ("elbowL") → axis → degrees. */
typealias PoseDef = Map<String, Map<String, Float>>

/** Joint angles of one bone, in degrees. */
class Angles(var x: Double = 0.0, var y: Double = 0.0, var z: Double = 0.0) {
    operator fun get(a: Char) = when (a) { 'x' -> x; 'y' -> y; else -> z }
    operator fun set(a: Char, v: Double) { when (a) { 'x' -> x = v; 'y' -> y = v; else -> z = v } }
    fun copy() = Angles(x, y, z)
}

/** Result of posing: one column-major 4×4 matrix per bone (rest position → posed) and the final angles. */
class Posed(val matrices: Array<DoubleArray>, val angles: Array<Angles>)

/**
 * Forward kinematics of the reference figure (tools/muscle_reference.html, solveFK / resolveLegs / mfac),
 * ported as-is: lumbopelvic rhythm, shoulder rhythm, range-of-motion limits, feet kept on the floor,
 * legs kept from passing through each other, and how much each muscle shortens or stretches.
 * Runs only when a movement is created or edited; playback uses the baked result.
 */
object Poser {
    private val B = Skeleton.bones
    private val BI = Skeleton.index
    val NB = B.size
    val NK = MuscleCatalog.muscles.size

    /** Joint angles for a pose; plain joint keys apply to both sides, sided keys override them. */
    fun target(def: PoseDef): Array<Angles> {
        val t = Array(NB) { Angles() }
        for (k in def.keys.sortedBy { if (BI.containsKey(it)) 1 else 0 }) {
            val ids = BI[k]?.let { listOf(it) } ?: listOfNotNull(BI[k + "L"], BI[k + "R"])
            for (i in ids) def.getValue(k).forEach { (a, v) -> if (a.isNotEmpty()) t[i][a[0]] = v.toDouble() }
        }
        return t
    }

    /** Poses the skeleton, fixing leg collisions the way the reference does (this may change the hip angles). */
    fun pose(def: PoseDef): Posed = pose(target(def))

    fun pose(angles: Array<Angles>): Posed {
        var ms = solve(angles)
        var c = legClear(ms)
        if (c < 0) {
            val hl = angles[BI.getValue("hipL")]; val hr = angles[BI.getValue("hipR")]
            var it = 0
            while (it < 120 && c < 0) {
                val zl = hl.z; val zr = hr.z
                if (zl < 60) hl.z = zl + .5   // mirrored sides: both hips open together
                if (zr < 60) hr.z = zr + .5
                if (zl >= 60 || zr >= 60 || it > 60) { hl.y *= .92; hr.y *= .92 }
                ms = solve(angles); c = legClear(ms); it++
            }
        }
        return Posed(ms, angles)
    }

    /**
     * Bulge factor per muscle and side, in catalogue order: [0, NK) the figure's left (x ≥ 0), then the right.
     * [act] adds the effort of the working muscles (the reference uses 0.35).
     */
    fun bulge(angles: Array<Angles>, act: Map<String, Double> = emptyMap()): FloatArray {
        val len = lengths(angles)
        val out = FloatArray(NK * 2)
        MuscleCatalog.muscles.forEachIndexed { i, m ->
            val a = act[m.id] ?: 0.0
            out[i] = squash(len[i] + a)
            out[i + NK] = squash(len[i + NK] + a)
        }
        return out
    }

    /** contraction (> 0) or stretch (< 0) → bulge factor, as the reference */
    fun squash(v: Double) = (if (v > 0) min(v, 1.25) * .85 else max(v, -1.0) * .32).toFloat()

    /** How much each muscle is shortened (> 0) or stretched (< 0) by the joint angles; same order as [bulge]. */
    fun lengths(angles: Array<Angles>): DoubleArray {
        val out = DoubleArray(NK * 2)
        val c: Angle = { k, a -> BI[k]?.let { angles[it][a[0]] } ?: 0.0 }
        for (sd in 0..1) {
            val s = if (sd == 1) "L" else "R"
            val g: Angle = { k, a -> (BI[k + s] ?: BI[k])?.let { angles[it][a[0]] } ?: 0.0 }
            MuscleCatalog.muscles.forEachIndexed { i, m ->
                out[i + if (sd == 1) 0 else NK] = MuscleLength.formulas[m.id]?.invoke(g, c) ?: 0.0
            }
        }
        return out
    }

    // ---------- forward kinematics ----------
    private val ROM = mapOf("shoulder" to doubleArrayOf(180.0, 60.0, 20.0, 180.0), "hip" to doubleArrayOf(125.0, 30.0, 15.0, 60.0))

    /** anatomical range of motion for ball joints: total raise is capped and backward reach shrinks as the limb rises */
    private fun romFix(type: String, a: Angles) {
        val r = ROM[type] ?: return
        val (g, ext, ext2, zr) = r.toList()
        var x = a.x; var z = a.z
        val xmin = -ext + (ext - ext2) * z.coerceIn(0.0, zr) / zr
        if (x < xmin) x = xmin
        if (x > 0 && z > 0 && hypot(x, z) > g) { val f = g / hypot(x, z); x *= f; z *= f }
        a.x = x; a.z = z
    }

    private fun sign(b: Bone, v: String) = when (v) { "s" -> b.side.toDouble(); "-s" -> -b.side.toDouble(); else -> v.toDouble() }

    fun solve(angles: Array<Angles>): Array<DoubleArray> {
        val ms = arrayOfNulls<DoubleArray>(NB)
        // lumbopelvic rhythm: part of a forward bend happens at the hips (pelvis tips, legs stay put)
        val wx = angles[BI.getValue("waist")].x
        val share = if (wx > 0) .4 else .2
        val pf = wx * share * PI / 180

        fun calc(i: Int): DoubleArray {
            ms[i]?.let { return it }
            val b = B[i]
            val si = if (b.src.isNotEmpty()) BI.getValue(b.src) else i
            val src = B[si]
            val dv = if (b.src.isNotEmpty()) 3.0 else b.div.toDouble()
            val p = b.p
            var l = ident()
            if (src.type.isNotEmpty()) {
                val jt = Skeleton.joints.getValue(src.type)
                fun d(a: Char) = jt.dofs.firstOrNull { it.axis == a }?.let { sign(src, it.sign) } ?: 0.0
                val ang = angles[si].copy()
                romFix(src.type, ang)
                if (src.type == "girdle" || src.type == "shoulder") {
                    // scapulohumeral rhythm: past ~25° part of the arm's raise comes from the shoulder blade
                    val sh = angles[BI.getValue("shoulder" + src.key.last())].copy()
                    romFix("shoulder", sh)
                    val e = hypot(max(sh.x, 0.0), max(sh.z, 0.0))
                    val up = max(0.0, e - 25) * .36
                    val f = if (e > 1) (e - up) / e else 1.0
                    if (src.type == "girdle") { ang.z += up; ang.y -= max(sh.x, 0.0) * .1 }
                    else { if (ang.x > 0) ang.x *= f; if (ang.z > 0) ang.z *= f }
                }
                fun r(a: Char) = ang[a] * d(a) * PI / 180 / dv * (if (src.key == "waist" && a == 'x') 1 - share else 1.0)
                // a turn ("y") of the upper arm, thigh or forearm spins the limb about its own length,
                // so the hand or foot stays in line with it instead of swinging round the vertical
                val twist = src.end?.takeIf { src.type == "shoulder" || src.type == "hip" || src.type == "elbow" }?.let { e ->
                    val v = doubleArrayOf((e[0] - src.p[0]).toDouble(), (e[1] - src.p[1]).toDouble(), (e[2] - src.p[2]).toDouble())
                    val l = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                    // the limb points down: turning about minus its direction is the old turn about +y, tilted along the limb
                    mAx(-v[0] / l, -v[1] / l, -v[2] / l, r('y'))
                } ?: mR('y', r('y'))
                val r0 = if (src.type == "shoulder" || src.type == "hip") {
                    val rx = r('x'); val rz = r('z'); val g = hypot(rx, rz)
                    mul(if (g > 1e-6) mAx(rx / g, 0.0, rz / g, g) else ident(), twist)
                } else mul(mul(mR('z', r('z')), mR('x', r('x'))), twist)
                l = mul(mul(mT(p[0].toDouble(), p[1].toDouble(), p[2].toDouble()), r0), mT(-p[0].toDouble(), -p[1].toDouble(), -p[2].toDouble()))
            }
            if (b.key == "pelvis") l = mul(mul(mT(0.0, .88, 0.0), mR('x', pf)), mT(0.0, -.88, 0.0))
            if (b.type == "hip") l = mul(mul(mT(p[0].toDouble(), p[1].toDouble(), p[2].toDouble()), mR('x', -pf)),
                mul(mT(-p[0].toDouble(), -p[1].toDouble(), -p[2].toDouble()), l))
            val m = if (b.parent < 0) l else mul(calc(b.parent), l)
            ms[i] = m
            return m
        }
        for (i in 0 until NB) calc(i)
        // feet on the floor
        val al = BI.getValue("ankleL"); val ar = BI.getValue("ankleR")
        val y = min(ap(ms[al]!!, B[al].p)[1], ap(ms[ar]!!, B[ar].p)[1])
        val g = mT(0.0, .075 - y, 0.0)
        return Array(NB) { mul(g, ms[it]!!) }
    }

    // ---------- legs as capsules: thigh below the crotch, shin, foot ----------
    private fun legCaps(ms: Array<DoubleArray>, s: String): List<Triple<DoubleArray, DoubleArray, Double>> {
        fun pt(k: String) = BI.getValue(k + s).let { ap(ms[it], B[it].p) }
        val h = pt("hip"); val k = pt("knee"); val a = pt("ankle")
        val ai = BI.getValue("ankle$s")
        val t = ap(ms[ai], B[ai].end!!)
        val hk = DoubleArray(3) { h[it] + (k[it] - h[it]) * .25 }
        return listOf(Triple(hk, k, .062), Triple(k, a, .047), Triple(a, t, .035))
    }

    private fun legClear(ms: Array<DoubleArray>): Double {
        val l = legCaps(ms, "L"); val r = legCaps(ms, "R")
        var m = 1e9
        for (a in l) for (b in r) m = min(m, segDist(a.first, a.second, b.first, b.second) - a.third - b.third)
        return m
    }

    private fun segDist(p1: DoubleArray, q1: DoubleArray, p2: DoubleArray, q2: DoubleArray): Double {
        val d1 = sub(q1, p1); val d2 = sub(q2, p2); val r = sub(p1, p2)
        val a = dot(d1, d1); val e = dot(d2, d2); val f = dot(d2, r); val c = dot(d1, r); val b = dot(d1, d2)
        val den = a * e - b * b
        var s = if (den > 1e-9) ((b * f - c * e) / den).coerceIn(0.0, 1.0) else 0.0
        var t = (b * s + f) / e
        if (t < 0) { t = 0.0; s = (-c / a).coerceIn(0.0, 1.0) } else if (t > 1) { t = 1.0; s = ((b - c) / a).coerceIn(0.0, 1.0) }
        val x = DoubleArray(3) { p1[it] + d1[it] * s - p2[it] - d2[it] * t }
        return sqrt(dot(x, x))
    }

    // ---------- 4×4 column-major helpers (same layout as the reference) ----------
    internal fun ident() = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0)
    internal fun mT(x: Double, y: Double, z: Double) = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, x, y, z, 1.0)
    internal fun mR(ax: Char, a: Double): DoubleArray {
        val c = cos(a); val s = sin(a)
        return when (ax) {
            'x' -> doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, c, s, 0.0, 0.0, -s, c, 0.0, 0.0, 0.0, 0.0, 1.0)
            'y' -> doubleArrayOf(c, 0.0, -s, 0.0, 0.0, 1.0, 0.0, 0.0, s, 0.0, c, 0.0, 0.0, 0.0, 0.0, 1.0)
            else -> doubleArrayOf(c, s, 0.0, 0.0, -s, c, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0)
        }
    }
    internal fun mAx(x: Double, y: Double, z: Double, a: Double): DoubleArray {
        val c = cos(a); val s = sin(a); val t = 1 - c
        return doubleArrayOf(t * x * x + c, t * x * y + s * z, t * x * z - s * y, 0.0, t * x * y - s * z, t * y * y + c, t * y * z + s * x, 0.0,
            t * x * z + s * y, t * y * z - s * x, t * z * z + c, 0.0, 0.0, 0.0, 0.0, 1.0)
    }
    internal fun mul(a: DoubleArray, b: DoubleArray): DoubleArray {
        val o = DoubleArray(16)
        for (i in 0 until 4) for (j in 0 until 4) {
            var s = 0.0
            for (k in 0 until 4) s += a[k * 4 + j] * b[i * 4 + k]
            o[i * 4 + j] = s
        }
        return o
    }
    fun ap(m: DoubleArray, p: FloatArray) = doubleArrayOf(
        m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12],
        m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13],
        m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14],
    )
    private fun sub(a: DoubleArray, b: DoubleArray) = DoubleArray(3) { a[it] - b[it] }
    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

}
