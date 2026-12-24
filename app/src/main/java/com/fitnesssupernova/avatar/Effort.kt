package com.fitnesssupernova.avatar

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Who has to work to hold the pose, and the time behind it: effort builds and fades, soft flesh and fat lag behind the bones
 * (35_effort.js, solveEffort and liveStep).
 */
class Effort(private val sim: AvatarSim) {
    private val sk = sim.sk
    private val fb = sim.fb
    private val NU = fb.NU
    val EFF = FloatArray(fb.NR)
    /** muscles flexed by hand, 0-1 */
    val HOLD = FloatArray(fb.NR)
    var tense = 0.0
    var squeeze = 0.0
    /** muscles a movement squeezes on purpose, beyond what gravity asks */
    val brace = HashMap<String, Double>()
    var braceBy = 0.0

    private class Seg(val b: Int, val p: DoubleArray, val m: Double)
    private class Jx(val b: Int, val n: Int, val k: String, val leg: Boolean, val S: String, val segs: List<Seg>, val wt: DoubleArray, val pas: Double) { val dofs = IntArray(n) }
    private class FJx(val j: Jx, val w: DoubleArray)
    private class Ex(val j: Jx, val v: DoubleArray)
    private class RowE(val r: SimRow, val ef: List<Fiber>, val fjx: List<List<FJx>>, val jx: MutableList<Jx>, var ex: Ex?) {
        var G = DoubleArray(0); var nn = 0.0
    }
    private val segs: List<Seg>
    private val JX: List<Jx>
    private val ND: Int
    private val rows: List<RowE>
    private val TQ: DoubleArray; private val RES: DoubleArray; private val AXS: Array<DoubleArray>

    private fun below(b0: Int, root: Int): Boolean { var b = b0; while (b >= 0) { if (b == root) return true; b = sk.bones[b].par }; return false }

    init {
        val S0 = doubleArrayOf(.19, 1.415, -.012); val E0 = doubleArrayOf(.255, 1.13, -.03); val W0 = doubleArrayOf(.315, .88, 0.0)
        val H0 = doubleArrayOf(.09, .88, 0.0); val K0 = doubleArrayOf(.105, .49, .01); val A0 = doubleArrayOf(.117, .075, -.01)
        fun mix3(a: DoubleArray, b: DoubleArray, t: Double) = DoubleArray(3) { a[it] + (b[it] - a[it]) * t }
        val sg = ArrayList<Seg>()
        fun seg(k: String, p: DoubleArray, m: Double) = sg.add(Seg(sk.bi[k]!!, p, m))
        seg("pelvis", doubleArrayOf(0.0, .95, -.01), .12); seg("l2", doubleArrayOf(0.0, 1.08, 0.0), .14); seg("t2", doubleArrayOf(0.0, 1.31, 0.0), .19); seg("head", doubleArrayOf(0.0, 1.68, .01), .08)
        for (S in listOf("L", "R")) {
            fun m(p: DoubleArray) = if (S == "L") p else doubleArrayOf(-p[0], p[1], p[2])
            seg("shoulder$S", m(mix3(S0, E0, .45)), .028); seg("tw1$S", m(mix3(E0, W0, .43)), .016); seg("wrist$S", m(doubleArrayOf(.332, .80, .01)), .006)
            seg("hip$S", m(mix3(H0, K0, .42)), .10); seg("knee$S", m(mix3(K0, A0, .43)), .0465); seg("ankle$S", m(doubleArrayOf(.12, .03, .05)), .0145)
        }
        segs = sg
        val PAS = mapOf("waist" to 8.0, "chest" to 6.0, "neck" to 1.5, "girdle" to 4.0, "shoulder" to .8, "elbow" to .6, "wrist" to .6, "hip" to 9.0, "knee" to 6.0, "ankle" to 5.0)
        val jts = arrayListOf("waist" to 3, "chest" to 3, "neck" to 3)
        for (S in listOf("L", "R")) jts.addAll(listOf("girdle$S" to 3, "shoulder$S" to 3, "elbow$S" to 1, "wrist$S" to 3, "hip$S" to 3, "knee$S" to 1, "ankle$S" to 1))
        JX = jts.map { (k, n) ->
            val b = sk.bi[k]!!
            Jx(b, n, k, Regex("^(hip|knee|ankle)").containsMatchIn(k), k.takeLast(1), segs.filter { below(it.b, b) },
                if (n < 3) doubleArrayOf(1.0) else if (k.startsWith("girdle")) doubleArrayOf(.4, .3, .5) else if (k.startsWith("shoulder")) doubleArrayOf(1.0, .12, 1.0) else doubleArrayOf(1.0, .35, 1.0),
                PAS[k.replace(Regex("[LR]$"), "")] ?: PAS[k] ?: 0.0)
        }
        var nd = 0
        for (j in JX) for (a in 0 until j.n) j.dofs[a] = nd++
        ND = nd
        // which share of each node hangs from beyond each joint
        val fjx = fb.fib.map { f ->
            JX.mapNotNull { j ->
                val w = DoubleArray(NU); var lo = 1.0; var hi = 0.0
                for (i in 0 until NU) {
                    var s = 0.0
                    for (q in 0 until 4) { val x = fb.WW[(f.n0 + i) * 4 + q].toDouble(); if (x != 0.0 && below(fb.WI[(f.n0 + i) * 4 + q], j.b)) s += x }
                    w[i] = s; lo = min(lo, s); hi = max(hi, s)
                }
                if (hi - lo > .5) FJx(j, w) else null
            }
        }
        val VIA = mapOf("rf" to ("knee" to doubleArrayOf(-.044)), "vl" to ("knee" to doubleArrayOf(-.044)), "vm" to ("knee" to doubleArrayOf(-.044)), "vi" to ("knee" to doubleArrayOf(-.044)),
            "gasm" to ("ankle" to doubleArrayOf(.05)), "gasl" to ("ankle" to doubleArrayOf(.05)), "sol" to ("ankle" to doubleArrayOf(.05)), "plant" to ("ankle" to doubleArrayOf(.05)),
            "dela" to ("shoulder" to doubleArrayOf(-.02, 0.0, .006)), "dell" to ("shoulder" to doubleArrayOf(0.0, 0.0, .016)), "delp" to ("shoulder" to doubleArrayOf(.012, 0.0, 0.0)), "supra" to ("shoulder" to doubleArrayOf(0.0, 0.0, .008)))
        rows = fb.rows.map { r ->
            val fs = if (r.nf == 1) listOf(0) else listOf(1, 2, 3)
            val ef = fs.map { fb.fib[r.f0 + it] }
            val e = RowE(r, ef, ef.map { fjx[fb.fib.indexOf(it)] }, fjx[r.f0 + fs[0]].map { it.j }.toMutableList(), null)
            VIA[r.id]?.let { (k, v) ->
                val j = JX.first { it.k == k + r.S }
                e.ex = Ex(j, DoubleArray(v.size) { a -> if (a > 0) v[a] * r.sx else v[a] })
                if (j !in e.jx) e.jx.add(j)
            }
            e.G = DoubleArray(e.jx.size * 3)
            e
        }
        TQ = DoubleArray(ND); RES = DoubleArray(ND); AXS = Array(ND) { DoubleArray(3) }
    }

    private fun com(): DoubleArray {
        var x = 0.0; var y = 0.0; var z = 0.0; var m = 0.0
        for (s in segs) { val p = sk.ptB(s.b, s.p); x += p[0] * s.m; y += p[1] * s.m; z += p[2] * s.m; m += s.m }
        return doubleArrayOf(x / m, y / m, z / m)
    }

    private class Foot(val h: DoubleArray, val b: DoubleArray, val on: Boolean, val fl: Boolean) { var p = DoubleArray(3); var q = DoubleArray(3); var f = 0.0 }

    fun solveEffort(sweeps: Int = 5) {
        val X = fb.X; val JP = sk.JP; val RM = sk.RM
        // floor: weight shared by the feet that touch it, as close to the balance point as the foot allows
        val c = com(); val W = sim.weight(); val LD = sim.loadsNow(); val tot = W * GR + LD.down; val CT = sim.contactsNow(tot); val ft = tot * CT.feet
        val foot = HashMap<String, Foot>(); val near = ArrayList<String>()
        for (S in listOf("L", "R")) {
            val g = if (S == "L") 1.0 else -1.0
            val h = sk.ptB(sk.bi["ankle$S"]!!, doubleArrayOf(g * .117, 0.0, -.055)); val b = sk.ptB(sk.bi["toes$S"]!!, doubleArrayOf(g * .128, 0.0, .135))
            val y = min(h[1], b[1])
            foot[S] = Foot(h, b, y < .035, h[1] < .03)
            if (foot[S]!!.on) near.add(S)
        }
        if (near.isNotEmpty()) {
            var k = .5
            if (near.size == 2) {
                val L = foot["L"]!!; val R = foot["R"]!!
                val a = DoubleArray(3) { (L.h[it] + L.b[it]) * .5 }; val b = DoubleArray(3) { (R.h[it] + R.b[it]) * .5 }
                val d = DoubleArray(3) { b[it] - a[it] }; val l = d[0] * d[0] + d[2] * d[2]
                k = if (l > 1e-4) clamp(((c[0] - a[0]) * d[0] + (c[2] - a[2]) * d[2]) / l, .08, .92) else .5
            }
            for (S in near) {
                val f = foot[S]!!
                val d = DoubleArray(3) { f.b[it] - f.h[it] }
                var t = ((c[0] * .0 + (c[2] - f.h[2])) * d[2]) / (d[2] * d[2] + 1e-5)
                if (near.size == 2 && abs(foot["L"]!!.h[2] - foot["R"]!!.h[2]) > .12) t = .55
                t = if (f.fl) clamp(t, .05, 1.0) else 1.0
                f.p = DoubleArray(3) { f.h[it] + d[it] * t }
                f.q = doubleArrayOf(f.p[0], 0.0, if (near.size == 1 || t < .99) f.p[2] else mix(f.p[2], c[2], .85))
                f.f = ft * (if (near.size == 1) 1.0 else if (S == "L") 1 - k else k)
            }
        }
        val T = DoubleArray(3)
        for (j in JX) {
            val J = JP[j.b]; val Rj = RM[j.b]
            T.fill(0.0)
            fun push(p: DoubleArray, fy: Double, fx: Double = 0.0, fz: Double = 0.0) {
                val x = p[0] - J[0]; val y = p[1] - J[1]; val z = p[2] - J[2]
                T[0] += y * fz - z * fy; T[1] += z * fx - x * fz; T[2] += x * fy - y * fx
            }
            for (s in j.segs) push(sk.ptB(s.b, s.p), -s.m * W * GR)
            for (L in LD.list) if (below(L.b, j.b)) push(L.p, L.f[1], L.f[0], L.f[2])
            for (q in CT.list) if (below(q.b, j.b)) push(q.p, q.f)
            val fS = foot[j.S]
            if (j.leg && fS != null && fS.f != 0.0) {
                val p = if (j.k.startsWith("ankle")) fS.p else fS.q
                val k = (if (near.size == 2) .65 else .5) / max(c[1], .4)
                push(p, fS.f, (c[0] - p[0]) * k * fS.f, (c[2] - p[2]) * k * fS.f)
            }
            for (a in 0 until j.n) {
                val d = j.dofs[a]; val ax = AXS[d]
                if (j.n == 1) { val P = RM[sk.bones[j.b].par]; ax[0] = P[0]; ax[1] = P[3]; ax[2] = P[6] } else { ax[0] = Rj[a]; ax[1] = Rj[3 + a]; ax[2] = Rj[6 + a] }
                val q = -(ax[0] * T[0] + ax[1] * T[1] + ax[2] * T[2])
                TQ[d] = sign(q) * max(0.0, abs(q) - j.pas) * j.wt[a]
            }
        }
        // leverage: -dLength/dAngle, from the solved paths
        for (e in rows) {
            val r = e.r
            val g = if (r.g == 0.0) 1.0 else r.g
            if (r.F0 == 0.0) continue
            val nf = e.ef.size
            e.nn = 0.0
            for ((q, j) in e.jx.withIndex()) {
                val J = JP[j.b]
                var tx = 0.0; var ty = 0.0; var tz = 0.0
                for ((fi, f) in e.ef.withIndex()) {
                    val w = e.fjx[fi].firstOrNull { it.j === j } ?: continue
                    val n0 = f.n0; val W_ = w.w
                    for (i in 1 until NU) {
                        val a = (n0 + i - 1) * 3; val b = a + 3
                        var dx = X[b] - X[a].toDouble(); var dy = X[b + 1] - X[a + 1].toDouble(); var dz = X[b + 2] - X[a + 2].toDouble()
                        val l = sqrt(dx * dx + dy * dy + dz * dz).takeIf { it != 0.0 } ?: 1.0
                        dx /= l; dy /= l; dz /= l
                        for (side in 0 until 2) {
                            val p = if (side == 0) b else a; val s = if (side == 0) W_[i] else -W_[i - 1]
                            if (s == 0.0) continue
                            val rx = X[p] - J[0]; val ry = X[p + 1] - J[1]; val rz = X[p + 2] - J[2]
                            tx += s * (ry * dz - rz * dy); ty += s * (rz * dx - rx * dz); tz += s * (rx * dy - ry * dx)
                        }
                    }
                }
                for (a in 0 until 3) {
                    e.G[q * 3 + a] = 0.0
                    if (a < j.n) {
                        val ax = AXS[j.dofs[a]]
                        var v = -clamp((ax[0] * tx + ax[1] * ty + ax[2] * tz) / nf, -.09, .09) * r.F0 * g
                        val ex = e.ex
                        if (ex != null && ex.j === j) v += (ex.v.getOrElse(a) { 0.0 }) * r.F0 * g
                        v *= j.wt[a]
                        e.G[q * 3 + a] = v; e.nn += v * v
                    }
                }
            }
        }
        TQ.copyInto(RES)
        for (e in rows) if (e.r.F0 != 0.0 && EFF[e.r.i] != 0f) for ((q, j) in e.jx.withIndex()) for (a in 0 until j.n) RES[j.dofs[a]] -= e.G[q * 3 + a] * EFF[e.r.i]
        // small steps first, so the load spreads over everything that can help instead of landing on the first muscle asked
        for (s in 0 until sweeps) for (e in rows) {
            val r = e.r
            if (r.F0 == 0.0 || e.nn == 0.0) continue
            val lam = 150 * (COST[r.id] ?: 1.0)
            var d = 0.0
            for ((q, j) in e.jx.withIndex()) for (a in 0 until j.n) d += e.G[q * 3 + a] * RES[j.dofs[a]]
            val old = EFF[r.i].toDouble()
            val nw = clamp(old + (d - lam * old) / (e.nn + lam) * (if (s < sweeps - 1) .2 else .6), 0.0, 1.0)
            if (nw != old) {
                val ch = nw - old
                EFF[r.i] = nw.toFloat()
                for ((q, j) in e.jx.withIndex()) for (a in 0 until j.n) RES[j.dofs[a]] -= e.G[q * 3 + a] * ch
            }
        }
    }

    // ---------- time ----------
    private class Jig { var p: DoubleArray? = null; val v = DoubleArray(3); var o = DoubleArray(3); var bv = DoubleArray(3) }
    private val JG = Array(fb.NR) { Jig() }
    private class FatQ(var p: DoubleArray) { val b = DoubleArray(3); val v = DoubleArray(3) }
    private val FQ = arrayOfNulls<FatQ>(fb.NR)
    private val FW = DoubleArray(fb.NR)
    private var fjP: DoubleArray? = null; private val fjB = DoubleArray(3); private val fjV = DoubleArray(3)

    private fun mid(r: SimRow): DoubleArray { val f = fb.fib[r.f0 + (if (r.sheet) 2 else 0)]; val p = (f.n0 + (NU shr 1)) * 3; return doubleArrayOf(fb.X[p].toDouble(), fb.X[p + 1].toDouble(), fb.X[p + 2].toDouble()) }

    /** one step of [dt] seconds; true while anything still moves */
    fun liveStep(dt: Double, settle: Boolean): Boolean {
        var moving = false
        val ACTV = fb.ACTV
        val rate = if (settle) 1.0 else 1 - exp(-dt / .11)
        for (r in fb.rows) {
            val t = maxOf(EFF[r.i].toDouble(), if (r.F0 != 0.0) max(tense, squeeze) * .95 else 0.0, HOLD[r.i].toDouble(), (brace[r.id] ?: 0.0) * braceBy)
            val a = ACTV[r.i].toDouble(); val n = a + (t - a) * rate
            if (abs(n - a) > .002) moving = true
            ACTV[r.i] = n.toFloat()
            // flexed on purpose, apart from the effort of holding a pose: only this draws the muscle on the skin
            val w = if (r.F0 != 0.0) maxOf(tense, squeeze, HOLD[r.i].toDouble()) else 0.0
            val c = r.own; val m = if (settle) w else c + (w - c) * rate
            if (abs(w - m) > .004) moving = true
            r.own = if (abs(w - m) > .004) m else w
        }
        val st = max(1, ceil(dt / .008).toInt()); val h = dt / st; val dd = max(dt, .004)
        for (r in fb.rows) {
            val g = JG[r.i]
            if (r.ten || settle) { r.jig = null; g.p = null; g.o = DoubleArray(3); g.v.fill(0.0); continue }
            val c = mid(r)
            val gp = g.p
            if (gp == null) { g.p = c; g.bv = DoubleArray(3); continue }
            val a = ACTV[r.i].toDouble()
            val soft = clamp((if (r.g == 0.0) 1.0 else r.g) * .9, .5, 1.8) * min(1.0, r.H.max() / .02)
            val k = mix(420.0, 1700.0, a) / sqrt(soft); val d = mix(9.0, 26.0, a)
            var e = 0.0
            for (q in 0 until 3) {
                val v = (c[q] - gp[q]) / dd; val acc = clamp((v - g.bv[q]) / dd, -60.0, 60.0)
                g.bv[q] = v
                repeat(st) { g.v[q] += (-k * g.o[q] - d * g.v[q] - acc * .55) * h; g.o[q] += g.v[q] * h }
                g.o[q] = clamp(g.o[q], -.012, .012)
                e += abs(g.o[q]) + abs(g.v[q]) * .02
            }
            g.p = c
            if (e > 2e-4) moving = true
            r.jig = if (e > 1e-5) g.o else null
        }
        // fat over a muscle: pushed out by the flex a moment later, overshooting a little (ff), swinging behind every movement (fo)
        val thick = clamp((fb.build.fat - 6) / 22, 0.0, 1.0)
        for (r in fb.rows) {
            val w = fb.flexed(ACTV[r.i].toDouble())
            if (settle || r.act.isNaN() || abs(w - r.act) < .003) r.act = w else { r.act += (w - r.act) * (1 - exp(-dt / .08)); moving = true }
            val t = r.act * fb.roomOf(r)
            if (r.ten || settle || thick <= 0) { r.ff = t; FW[r.i] = 0.0; r.fo = null; FQ[r.i] = null; continue }
            if (r.ff.isNaN()) { r.ff = t; FW[r.i] = 0.0 }
            repeat(st) { FW[r.i] += (mix(420.0, 240.0, thick) * (t - r.ff) - mix(15.0, 7.0, thick) * FW[r.i]) * h; r.ff += FW[r.i] * h }
            if (abs(t - r.ff) + abs(FW[r.i]) * .05 > .004) moving = true else { r.ff = t; FW[r.i] = 0.0 }
            val c = mid(r)
            val q = FQ[r.i] ?: FatQ(c).also { FQ[r.i] = it }
            val o = r.fo ?: DoubleArray(3).also { r.fo = it }
            var e = 0.0
            for (k in 0 until 3) {
                val v = (c[k] - q.p[k]) / dd; val acc = clamp((v - q.b[k]) / dd, -45.0, 45.0)
                q.b[k] = v
                repeat(st) { q.v[k] += (-230 * o[k] - 9 * q.v[k] - acc * .5) * h; o[k] += q.v[k] * h }
                o[k] = clamp(o[k], -.018, .018)
                e += abs(o[k]) + abs(q.v[k]) * .03
            }
            q.p = c
            if (e > 3e-4) moving = true else o.fill(0.0)
        }
        // the fat layer hangs on the trunk like a soft weight
        val J = sk.JP[sk.bi["l2"]!!]; val c = doubleArrayOf(J[0], J[1], J[2]); val sagO = sim.sagO
        val fp = fjP
        if (settle || fp == null) { fjP = c; fjB.fill(0.0); fjV.fill(0.0); sagO.fill(0.0) } else {
            var e = 0.0
            for (q in 0 until 3) {
                val v = (c[q] - fp[q]) / dd; val a = clamp((v - fjB[q]) / dd, -30.0, 30.0)
                fjB[q] = v
                repeat(st) { fjV[q] += (-210 * sagO[q] - 7 * fjV[q] - a * .55) * h; sagO[q] = clamp(sagO[q] + fjV[q] * h, -.02, .02) }
                e += abs(sagO[q]) + abs(fjV[q]) * .05
            }
            fjP = c
            if (e > 4e-4) moving = true else sagO.fill(0.0)
        }
        return moving
    }

    companion object {
        const val GR = 9.81
        val COST = mapOf("iobl" to 8.0, "eobl" to 4.0, "rect" to 5.0, "infra" to 2.0, "omo" to 5.0, "supra" to 3.0, "anc" to 3.0, "scm" to 2.5, "levs" to 2.0, "rhomb" to 1.5, "sm" to 1.3, "plant" to 4.0)
    }
}
