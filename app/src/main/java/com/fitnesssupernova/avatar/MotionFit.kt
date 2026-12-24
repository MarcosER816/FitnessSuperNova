package com.fitnesssupernova.avatar

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A movement fitted to the avatar's own body. The app plans every movement on its average body; the avatar takes the same joint
 * angles, so with other proportions its hands and feet would miss what the planning body touched and its body could pass
 * through the equipment. Here, every frame:
 *  - the legs bend or stretch (hip, knee, ankle) so the toes and heels touch the floor or the platform where the app's did,
 *    and no foot goes through the floor;
 *  - the arms (shoulder, elbow) reach the bar, the handles or the bench the app's hands held, anywhere along them;
 *  - the equipment that stays put moves back where the avatar is bigger than the planning body (a backrest, a pad, a column),
 *    once for the whole movement.
 * Each limb is solved by damped least squares (as Range.kt does for arms), starting from the app's angles every frame.
 */
class MotionFit(private val sim: AvatarSim) {
    private val sk = sim.sk
    /** off: the app's angles as they are (to compare) */
    internal var on = enabled

    // ---------- the equipment that stays put ----------
    /** piece [i]'s rows now (axes scaled by its sizes, then the centre), with its offset */
    fun pieceRows(m: Mot, i: Int): DoubleArray {
        val np = m.pieces.size
        val r = DoubleArray(12) { m.lerpF(m.R, np * 12, i * 12 + it) }
        off[i]?.let { d -> r[3] += d[0]; r[7] += d[1]; r[11] += d[2] }
        return r
    }
    /** how far each piece that stays put was moved back for this avatar */
    val off = HashMap<Int, DoubleArray>()

    companion object {
        /** off: new avatars play movements as the app planned them (the debug demo's --ez nofit true, to compare) */
        @JvmField var enabled = true
        /** from [p] to the nearest point of a piece (box or cylinder with [r] rows): distance (negative inside) and that point */
        fun pieceNear(box: Boolean, r: DoubleArray, p: DoubleArray): Pair<Double, DoubleArray> {
            val M = arrayOf(doubleArrayOf(r[0], r[1], r[2]), doubleArrayOf(r[4], r[5], r[6]), doubleArrayOf(r[8], r[9], r[10]))
            val d = doubleArrayOf(p[0] - r[3], p[1] - r[7], p[2] - r[11])
            val l = solve3(M, d) ?: return 1e9 to p
            val ax = DoubleArray(3) { k -> sqrt(M[0][k] * M[0][k] + M[1][k] * M[1][k] + M[2][k] * M[2][k]) }
            val c = l.copyOf()
            val inside = if (box) (0 until 3).all { abs(l[it]) <= .5 } else abs(l[1]) <= .5 && hypot(l[0], l[2]) <= 1
            var depth = 0.0
            if (inside) {
                // out through the nearest face
                if (box) {
                    val k = (0 until 3).minBy { (.5 - abs(l[it])) * ax[it] }
                    depth = (.5 - abs(l[k])) * ax[k]; c[k] = if (l[k] >= 0) .5 else -.5
                } else {
                    val q = hypot(l[0], l[2]); val side = (1 - q) * min(ax[0], ax[2]); val cap = (.5 - abs(l[1])) * ax[1]
                    if (cap < side) { depth = cap; c[1] = if (l[1] >= 0) .5 else -.5 }
                    else { depth = side; if (q > 1e-9) { c[0] = l[0] / q; c[2] = l[2] / q } else c[0] = 1.0 }
                }
            } else if (box) for (k in 0 until 3) c[k] = c[k].coerceIn(-.5, .5)
            else { c[1] = c[1].coerceIn(-.5, .5); val q = hypot(c[0], c[2]); if (q > 1) { c[0] /= q; c[2] /= q } }
            val w = DoubleArray(3) { M[it][0] * c[0] + M[it][1] * c[1] + M[it][2] * c[2] + r[it * 4 + 3] }
            val dist = if (inside) -depth else vlen(DoubleArray(3) { p[it] - w[it] })
            return dist to w
        }

        private fun solve3(a: Array<DoubleArray>, v: DoubleArray): DoubleArray? {
            fun d3(m: Array<DoubleArray>) = m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])
            val det = d3(a)
            if (abs(det) < 1e-12) return null
            return DoubleArray(3) { c -> d3(Array(3) { r -> DoubleArray(3) { k -> if (k == c) v[r] else a[r][k] } }) / det }
        }

        /** the ends that can touch: where on which bone, the radius of the body there (before roundK) */
        private class End(val bone: String, val p: DoubleArray?, val r: Double)
        private fun end(k: String): End {
            val S = k.takeLast(1); val x = if (S == "L") 1.0 else -1.0
            return when {
                k.startsWith("grip") -> End("grip$S", null, 0.0)
                k.startsWith("toe") -> End("ankle$S", doubleArrayOf(.13 * x, .02, .15), .02)
                else -> End("ankle$S", doubleArrayOf(.117 * x, .03, -.06), .03)
            }
        }
    }

    private fun at(e: End): DoubleArray = e.p?.let { sim.bp(e.bone, it) } ?: sk.JP[sk.bi[e.bone]!!].copyOf()

    /** how far end [k] is from what the app's touched, as the app's was (0: as close), times how much it touches now */
    private fun miss(m: Mot, k: String, rk: Double): Double? {
        val (kind, w, p) = m.touchNow(k) ?: return null
        val e = end(k); val q = at(e)
        return w * when {
            kind == 1 -> (q[1] - e.r * rk) - (p[1] - e.r)
            kind - 2 < m.pieces.size -> {
                val i = kind - 2; val box = m.pieces[i].s == 1
                // as far from the piece as the planning body was (on its surface or around a bar), anywhere along it
                val r = pieceRows(m, i); val was = r.copyOf()
                off[i]?.let { d -> was[3] -= d[0]; was[7] -= d[1]; was[11] -= d[2] }
                pieceNear(box, r, q).first - e.r * rk - (pieceNear(box, was, p).first - e.r)
            }
            else -> 0.0
        }
    }

    // ---------- the limbs ----------
    private val chains = HashMap<String, IntArray>()
    /** the bones that move with [root] (hip: the leg; girdle: the shoulder blade, arm and hand), in the order solveFK solves them */
    private fun chain(root: String) = chains.getOrPut(root) {
        val h = sk.bi[root]!!
        (0 until sk.NB).filter { i -> var b = i; var under = false; while (b >= 0) { if (b == h) { under = true; break }; b = sk.bones[b].par }; under }.toIntArray()
    }

    private val legLo = doubleArrayOf(-30.0, -30.0, 0.0, -30.0); private val legHi = doubleArrayOf(125.0, 60.0, 150.0, 50.0)
    private val legMu = doubleArrayOf(.0016, .0022, .0012, .0010)
    private val armLo = doubleArrayOf(-60.0, -25.0, -90.0, 0.0); private val armHi = doubleArrayOf(180.0, 180.0, 90.0, 145.0)
    private val armMu = doubleArrayOf(.0008, .0008, .0012, .0006)

    // the points of each limb kept out of what the body rests on
    private val legPts = listOf("L", "R").associateWith { S -> sim.PT.filter { it.kind and 2 == 0 && sk.bones[it.b].k.let { k -> k.endsWith(S) && (k.startsWith("hip") || k.startsWith("knee") || k.startsWith("ankle")) } } }
    private val armPts = listOf("L", "R").associateWith { S -> sim.PT.filter { sk.bones[it.b].k.let { k -> k.endsWith(S) && (k.startsWith("shoulder") || k.startsWith("elbow") || k.startsWith("wrist")) } } }
    /** how far each of [pts] is inside a piece the body rests on, beyond the planning body ([skip]: the pieces this limb touches on purpose) */
    private fun outOf(m: Mot, pts: List<AvatarSim.Pt>, skip: List<Int>, rk: Double, f: MutableList<Double>) {
        for (i in m.rest) {
            if (i >= m.pieces.size || 2 + i in skip) continue
            val r = pieceRows(m, i); val box = m.pieces[i].s == 1; val c = m.clear.getOrNull(i) ?: 0.0
            for (p in pts) f.add(min(0.0, pieceNear(box, r, sk.ptB(p.b, p.p)).first - p.r * rk + c + .004) * 2)
        }
    }

    /** the movement's pose of this moment, fitted: called after the angles are set */
    fun fit(m: Mot) {
        sk.solveFK()
        if (!on) return
        val rk = sim.roundK()
        var any = false
        for (S in listOf("L", "R")) {
            val ends = listOf("toe$S", "heel$S").filter { m.touch[it] != null }
            val hip = sk.bone("hip$S").a; val knee = sk.bone("knee$S").a; val ankle = sk.bone("ankle$S").a
            val get = { doubleArrayOf(hip.x, hip.z, knee.x, ankle.x) }
            val put = { v: DoubleArray -> hip.x = v[0]; hip.z = v[1]; knee.x = v[2]; ankle.x = v[3]; for (i in chain("hip$S")) sk.solveBone(i) }
            // the feet: on what the app's touched, and never through the floor
            val pts = legPts.getValue(S)
            val res = {
                val f = ArrayList<Double>()
                for (k in ends) miss(m, k, rk)?.let { f.add(it) }
                for (p in pts) f.add(min(0.0, sk.ptB(p.b, p.p)[1] - p.r * rk + .004) * 2)
                outOf(m, legPts.getValue(S), ends.map { m.touchNow(it)?.first ?: 0 }, rk, f)
                f.toDoubleArray()
            }
            if (solve(get, put, res, legLo, legHi, legMu)) any = true
        }
        for (S in listOf("L", "R")) {
            val sh = sk.bone("shoulder$S").a; val el = sk.bone("elbow$S").a
            val get = { doubleArrayOf(sh.x, sh.z, sh.y, el.x) }
            val put = { v: DoubleArray -> sh.x = v[0]; sh.z = v[1]; sh.y = v[2]; el.x = v[3]; for (i in chain("girdle$S")) sk.solveBone(i) }
            // the hand where the app's was, and the arm never through the floor
            val pts = armPts.getValue(S).filter { !sk.bones[it.b].k.startsWith("shoulder") }
            val res = {
                val f = ArrayList<Double>()
                miss(m, "grip$S", rk)?.let { f.add(it) }
                for (p in pts) f.add(min(0.0, sk.ptB(p.b, p.p)[1] - p.r * rk + .004) * 2)
                outOf(m, armPts.getValue(S), listOf(m.touchNow("grip$S")?.first ?: 0), rk, f)
                f.toDoubleArray()
            }
            if (solve(get, put, res, armLo, armHi, armMu)) any = true
        }
        if (any) sk.solveFK()
    }

    /**
     * Damped least squares over four joint angles from where they are: [res] the misses (metres), [mu] how much each degree
     * away from the app's angle counts. False when nothing needed to move.
     */
    private fun solve(get: () -> DoubleArray, put: (DoubleArray) -> Unit, res: () -> DoubleArray, lo: DoubleArray, hi: DoubleArray, mu: DoubleArray): Boolean {
        val k0 = get(); var f = res()
        if (f.all { abs(it) < .003 }) return false
        val n = k0.size; val cur = k0.copyOf()
        fun cost(f: DoubleArray): Double { var c = 0.0; for (v in f) c += v * v; for (q in 0 until n) { val v = mu[q] * (cur[q] - k0[q]); c += v * v }; return c }
        var c0 = cost(f); var lam = 1e-6
        for (it in 0 until 12) {
            val J = Array(n) { q ->
                val h = if (cur[q] + 1 > hi[q]) -1.0 else 1.0
                cur[q] += h; put(cur); val g = res(); cur[q] -= h
                DoubleArray(f.size) { j -> (g.getOrElse(j) { 0.0 } - f[j]) / h }
            }
            val M = Array(n) { a ->
                DoubleArray(n + 1) { b ->
                    if (b < n) { var s = 0.0; for (j in f.indices) s += J[a][j] * J[b][j]; s + (if (a == b) mu[a] * mu[a] + lam else 0.0) }
                    else { var s = 0.0; for (j in f.indices) s += J[a][j] * f[j]; -s - mu[a] * mu[a] * (cur[a] - k0[a]) }
                }
            }
            for (c in 0 until n) {
                var p = c
                for (r in c + 1 until n) if (abs(M[r][c]) > abs(M[p][c])) p = r
                val t = M[c]; M[c] = M[p]; M[p] = t
                if (abs(M[c][c]) < 1e-15) continue
                for (r in 0 until n) if (r != c) { val q = M[r][c] / M[c][c]; for (k in c until n + 1) M[r][k] -= q * M[c][k] }
            }
            val old = cur.copyOf(); var stp = 0.0
            for (q in 0 until n) { val d = if (abs(M[q][q]) < 1e-15) 0.0 else clamp(M[q][n] / M[q][q], -25.0, 25.0); cur[q] = clamp(cur[q] + d, lo[q], hi[q]); stp = max(stp, abs(cur[q] - old[q])) }
            put(cur); val g = res(); val c1 = cost(g)
            if (c1 > c0) { old.copyInto(cur); put(cur); lam = lam * 10 + 1e-7; if (lam > 1) break }
            else { f = g; c0 = c1; lam = max(lam / 4, 1e-9); if (stp < .05) break }
        }
        return true
    }

    // ---------- the equipment moved back ----------
    /**
     * Once per movement: how far each piece that stays put has to move back so the avatar's body clears it as well as the
     * planning body did ([Mot.clear]: the planning body's own deepest overlap with each piece, from its rounder shapes).
     * What the body rests on (a piece under it) stays, and the whole body goes up instead ([lift]).
     */
    fun clearPieces(m: Mot, pose: (Int) -> (() -> Unit)?) {
        off.clear(); lift = 0.0
        if (!on) return
        val fixed = m.pieces.indices.filter { m.pieces[it].a.isEmpty() }
        if (fixed.isEmpty()) return
        // first what the body rests on: the body goes up off it; then the rest moves back from the body
        // (only a body placed by what it rests on: one standing on its feet stays on the floor, and the piece moves instead)
        val rest = if (m.anchorKinds != 0) m.rest else emptySet()
        val w0 = overlaps(m, fixed.filter { it in rest }, pose, trunkOnly = true)
        lift = w0.values.maxOfOrNull { it.first + .003 } ?: 0.0
        // a seat or bench too high for this avatar's feet goes down with it, as one sets it in a gym
        if (rest.isNotEmpty()) {
            val low = footGap(m, pose)
            if (low > .01) {
                lift -= low
                for (i in rest) off[i] = doubleArrayOf(0.0, -low, 0.0)
            }
        }
        // the rest moves away from the body, along the line from the pelvis to it, as far as it must in every frame
        // (a bar or handle the hands hold, a platform the feet push stays too: the limbs reach it)
        val held = m.touch.values.flatMap { v -> (0 until v.size / 4).map { v[it * 4].toInt() - 2 } }.filter { it >= 0 }.toSet()
        val others = fixed.filter { it !in rest && it !in held }
        if (others.isEmpty()) return
        val shots = sample(m, pose)
        for (i in others) {
            val box = m.pieces[i].s == 1; val c = m.clear.getOrNull(i) ?: 0.0
            val r0 = pieceRows(m, i)
            fun depth(t: Double, d: DoubleArray): Double {
                var worst = 0.0
                for (sh in shots) {
                    val r = sh.rows.getValue(i).copyOf(); r[3] += d[0] * t; r[7] += d[1] * t; r[11] += d[2] * t
                    for ((j, p) in sim.PT.withIndex()) {
                        if (sh.skip[i]?.get(j) == true) continue
                        worst = max(worst, p.r * sh.rk - pieceNear(box, r, sh.pts[j]).first - c)
                    }
                }
                return worst
            }
            val d0 = depth(0.0, doubleArrayOf(0.0, 0.0, 0.0))
            if (d0 <= .01) continue
            // two ways out: along the line from the pelvis (a column, a handle beside it), or the way the body pushes into it (a backrest)
            val pel = shots.map { it.pelvis }.let { L -> DoubleArray(3) { k -> L.sumOf { it[k] } / L.size } }
            val v = DoubleArray(3) { doubleArrayOf(r0[3], r0[7], r0[11])[it] - pel[it] }
            val h = hypot(v[0], v[2])
            val radial = if (abs(v[1]) > 1.2 * h) doubleArrayOf(0.0, Math.signum(v[1]), 0.0) else if (h < 1e-6) doubleArrayOf(0.0, 0.0, 1.0) else doubleArrayOf(v[0] / h, 0.0, v[2] / h)
            val push = DoubleArray(3)
            for (sh in shots) for ((j, p) in sim.PT.withIndex()) {
                if (sh.skip[i]?.get(j) == true) continue
                val q = sh.pts[j]; val (d, near) = pieceNear(box, sh.rows.getValue(i), q)
                val e = p.r * sh.rk - d - c
                if (e <= 0) continue
                val s0 = if (d < 0) -1.0 else 1.0
                for (k in 0 until 3) push[k] += s0 * (near[k] - q[k]) * e
            }
            val pn = sqrt(push[0] * push[0] + push[1] * push[1] + push[2] * push[2])
            var best = 0.0; var bd = d0 - .003; var bdir = radial
            for (dir in listOfNotNull(radial, if (pn > 1e-9) DoubleArray(3) { push[it] / pn } else null)) {
                var t = .01
                while (t <= .3 + 1e-9) {
                    val d = depth(t, dir)
                    if (d < bd - 1e-4) { bd = d; best = t; bdir = dir }
                    if (d <= .005) break
                    t += .01
                }
            }
            if (best > 0) off[i] = DoubleArray(3) { bdir[it] * best }
        }
    }

    /** how far above the floor the feet stay where the app's touched it, at worst (each foot by its nearer end) */
    private fun footGap(m: Mot, pose: (Int) -> (() -> Unit)?): Double {
        var worst = 0.0
        val n = minOf(m.frames, 24)
        for (s in 0 until n) {
            val undo = pose(m.frames * s / n)
            val rk = sim.roundK()
            for (S in listOf("L", "R")) {
                var g = Double.MAX_VALUE
                for (k in listOf("toe$S", "heel$S")) {
                    val (kind, w, _) = m.touchNow(k) ?: continue
                    if (w < .99 || kind != 1) continue
                    g = min(g, (miss(m, k, rk) ?: continue) / w)
                }
                if (g != Double.MAX_VALUE) worst = max(worst, g)
            }
            undo?.invoke()
        }
        return worst
    }

    /** the body in one sampled frame: its points, the pieces' rows, which points may touch which piece */
    private class Shot(val rk: Double, val pts: Array<DoubleArray>, val pelvis: DoubleArray, val rows: Map<Int, DoubleArray>, val skip: Map<Int, BooleanArray>)
    private fun sample(m: Mot, pose: (Int) -> (() -> Unit)?): List<Shot> {
        val n = minOf(m.frames, 24)
        return List(n) { s ->
            val undo = pose(m.frames * s / n)
            val touching = HashMap<Int, MutableSet<String>>()
            for (k in m.touch.keys) m.touchNow(k)?.let { (kind, _, _) -> if (kind >= 2) touching.getOrPut(kind - 2) { HashSet() }.add(if (k.startsWith("grip")) "arm" + k.takeLast(1) else "leg" + k.takeLast(1)) }
            val skip = touching.mapValues { (_, t) ->
                BooleanArray(sim.PT.size) { j -> val bk = sk.bones[sim.PT[j].b].k; val S = bk.takeLast(1)
                    ("arm$S" in t && (bk.startsWith("wrist") || bk.startsWith("elbow"))) || ("leg$S" in t && (bk.startsWith("ankle") || bk.startsWith("knee"))) }
            }
            val shot = Shot(sim.roundK(), Array(sim.PT.size) { sk.ptB(sim.PT[it].b, sim.PT[it].p) }, sk.JP[sk.bi["pelvis"]!!].copyOf(),
                m.pieces.indices.associateWith { pieceRows(m, it) }, skip)
            undo?.invoke()
            shot
        }
    }

    /** how high the whole body goes, for what it rests on (added to the anchor's shift) */
    var lift = 0.0

    /** per piece: the deepest the avatar's body goes into it beyond the planning body, and the way out for the piece */
    private fun overlaps(m: Mot, fixed: List<Int>, pose: (Int) -> (() -> Unit)?, trunkOnly: Boolean): Map<Int, Pair<Double, DoubleArray>> {
        val worst = HashMap<Int, Pair<Double, DoubleArray>>()
        if (fixed.isEmpty()) return worst
        val n = minOf(m.frames, 24)
        for (s in 0 until n) {
            val undo = pose(m.frames * s / n)
            val rk = sim.roundK()
            // what touches a piece on purpose: the hand on its bar, the feet on their platform
            val touching = HashMap<Int, MutableSet<String>>()
            for (k in m.touch.keys) m.touchNow(k)?.let { (kind, _, _) -> if (kind >= 2) touching.getOrPut(kind - 2) { HashSet() }.add(if (k.startsWith("grip")) "arm" + k.takeLast(1) else "leg" + k.takeLast(1)) }
            for (i in fixed) {
                val r = pieceRows(m, i); val box = m.pieces[i].s == 1
                for (p in sim.PT) {
                    if (trunkOnly && (p.kind and 3 == 0 || p.kind and 8 != 0)) continue
                    val bk = sk.bones[p.b].k; val S = bk.takeLast(1)
                    val t = touching[i]
                    if (t != null && (("arm$S" in t && (bk.startsWith("wrist") || bk.startsWith("elbow"))) || ("leg$S" in t && (bk.startsWith("ankle") || bk.startsWith("knee"))))) continue
                    val q = sk.ptB(p.b, p.p)
                    val (d, near) = pieceNear(box, r, q)
                    val depth = p.r * rk - d - (m.clear.getOrNull(i) ?: 0.0)
                    if (depth > (worst[i]?.first ?: .01)) {
                        // away from the body: from the body point through the nearest point of the piece
                        var dir = DoubleArray(3) { near[it] - q[it] }
                        if (d < 0) dir = DoubleArray(3) { -dir[it] }
                        val l = vlen(dir)
                        worst[i] = depth to (if (l > 1e-6) DoubleArray(3) { dir[it] / l } else doubleArrayOf(0.0, -1.0, 0.0))
                    }
                }
            }
            undo?.invoke()
        }
        return worst
    }
}
