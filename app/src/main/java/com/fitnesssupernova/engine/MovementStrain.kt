package com.fitnesssupernova.engine

import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.Poser
import com.fitnesssupernova.anim.Props
import com.fitnesssupernova.anim.Skeleton
import com.fitnesssupernova.anim.Stage
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.Rig
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Strain from the exercise's movement, using the same muscle-length model that makes muscles bulge.
 *
 * Frame by frame the movement does mechanical work against the weight (the load rising, or a cable pulled away
 * from its pulley) and against the body's own segments (a squat or pull-up lifts the body). The work of each
 * moment goes to the muscles that shorten in that moment (lifting, concentric) or that lengthen while the load
 * comes down (lowering, eccentric, counted at [ECCENTRIC]), each in proportion to how much it shortens or
 * lengthens times its cross-section. Summed over one rep this gives, for every muscle and side, the strain per
 * kg of load and per kg of body mass.
 *
 * Scale: one rep lifting a load half a metre and lowering it again gives strain = kg, the same as the
 * simple "reps × weight × share" model, so ideals and history stay comparable.
 */
object MovementStrain {
    const val ECCENTRIC = 0.5
    private const val REF_PATH = 0.5

    /** One frame step: how far the load / body rise, each joint axis's part in that, and the muscle length changes. */
    class Step(val dl: Double, val db: Double, val cL: DoubleArray, val cB: DoubleArray, val dLens: List<DoubleArray>, val dAll: DoubleArray)

    /**
     * A movement analysed once (the posing work); [perRep] then splits the work for any weight.
     * [loadPath] / [bodyPath]: metres the load / the body's centre of mass rise per rep.
     */
    class Profile(private val steps: List<Step>, private val size: DoubleArray, val loadPath: Double, val bodyPath: Double) {
        private val nm = size.size * 2
        private val nk = size.size

        /** strain of one rep per muscle and side (bulge order) for [weight] kg of load and [bodyMass] kg of body */
        fun perRepSides(weight: Double, bodyMass: Double): DoubleArray {
            val out = DoubleArray(nm); val w = DoubleArray(nm)
            val kg = max(weight, 0.0)
            fun give(work: Double, dLen: DoubleArray) {
                if (kotlin.math.abs(work) < 1e-9) return
                val sign = if (work > 0) 1.0 else -1.0
                var tot = 0.0
                for (k in 0 until nm) { w[k] = max(0.0, sign * dLen[k]) * size[k % nk]; tot += w[k] }
                if (tot < 1e-12) return
                val amount = if (work > 0) work else -work * ECCENTRIC
                for (k in 0 until nm) out[k] += amount * w[k] / tot
            }
            for (st in steps) {
                // net work of this step: the weight and the body together (a cable can counter the body's weight)
                val work = kg * st.dl + bodyMass * st.db
                if (kotlin.math.abs(work) < 1e-9) continue
                var helping = 0.0
                val c = DoubleArray(st.dLens.size) { kg * st.cL[it] + bodyMass * st.cB[it] }
                for (q in c.indices) if (c[q] * work > 0) helping += kotlin.math.abs(c[q])
                // the work goes to the joints that helped, and through them to the muscles they shorten or stretch;
                // nothing clear (the whole body tilting): by the overall length change
                if (helping < .2 * kotlin.math.abs(work)) give(work, st.dAll)
                else for (q in c.indices) if (c[q] * work > 0) give(work * kotlin.math.abs(c[q]) / helping, st.dLens[q])
            }
            val norm = REF_PATH * (1 + ECCENTRIC)
            for (k in 0 until nm) out[k] /= norm
            return out
        }

        /** strain of one rep per muscle id; one-sided exercises count the working side only */
        fun perRep(weight: Double, bodyMass: Double, unilateral: Boolean): Map<String, Double> {
            val sides = perRepSides(weight, bodyMass)
            val out = HashMap<String, Double>()
            MuscleCatalog.muscles.forEachIndexed { i, m ->
                val v = if (unilateral) max(sides[i], sides[i + nk]) else sides[i] + sides[i + nk]
                if (v > 1e-6) out[m.id] = v
            }
            return out
        }

        /**
         * What a logged set counts, per rep: the movement's total work, shared between the muscles the exercise lists
         * ([own] shares), in the proportions the movement gives them. Muscles the exercise doesn't list get nothing, so
         * effective sets and learned ideals stay consistent; copying the full split into the shares widens the list.
         */
        fun perRepFor(own: Map<String, Int>, weight: Double, bodyMass: Double, unilateral: Boolean): Map<String, Double> {
            val all = perRep(weight, bodyMass, unilateral)
            val tot = all.values.sum()
            val mine = all.filterKeys { (own[it] ?: 0) > 0 }
            val mt = mine.values.sum()
            if (mt < 1e-9) return own.filterValues { it > 0 }.mapValues { tot * it.value / 100.0 }
            return mine.mapValues { it.value * tot / mt }
        }

        /** the muscles' split of the work as whole-number shares (≥ 3 %), summing to 100 */
        fun shares(weight: Double, bodyMass: Double, unilateral: Boolean): Map<String, Int> {
            val r = perRep(weight, bodyMass, unilateral)
            val tot = r.values.sum()
            if (tot <= 0) return emptyMap()
            val kept = r.filterValues { it / tot >= .03 }
            val kt = kept.values.sum()
            val raw = kept.mapValues { it.value / kt * 100 }
            val out = raw.mapValues { it.value.toInt() }.toMutableMap()
            var rest = 100 - out.values.sum()
            for (k in raw.entries.sortedByDescending { it.value - it.value.toInt() }.map { it.key }) { if (rest-- <= 0) break; out[k] = out.getValue(k) + 1 }
            return out.toList().sortedByDescending { it.second }.toMap()
        }
    }

    /** share of body mass at each of Stage.points (head, trunk, limbs; adds up to 1) */
    private val massOf: DoubleArray = Stage.points.map { p ->
        val k = p.p
        when {
            p.kind == Stage.TORSO && k[1] > 1.55f -> .08              // head
            p.kind == Stage.TORSO && k[0] != 0f -> .015               // shoulder girdle
            p.kind == Stage.TORSO -> if (k[1] < 1f) .14 else if (k[1] < 1.2f) .10 else if (k[1] < 1.33f) .12 else .10
            p.kind == Stage.SEAT -> 0.0
            p.kind and Stage.SEAT != 0 -> .10                         // thigh
            p.kind == Stage.FOOT -> if (k[2] < -.03f) .015 else 0.0   // heel point carries the foot
            k[1] in .25f..0.32f -> .045                               // shin
            k[1] in 1.2f..1.3f -> .028                                // upper arm
            k[1] in .95f..1.05f -> .016                               // forearm
            k[1] < .76f && k[1] > .7f -> .006                         // hand
            else -> 0.0
        }
    }.toDoubleArray().let { a -> val s = a.sum(); DoubleArray(a.size) { a[it] / s } }

    /** cross-section of each muscle (volume / length, from its fitted ellipsoids) */
    /**
     * How strongly a muscle's size counts: cross-section (volume / length, from its fitted ellipsoids) to the 1/4 power.
     * Full size would hand almost everything to the big flat muscles (glutes, pecs); 1/4 keeps size as a tie-breaker.
     */
    private val size: DoubleArray = MuscleCatalog.muscles.map { m ->
        Math.pow(m.parts.sumOf { p -> (p.rx * p.ry * p.rz / (2 * maxOf(p.rx, p.ry, p.rz))).toDouble() }.coerceAtLeast(1e-6), .25)
    }.toDoubleArray()

    private val cache = HashMap<Pair<Movement, Rig>, Profile?>()

    /**
     * The movement's strain profile with the equipment's geometry ([rig]: pulley heights, bench height...), or null
     * when it has no poses. Per kg of load: callers turn the logged weight into load with [Rig.load]. Cached; a first
     * call poses the movement once.
     */
    fun profile(m: Movement, rig: Rig = Rig()): Profile? {
        val key = m.copy(preset = null, gear = emptyMap()) to rig.geometry
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val p = if (m.keys.size < 2) null else compute(m, rig.geometry)
        synchronized(cache) { if (cache.size > 64) cache.clear(); cache[key] = p }
        return p
    }

    /** a share of the weight, where it is held in a posed body (frame index, matrices), and the pulley pulling it, if any */
    private class Load(val share: Double, val at: (Int, Array<DoubleArray>) -> DoubleArray, val pulley: DoubleArray?)

    private fun compute(m: Movement, rig: Rig): Profile {
        val fr = Baker.frames(m, rig)
        val n = fr.placed.size
        val gl = fr.placed.map { Stage.grip(it, "L") }
        val gr = fr.placed.map { Stage.grip(it, "R") }
        val gripL: (Int, Array<DoubleArray>) -> DoubleArray = { _, ms -> Stage.grip(ms, "L") }
        val gripR: (Int, Array<DoubleArray>) -> DoubleArray = { _, ms -> Stage.grip(ms, "R") }
        val mid: (Int, Array<DoubleArray>) -> DoubleArray = { _, ms -> val l = Stage.grip(ms, "L"); val r = Stage.grip(ms, "R"); DoubleArray(3) { (l[it] + r[it]) / 2 } }
        val back = Stage.Pt(Skeleton.index.getValue("t3"), floatArrayOf(0f, 1.46f, -.12f), 0.0, 0)
        // where the weight is: barbell between the hands or on the back, a dumbbell per hand, or on a cable
        val loads = ArrayList<Load>()
        val p = m.props
        when {
            "barbell_back" in p -> loads += Load(1.0, { _, ms -> Stage.pt(ms, back) }, null)
            "barbell" in p -> loads += Load(1.0, mid, null)
            "dumbbells" in p -> { loads += Load(.5, gripL, null); loads += Load(.5, gripR, null) }
            "dumbbell" in p -> loads += Load(1.0, gripL, null)
            "cable_low" in p || "cable_high" in p -> loads += Load(1.0, mid, Props.pulleys(gl, gr, "cable_high" in p, false, rig)[0])
            "crossover_low" in p || "crossover_high" in p -> {
                val ps = Props.pulleys(gl, gr, "crossover_high" in p, true, rig)
                loads += Load(.5, gripL, ps[0]); loads += Load(.5, gripR, ps[1])
            }
            else -> loads += Load(1.0, mid, null) // a machine or anything held: assume the hands move it
        }
        // how far the load moves against its pull (up, or away from the pulley), per kg
        fun loadPos(l: Load, i: Int, ms: Array<DoubleArray>): Double {
            val q = l.at(i, ms)
            return l.pulley?.let { pu -> sqrt((0 until 3).sumOf { (q[it] - pu[it]).let { d -> d * d } }) } ?: q[1]
        }
        val nm = fr.lengths[0].size; val nk = nm / 2
        var loadUp = 0.0; var bodyUp = 0.0
        fun loadAt(ms: Array<DoubleArray>, i: Int) = loads.sumOf { l -> l.share * loadPos(l, i, ms) }
        fun bodyAt(ms: Array<DoubleArray>) = Stage.points.indices.sumOf { massOf[it] * Stage.pt(ms, Stage.points[it])[1] }
        val lp = DoubleArray(n) { loadAt(fr.placed[it], it) }
        val bh = DoubleArray(n) { bodyAt(fr.placed[it]) }
        // the part of the body that stays put while one joint moves (feet, hands on the bar or floor, or the trunk)
        val support = supportBone(m, fr.placed[0])
        val steps = ArrayList<Step>()
        for (i in 0 until n) {
            val j = (i + 1) % n
            val dl = lp[j] - lp[i]; val db = bh[j] - bh[i]
            if (dl > 0) loadUp += dl
            if (db > 0) bodyUp += db
            if (kotlin.math.abs(dl) < 1e-7 && kotlin.math.abs(db) < 1e-7) continue
            // virtual work, joint by joint: move one joint axis to its next angle, with the support held still,
            // and see how far that alone raises the weight and the body
            val a0 = fr.angles[i]; val a1 = fr.angles[j]
            val base = fr.placed[i][support]
            val dLens = ArrayList<DoubleArray>(); val cL = ArrayList<Double>(); val cB = ArrayList<Double>()
            for (b in a0.indices) for (ax in "xyz") {
                if (kotlin.math.abs(a1[b][ax] - a0[b][ax]) < 1e-6) continue
                val ang = Array(a0.size) { a0[it].copy() }
                ang[b][ax] = a1[b][ax]
                val raw = Poser.solve(ang)
                val t = Poser.mul(base, rigidInverse(raw[support]))
                val ms = Array(raw.size) { Poser.mul(t, raw[it]) }
                val len = Poser.lengths(ang)
                dLens += DoubleArray(nm) { len[it] - fr.lengths[i][it] }
                cL += loadAt(ms, i) - lp[i]; cB += bodyAt(ms) - bh[i]
            }
            steps += Step(dl, db, cL.toDoubleArray(), cB.toDoubleArray(), dLens, DoubleArray(nm) { fr.lengths[j][it] - fr.lengths[i][it] })
        }
        return Profile(steps, size, loadUp, bodyUp)
    }

    private fun supportBone(m: Movement, ms: Array<DoubleArray>): Int {
        val bi = Skeleton.index
        return when (m.support) {
            com.fitnesssupernova.data.SUPPORT_HANG -> bi.getValue("wristL")
            com.fitnesssupernova.data.SUPPORT_KNEES -> bi.getValue("kneeL")
            com.fitnesssupernova.data.SUPPORT_BENCH, com.fitnesssupernova.data.SUPPORT_SEAT -> bi.getValue("pelvis")
            com.fitnesssupernova.data.SUPPORT_FLOOR -> if (Stage.grip(ms, "L")[1] < .12) bi.getValue("wristL") else bi.getValue("pelvis")
            else -> {
                val l = Stage.pt(ms, Stage.Pt(bi.getValue("ankleL"), Skeleton.bones[bi.getValue("ankleL")].p, 0.0, 0))[1]
                val r = Stage.pt(ms, Stage.Pt(bi.getValue("ankleR"), Skeleton.bones[bi.getValue("ankleR")].p, 0.0, 0))[1]
                bi.getValue(if (l <= r) "ankleL" else "ankleR")
            }
        }
    }

    /** inverse of a rotation + translation (column-major 4×4) */
    private fun rigidInverse(a: DoubleArray): DoubleArray {
        val o = DoubleArray(16)
        for (r in 0 until 3) for (c in 0 until 3) o[c * 4 + r] = a[r * 4 + c]
        for (r in 0 until 3) o[12 + r] = -(o[r] * a[12] + o[4 + r] * a[13] + o[8 + r] * a[14])
        o[15] = 1.0
        return o
    }

    /** "0.48 m" */
    fun metres(v: Double) = "${(v * 100).roundToInt() / 100.0} m"
}
