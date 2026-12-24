package com.fitnesssupernova.avatar

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Arms and legs kept outside the body (25_range.js resolveArms, resolveLegs): the drawn limbs give way, the pose keeps its
 * numbers (the returned undo puts the angles back once the frame is solved).
 */
class Range(private val sim: AvatarSim, st: JsonObject) {
    private val sk = sim.sk
    private val fb = sim.fb
    private val build get() = sim.build
    private val HANDP = st.da("HANDP")
    private val HANDPm = doubleArrayOf(-HANDP[0], HANDP[1], HANDP[2])
    /** the trunk's big ellipsoids: bone, centre, radii */
    private class Ell(val b: Int, val c: DoubleArray, val r: DoubleArray)
    private val trk = st["TRK"]!!.jsonArray.map { e -> val o = e.jsonObject; Ell(o["b"]!!.jsonPrimitive.int, o.da("c"), o.da("r")) }
    private val ankleEnd = mapOf("L" to "ankleL", "R" to "ankleR").mapValues { (_, k) ->
        (st["BONES"]!!.jsonArray.first { it.jsonObject["k"]!!.jsonPrimitive.content == k }.jsonObject["end"] as JsonArray).map { it.jsonPrimitive.content.toDouble() }.toDoubleArray()
    }

    private fun bi(k: String) = sk.bi[k]!!
    private fun jp(k: String) = sk.JP[bi(k)]
    private fun ptB(k: String, p: DoubleArray) = sk.ptB(bi(k), p)
    private fun mix3(a: DoubleArray, b: DoubleArray, t: Double) = DoubleArray(3) { a[it] + (b[it] - a[it]) * t }
    private fun reg(k: String) = build.reg[k] ?: 0.0
    private fun bulkOf(vararg r: String) = clamp((build.mass - 60) / 40 + r.sumOf { reg(it) } / r.size / 130, 0.0, 1.0)
    private fun softFat() = clamp((build.fat - 28) / 17, 0.0, 1.0)
    fun elbHi() = Math.round(145 - 16 * bulkOf("arms", "fore") - 5 * softFat()).toDouble()
    private fun legFatR() = mix(fb.fatMax() * (.24 + .30 * sim.fatPlD()[1]), .0105 * sim.femC()[0], build.fem)

    private fun dEll(o: Ell, x: Double, y: Double, z: Double): Double {
        val r = o.r; val px = (x - o.c[0]) / r[0]; val py = (y - o.c[1]) / r[1]; val pz = (z - o.c[2]) / r[2]
        val k0 = sqrt(px * px + py * py + pz * pz); val a = px / r[0]; val b = py / r[1]; val c = pz / r[2]; val k1 = sqrt(a * a + b * b + c * c)
        return if (k1 > 1e-9) k0 * (k0 - 1) / k1 else -min(r[0], min(r[1], r[2]))
    }
    private fun segPt(a: DoubleArray, b: DoubleArray, p: DoubleArray): Double {
        val d = DoubleArray(3) { b[it] - a[it] }; val l = d[0] * d[0] + d[1] * d[1] + d[2] * d[2]
        val t = if (l > 1e-9) clamp(((p[0] - a[0]) * d[0] + (p[1] - a[1]) * d[1] + (p[2] - a[2]) * d[2]) / l, 0.0, 1.0) else 0.0
        return vlen(DoubleArray(3) { p[it] - (a[it] + d[it] * t) })
    }

    // ---------- arms ----------
    private class Obs(val a: DoubleArray, val c: DoubleArray, val R: Double, val arm: Boolean)
    private fun armObs(S: String): List<Obs> {
        val O = if (S == "L") "R" else "L"; val h = build.fr["height"]!! / 180; val m = build.mass / 50 - 1
        val thk = (.060 + .012 * m) * h + legFatR(); val L = ArrayList<Obs>()
        L.add(Obs(ptB("neck", doubleArrayOf(0.0, 1.50, -.015)), ptB("neck", doubleArrayOf(0.0, 1.57, -.01)), .056 * h, false))
        L.add(Obs(ptB("head", doubleArrayOf(0.0, 1.655, .008)), ptB("head", doubleArrayOf(0.0, 1.712, -.004)), .093 * h, false))
        for (s in listOf("L", "R")) { val a = jp("hip$s"); val k = jp("knee$s"); L.add(Obs(mix3(a, k, .25), k, thk, false)) }
        val w = jp("wrist$O"); val e = jp("elbow$O")
        L.add(Obs(mix3(e, w, .15), ptB("wrist$O", if (O == "L") HANDP else HANDPm), .031 * h, true))
        if (build.fem > .5) { val r = sim.bustC()[0]; for (s in listOf(1.0, -1.0)) { val p = ptB("t2", doubleArrayOf(s * .084, 1.305, .075 + r * .35)); L.add(Obs(p, p, .040 + r * .62, false)) } }
        return L
    }
    private fun armGaps(S: String, obs: List<Obs>): DoubleArray {
        val h = build.fr["height"]!! / 180; val m = 1 + .22 * (build.mass / 50 - 1)
        val s = jp("shoulder$S"); val e = jp("elbow$S"); val w = jp("wrist$S"); val hp = ptB("wrist$S", if (S == "L") HANDP else HANDPm)
        val P = listOf(mix3(s, e, .72) to .040 * m, e to .036 * m, mix3(e, w, .35) to .037 * m, mix3(e, w, .72) to .029 * m, w to .026, hp to .026)
        val skin = .016 + .010 * m + (if (build.fem > .5) .0075 * sim.femC()[1] else fb.fatMax() * .7)
        return DoubleArray(P.size) { j ->
            val (p, r) = P[j]
            var g = 1.0
            for (o in trk) { val q = sk.toRest(o.b, p); g = min(g, dEll(o, q[0], q[1], q[2]) * h) }
            g -= r * h + skin * h
            for (o in obs) if (!(o.arm && j < 2)) g = min(g, segPt(o.a, o.c, p) - o.R - r * h)
            g
        }
    }
    private var restGap: Map<String, DoubleArray>? = null
    private var gapKey = ""
    private class Way { var k: DoubleArray? = null; var d = DoubleArray(4); var w: DoubleArray? = null }
    private val WAY = mapOf("L" to Way(), "R" to Way())

    fun resolveArms(): (() -> Unit)? {
        val key = listOf(build.fem, build.mass, build.fat, build.place, build.bust, build.reg.toSortedMap(), build.fr.toSortedMap()).toString()
        if (gapKey != key) {
            gapKey = key
            val keep = sk.bones.map { it.a }
            for (b in sk.bones) b.a = Ang()
            sk.solveFK()
            restGap = mapOf("L" to armGaps("L", armObs("L")), "R" to armGaps("R", armObs("R")))
            for ((i, b) in sk.bones.withIndex()) b.a = keep[i]
            sk.solveFK()
        }
        val undo = ArrayList<() -> Unit>(); var any = false
        for (S in listOf("L", "R")) {
            val sh = sk.bone("shoulder$S").a; val el = sk.bone("elbow$S").a
            val get = arrayOf({ sh.x }, { sh.z }, { sh.y }, { el.x })
            val put = arrayOf<(Double) -> Unit>({ sh.x = it }, { sh.z = it }, { sh.y = it }, { el.x = it })
            val k0 = DoubleArray(4) { get[it]() }; val W = WAY[S]!!
            // start from where the arm gave way last time, so it stays on the same side of the body while the pose changes little
            val near = W.k?.let { k -> k0.indices.all { abs(k0[it] - k[it]) < 22 } } ?: false
            W.k = k0
            val had = near && W.d.any { abs(it) > .05 }
            if (!near) W.d = DoubleArray(4)
            val obs = armObs(S); val RG = restGap!![S]!!
            fun bad() = armGaps(S, obs).let { g -> DoubleArray(g.size) { j -> min(0.0, g[j] - min(0.0, RG[j] - .002)) } }
            var f = bad()
            val restore = { for (q in 0 until 4) put[q](k0[q]) }
            if (!had && f.none { it < -.0005 }) {
                W.d = DoubleArray(4)
                val ww = W.w
                if (fb.glideOn && ww != null && ww.any { abs(it) > 4 }) {
                    for (q in 0 until 4) ww[q] *= .7
                    undo.add(restore); any = true; fb.glideMore = true
                    for (q in 0 until 4) put[q](k0[q] + ww[q]); sk.solveArm(S)
                } else W.w = null
                continue
            }
            undo.add(restore); any = true
            val mu = doubleArrayOf(1.1e-4, 1.0e-4, .7e-4, 1.3e-4); val lo = doubleArrayOf(-60.0, -50.0, -90.0, 0.0); val hi = doubleArrayOf(180.0, 180.0, 90.0, elbHi())
            val cur = DoubleArray(4) { clamp(k0[it] + W.d[it], lo[it], hi[it]) }
            fun set() { for (q in 0 until 4) put[q](cur[q]); sk.solveArm(S) }
            set(); f = bad()
            if (!had && f.min() < -.03) {
                var bst = f.min(); var b0 = cur.copyOf()
                for (t in arrayOf(doubleArrayOf(0.0, 35.0, 0.0), doubleArrayOf(35.0, 0.0, 0.0), doubleArrayOf(-35.0, 0.0, 0.0), doubleArrayOf(25.0, 25.0, 25.0), doubleArrayOf(0.0, 0.0, 40.0))) {
                    cur[0] = clamp(k0[0] + t[0], lo[0], hi[0]); cur[1] = clamp(k0[1] + t[1], lo[1], hi[1]); cur[2] = clamp(k0[2] + t[2], lo[2], hi[2])
                    set()
                    val g = bad().min()
                    if (g > bst + .012) { bst = g; b0 = cur.copyOf() }
                }
                b0.copyInto(cur); set(); f = bad()
            }
            fun cost(): Double { var c = 0.0; for (v in f) c += v * v; for (q in 0 until 4) { val v = mu[q] * (cur[q] - k0[q]); c += v * v }; return c }
            var c0 = cost(); var lam = 3e-8
            for (it in 0 until 10) {
                val J = Array(4) { q ->
                    val h = if (cur[q] + 2 > hi[q]) -2.0 else 2.0
                    cur[q] += h; set(); val g = bad(); cur[q] -= h
                    DoubleArray(g.size) { j -> (g[j] - f[j]) / h }
                }
                val M = Array(4) { a ->
                    DoubleArray(5) { b ->
                        if (b < 4) { var s = 0.0; for (j in f.indices) s += J[a][j] * J[b][j]; s + (if (a == b) mu[a] * mu[a] + lam else 0.0) }
                        else { var s = 0.0; for (j in f.indices) s += J[a][j] * f[j]; -s - mu[a] * mu[a] * (cur[a] - k0[a]) }
                    }
                }
                for (c in 0 until 4) {
                    var p = c
                    for (r in c + 1 until 4) if (abs(M[r][c]) > abs(M[p][c])) p = r
                    val t = M[c]; M[c] = M[p]; M[p] = t
                    for (r in 0 until 4) if (r != c) { val q = M[r][c] / M[c][c]; for (k in c until 5) M[r][k] -= q * M[c][k] }
                }
                val old = cur.copyOf(); val fo = f; var stp = 0.0
                for (q in 0 until 4) { val d = clamp(M[q][4] / M[q][q], -9.0, 9.0); cur[q] = clamp(cur[q] + d, lo[q], hi[q]); stp = max(stp, abs(cur[q] - old[q])) }
                set(); f = bad(); val c1 = cost()
                if (c1 > c0) { old.copyInto(cur); f = fo; lam *= 8; if (lam > 1e-3) break } else { c0 = c1; lam = max(lam / 3, 1e-9); if (stp < .04) break }
            }
            W.d = DoubleArray(4) { cur[it] - k0[it] }
            if (fb.glideOn) {
                val w0 = W.w ?: DoubleArray(4)
                val big = (0 until 4).maxOf { abs(W.d[it] - w0[it]) }
                if (big > 9) {
                    val t = max(9 / big, .25)
                    val ww = DoubleArray(4) { mix(w0[it], W.d[it], t) }; W.w = ww
                    for (q in 0 until 4) cur[q] = clamp(k0[q] + ww[q], lo[q], hi[q])
                    fb.glideMore = true
                } else W.w = W.d.copyOf()
            } else W.w = W.d.copyOf()
            set()
        }
        if (any) sk.solveFK()
        return if (any) { { undo.forEach { it() } } } else null
    }

    // ---------- legs: capsules kept from passing through each other ----------
    private fun segDist(p1: DoubleArray, q1: DoubleArray, p2: DoubleArray, q2: DoubleArray): Double {
        fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        val d1 = DoubleArray(3) { q1[it] - p1[it] }; val d2 = DoubleArray(3) { q2[it] - p2[it] }; val r = DoubleArray(3) { p1[it] - p2[it] }
        val a = dot(d1, d1); val e = dot(d2, d2); val f = dot(d2, r); val c = dot(d1, r); val b = dot(d1, d2); val den = a * e - b * b
        var s = if (den > 1e-9) clamp((b * f - c * e) / den, 0.0, 1.0) else 0.0
        var t = (b * s + f) / e
        if (t < 0) { t = 0.0; s = clamp(-c / a, 0.0, 1.0) } else if (t > 1) { t = 1.0; s = clamp((b - c) / a, 0.0, 1.0) }
        return vlen(DoubleArray(3) { p1[it] + d1[it] * s - (p2[it] + d2[it] * t) })
    }
    private fun legClear(): Double {
        val h = build.fr["height"]!! / 180; val m = build.mass / 50 - 1
        val th = 1 + max(-.2, (m + reg("thighs") / 110) * .30); val ca = 1 + max(-.2, (m + reg("calves") / 110) * .2); val fem = build.fem
        val fat = mix(fb.fatMax() * (.24 + .30 * sim.fatPlD()[1]), .0105 * sim.femC()[0], fem) + .003; val lt = 1 - .17 * fem
        fun caps(S: String): List<Triple<DoubleArray, DoubleArray, Double>> {
            val hh = jp("hip$S"); val k = jp("knee$S"); val a = jp("ankle$S"); val t = ptB("ankle$S", ankleEnd[S]!!)
            return listOf(Triple(mix3(hh, k, .36), mix3(hh, k, .62), (.0775 * th * lt + fat) * h), Triple(mix3(hh, k, .62), k, (.060 * th * lt + fat * .75) * h),
                Triple(k, a, (.046 * ca * lt + fat * .4) * h), Triple(a, t, .036 * h))
        }
        val L = caps("L"); val R = caps("R"); var c = 1e9
        for (s in L) for (r in R) c = min(c, segDist(s.first, s.second, r.first, r.second) - s.third - r.third)
        return c
    }
    fun resolveLegs(): (() -> Unit)? {
        var c = legClear()
        if (c >= 0) return null
        val l = sk.bone("hipL").a; val r = sk.bone("hipR").a
        val keep = doubleArrayOf(l.z, l.y, r.z, r.y)
        var i = 0
        while (i < 90 && c < 0) {
            l.z = min(l.z + .7, 60.0); r.z = min(r.z + .7, 60.0)
            if (i > 45) { l.y *= .92; r.y *= .92 }
            sk.solveFK(); c = legClear(); i++
        }
        return { l.z = keep[0]; l.y = keep[1]; r.z = keep[2]; r.y = keep[3] }
    }
}
