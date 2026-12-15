package com.fitnesssupernova.anim

import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_DIP
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_KNEES
import com.fitnesssupernova.data.SUPPORT_SEAT
import com.fitnesssupernova.data.SUPPORT_UPPER_BACK
import kotlin.math.PI

/**
 * Puts the posed body in the room: tilts it as a whole ("body" key) and rests it on what holds it up
 * (feet, a bench, a seat, the floor, or the hands on a bar). Runs after the reference posing, while baking.
 */
object Stage {
    const val BENCH_TOP = 0.45
    const val SEAT_TOP = 0.50
    const val BAR_MIN = 2.25
    /** parallel bars for dips: drawn higher only if the feet would touch the floor */
    const val DIP_MIN = 1.15
    /** a bench pad more than this far from flat (degrees) is drawn as an adjustable bench: seat plus back pad */
    const val FLAT_BENCH = 12.0

    private val BI = Skeleton.index
    private fun b(k: String) = BI.getValue(k)

    /** A point of the body surface, roughly: bone, centre in the rest pose, radius. */
    class Pt(val bone: Int, val p: FloatArray, val r: Double, val kind: Int)
    const val TORSO = 1; const val SEAT = 2; const val FOOT = 4; const val LIMB = 8

    val points: List<Pt> = buildList {
        add(Pt(b("pelvis"), floatArrayOf(0f, .93f, -.03f), .12, TORSO))
        add(Pt(b("l3"), floatArrayOf(0f, 1.12f, -.03f), .12, TORSO))
        add(Pt(b("t2"), floatArrayOf(0f, 1.28f, -.03f), .13, TORSO))
        add(Pt(b("t3"), floatArrayOf(0f, 1.38f, -.04f), .12, TORSO))
        add(Pt(b("neck"), floatArrayOf(0f, 1.63f, .02f), .11, TORSO))
        for (s in listOf("L", "R")) {
            val x = if (s == "L") 1f else -1f
            add(Pt(b("pelvis"), floatArrayOf(.09f * x, .80f, -.03f), .075, SEAT))
            add(Pt(b("girdle$s"), floatArrayOf(.17f * x, 1.42f, -.03f), .07, TORSO))
            add(Pt(b("hip$s"), floatArrayOf(.10f * x, .68f, 0f), .085, SEAT or LIMB))
            add(Pt(b("hip$s"), floatArrayOf(.105f * x, .49f, .01f), .06, LIMB))
            add(Pt(b("knee$s"), floatArrayOf(.11f * x, .28f, 0f), .055, LIMB))
            add(Pt(b("knee$s"), floatArrayOf(.117f * x, .075f, -.01f), .075, FOOT))
            add(Pt(b("ankle$s"), floatArrayOf(.13f * x, .02f, .15f), .02, FOOT))
            add(Pt(b("ankle$s"), floatArrayOf(.117f * x, .03f, -.06f), .03, FOOT))
            add(Pt(b("shoulder$s"), floatArrayOf(.22f * x, 1.27f, -.02f), .05, LIMB))
            add(Pt(b("shoulder$s"), floatArrayOf(.255f * x, 1.13f, -.03f), .045, LIMB))
            add(Pt(b("elbow$s"), floatArrayOf(.285f * x, 1.0f, -.015f), .04, LIMB))
            add(Pt(b("elbow$s"), floatArrayOf(.315f * x, .88f, 0f), .035, LIMB))
            add(Pt(b("wrist$s"), floatArrayOf(.34f * x, .74f, 0f), .03, LIMB))
        }
    }

    /**
     * Where a hand holds things, in rest-pose coordinates of its wrist bone: across the base of the fingers, in front of
     * the palm, where the closed fingers wrap (the same hand geometry as the grip in shaders/body.vert).
     */
    fun gripRest(s: String): FloatArray {
        val w = Skeleton.bones[b("wrist$s")]
        val sx = if (s == "L") 1f else -1f
        val ax = floatArrayOf(.025f * sx, -.14f); val l = kotlin.math.hypot(ax[0], ax[1])
        return floatArrayOf(w.p[0] + ax[0] / l * HAND_DK, w.p[1] + ax[1] / l * HAND_DK, w.p[2] + HAND_T0 + HAND_RHO)
    }
    private const val HAND_DK = .10f
    private const val HAND_T0 = .005f
    private const val HAND_RHO = .036f

    fun grip(ms: Array<DoubleArray>, s: String) = Poser.ap(ms[b("wrist$s")], gripRest(s))

    fun pt(ms: Array<DoubleArray>, p: Pt) = Poser.ap(ms[p.bone], p.p)

    /** Turns the whole body about the pelvis: x leans forward (90 = face down, -90 = on the back), z rolls sideways. */
    fun tilt(ms: Array<DoubleArray>, def: PoseDef): Array<DoubleArray> {
        val t = def["body"] ?: return ms
        val x = (t["x"] ?: 0f).toDouble(); val z = (t["z"] ?: 0f).toDouble()
        if (x == 0.0 && z == 0.0) return ms
        val c = Poser.ap(ms[b("pelvis")], floatArrayOf(0f, .93f, 0f))
        val r = Poser.mul(Poser.mul(Poser.mul(Poser.mT(c[0], c[1], c[2]), Poser.mR('x', x * PI / 180)), Poser.mR('z', -z * PI / 180)),
            Poser.mT(-c[0], -c[1], -c[2]))
        return Array(ms.size) { Poser.mul(r, ms[it]) }
    }

    private fun weight(p: Pt) = when {
        p.kind and TORSO != 0 -> 1.0
        p.kind and SEAT != 0 -> .7
        p.kind and FOOT != 0 -> 0.0
        else -> .25
    }

    /** front-back position of the centre of mass relative to the ankles */
    private fun comOffset(ms: Array<DoubleArray>): Pair<Double, Double> {
        val al = pt(ms, ankleL); val ar = pt(ms, ankleR)
        var w = 0.0; var y = 0.0; var z = 0.0
        for (p in points) { val q = pt(ms, p); val k = weight(p); w += k; y += k * q[1]; z += k * q[2] }
        return (y / w - (al[1] + ar[1]) / 2) to (z / w - (al[2] + ar[2]) / 2)
    }
    private val ankleL = Pt(b("kneeL"), floatArrayOf(.117f, .075f, -.01f), 0.0, FOOT)
    private val ankleR = Pt(b("kneeR"), floatArrayOf(-.117f, .075f, -.01f), 0.0, FOOT)
    private val restCom: Pair<Double, Double> by lazy { comOffset(Array(Skeleton.bones.size) { Poser.ident() }) }

    /**
     * Standing: leans the whole body about the ankles until its centre of mass is over the feet again
     * (a hip hinge tips the chest forward and the hips back instead of lifting the legs), feet kept flat.
     * The rest pose is unchanged.
     */
    fun balance(ms: Array<DoubleArray>): Array<DoubleArray> {
        val (dy, dz) = comOffset(ms)
        val r = kotlin.math.hypot(dy, dz)
        if (r < .2) return ms
        val target = restCom.second.coerceIn(-r, r)
        val a = kotlin.math.asin(target / r) - kotlin.math.atan2(dz, dy)
        if (kotlin.math.abs(a) < 1e-6) return ms
        val al = pt(ms, ankleL); val ar = pt(ms, ankleR)
        val c = DoubleArray(3) { (al[it] + ar[it]) / 2 }
        fun about(p: DoubleArray, ang: Double) = Poser.mul(Poser.mul(Poser.mT(p[0], p[1], p[2]), Poser.mR('x', ang)), Poser.mT(-p[0], -p[1], -p[2]))
        val rot = about(c, a)
        return Array(ms.size) { Poser.mul(rot, ms[it]) }
    }

    private val restFootDown: Double by lazy {
        val a = Skeleton.bones[b("ankleL")]; val e = a.end!!
        kotlin.math.atan2((a.p[1] - e[1]).toDouble(), kotlin.math.hypot((e[0] - a.p[0]).toDouble(), (e[2] - a.p[2]).toDouble()))
    }

    /**
     * Standing: each foot sits flat on the floor, tipped only by its own ankle angle
     * (point toes > 0 lifts the heel, as in a calf raise or the back foot of a lunge). Feet off the floor are left alone.
     */
    fun flatFeet(ms: Array<DoubleArray>, angles: Array<Angles>): Array<DoubleArray> {
        val out = ms.copyOf()
        val ay = listOf("L", "R").associateWith { Poser.ap(ms[b("ankle$it")], Skeleton.bones[b("ankle$it")].p)[1] }
        val low = ay.values.min()
        for (s in listOf("L", "R")) {
            if (ay.getValue(s) - low > .12) continue // a foot in the air keeps its angle
            val i = b("ankle$s"); val bone = Skeleton.bones[i]
            val p = Poser.ap(out[i], bone.p); val t = Poser.ap(out[i], bone.end!!)
            val f = DoubleArray(3) { t[it] - p[it] }
            val hl = kotlin.math.hypot(f[0], f[2]).coerceAtLeast(1e-6)
            val down = kotlin.math.atan2(-f[1], hl)
            val want = restFootDown + angles[i].x * PI / 180
            val k = doubleArrayOf(f[2] / hl, 0.0, -f[0] / hl)
            val r = Poser.mul(Poser.mul(Poser.mT(p[0], p[1], p[2]), Poser.mAx(k[0], k[1], k[2], want - down)), Poser.mT(-p[0], -p[1], -p[2]))
            out[i] = Poser.mul(r, out[i])
        }
        return out
    }

    private val shinPts = points.filter { it.bone == b("kneeL") || it.bone == b("kneeR") || it.bone == b("ankleL") || it.bone == b("ankleR") }
    private fun knee(ms: Array<DoubleArray>, s: String) = Poser.ap(ms[b("knee$s")], Skeleton.bones[b("knee$s")].p)
    private fun shinEnd(ms: Array<DoubleArray>, s: String) = Poser.ap(ms[b("knee$s")], Skeleton.bones[b("knee$s")].end!!)

    /**
     * Kneeling: turns the whole body about the knees until the shins lie flat on the floor, pointing back.
     * The legs stay where they are and bending the hips tips the trunk forward and down (a cable crunch),
     * instead of swinging the thighs up as when standing.
     */
    fun kneel(ms: Array<DoubleArray>): Array<DoubleArray> {
        val kl = knee(ms, "L"); val kr = knee(ms, "R")
        val c = DoubleArray(3) { (kl[it] + kr[it]) / 2 }
        val d = DoubleArray(3) { (shinEnd(ms, "L")[it] - kl[it] + shinEnd(ms, "R")[it] - kr[it]) / 2 }
        // rotation about x that makes the shin horizontal and pointing back (-z)
        var a = kotlin.math.atan2(d[1], d[2])
        if (d[1] * kotlin.math.sin(a) + d[2] * kotlin.math.cos(a) > 0) a += PI
        val rot = Poser.mul(Poser.mul(Poser.mT(c[0], c[1], c[2]), Poser.mR('x', a)), Poser.mT(-c[0], -c[1], -c[2]))
        return Array(ms.size) { Poser.mul(rot, ms[it]) }
    }

    /** how steep the trunk is, pelvis to upper back, in degrees from horizontal (> 0: head higher than the hips) */
    fun trunkIncline(ms: Array<DoubleArray>): Double {
        val a = pt(ms, points[0]); val c = pt(ms, points[3])
        return Math.toDegrees(kotlin.math.atan2(c[1] - a[1], kotlin.math.hypot(c[0] - a[0], c[2] - a[2])))
    }

    /** the front of the trunk faces the floor (chest-supported on an incline bench) */
    fun facingDown(ms: Array<DoubleArray>) = ms[b("pelvis")][9] < -.3

    /** the back of the upper trunk (shoulder blades), its lowest surface height */
    private fun upperBackBottom(ms: Array<DoubleArray>) = minOf(pt(ms, points[2])[1] - points[2].r, pt(ms, points[3])[1] - points[3].r)

    /**
     * Upper back on a bench, feet on the floor (hip thrust): turns the whole body about the ankles until the
     * shoulder blades are at the bench top above the soles, facing up, head behind the feet. Bending the hips
     * then drops the pelvis while the shoulders stay on the bench.
     */
    fun upperBack(ms: Array<DoubleArray>, rig: Rig = Rig()): Array<DoubleArray> {
        val al = pt(ms, ankleL); val ar = pt(ms, ankleR)
        val c = DoubleArray(3) { (al[it] + ar[it]) / 2 }
        fun about(a: Double) = Poser.mul(Poser.mul(Poser.mT(c[0], c[1], c[2]), Poser.mR('x', a)), Poser.mT(-c[0], -c[1], -c[2]))
        val pelvis = b("pelvis")
        var best: DoubleArray? = null; var err = Double.MAX_VALUE
        for (i in -360..360) {
            val r = about(i * PI / 360)
            val m = Array(ms.size) { if (it == pelvis || points.any { p -> p.bone == it }) Poser.mul(r, ms[it]) else ms[it] }
            if (m[pelvis][9] < -.2) continue // pelvis front must face up-ish
            if (pt(m, points[4])[2] > c[2]) continue // head behind the feet
            val e = kotlin.math.abs(upperBackBottom(m) - lowest(m, FOOT) - rig.benchTop)
            if (e < err) { err = e; best = r }
        }
        val r = best ?: return ms
        return Array(ms.size) { Poser.mul(r, ms[it]) }
    }

    /** what can touch the floor: the surface points and the palms */
    private val contacts: List<Pt> by lazy { points + listOf("L", "R").map { Pt(b("wrist$it"), gripRest(it), .03, LIMB) } }

    private fun apD(m: DoubleArray, v: DoubleArray) = doubleArrayOf(
        m[0] * v[0] + m[4] * v[1] + m[8] * v[2] + m[12], m[1] * v[0] + m[5] * v[1] + m[9] * v[2] + m[13], m[2] * v[0] + m[6] * v[1] + m[10] * v[2] + m[14])

    /**
     * On the floor: lets the body settle like a rigid object. It rests on its lowest point and tips toward its centre of
     * mass until a second point touches (a plank's elbows and toes), then about the line between them until a third
     * does (a side plank's forearm, foot and other foot), so a body tilted a few degrees off neither floats on one
     * point nor sinks into the floor. Each tip is at most [maxTip] degrees; the pose itself is unchanged.
     */
    fun settle(ms: Array<DoubleArray>, maxTip: Double = 40.0): Array<DoubleArray> {
        var cur = ms
        val pinned = ArrayList<DoubleArray>()
        repeat(2) {
            val c = contacts.map { pt(cur, it) }
            val bottom = { i: Int, q: DoubleArray -> q[1] - contacts[i].r }
            var w = 0.0; val com = DoubleArray(3)
            for (p in points) { val q = pt(cur, p); val k = weight(p); w += k; for (a in 0 until 3) com[a] += k * q[a] }
            for (a in 0 until 3) com[a] /= w
            if (pinned.isEmpty()) {
                val i = c.indices.minBy { bottom(it, c[it]) }
                val low = bottom(i, c[i])
                pinned += doubleArrayOf(c[i][0], low, c[i][2])
                // already resting on points far apart (within 3 cm of the floor): start from the two farthest
                val far = c.indices.filter { bottom(it, c[it]) - low < .03 }
                    .maxByOrNull { kotlin.math.hypot(c[it][0] - c[i][0], c[it][2] - c[i][2]) }
                if (far != null && kotlin.math.hypot(c[far][0] - c[i][0], c[far][2] - c[i][2]) > .15) {
                    pinned += doubleArrayOf(c[far][0], low, c[far][2])
                    // ... and a third point on the centre of mass's side: it already stands
                    val e = doubleArrayOf(c[far][0] - c[i][0], c[far][2] - c[i][2]); val el = kotlin.math.hypot(e[0], e[1])
                    fun across(q: DoubleArray) = ((q[0] - c[i][0]) * -e[1] + (q[2] - c[i][2]) * e[0]) / el
                    val comSide = across(com)
                    if (kotlin.math.abs(comSide) < .03 || c.indices.any { bottom(it, c[it]) - low < .03 && across(c[it]) * comSide > 0 && kotlin.math.abs(across(c[it])) >= kotlin.math.abs(comSide) }) return cur
                }
            }
            // the axis to tip about: through the one contact, across the way to the centre of mass,
            // or along the line of two contacts
            val p0 = pinned[0]
            val axis: DoubleArray; val side: DoubleArray
            if (pinned.size == 1) {
                val d = doubleArrayOf(com[0] - p0[0], 0.0, com[2] - p0[2]); val l = kotlin.math.hypot(d[0], d[2])
                if (l < .02) return cur
                side = doubleArrayOf(d[0] / l, 0.0, d[2] / l)
                axis = doubleArrayOf(side[2], 0.0, -side[0])
            } else {
                val e = doubleArrayOf(pinned[1][0] - p0[0], 0.0, pinned[1][2] - p0[2]); val l = kotlin.math.hypot(e[0], e[2])
                if (l < .05) return cur
                axis = doubleArrayOf(e[0] / l, 0.0, e[2] / l)
                val n = doubleArrayOf(-axis[2], 0.0, axis[0])
                val off = (com[0] - p0[0]) * n[0] + (com[2] - p0[2]) * n[2]
                if (kotlin.math.abs(off) < .03) return cur
                side = if (off > 0) n else doubleArrayOf(-n[0], 0.0, -n[2])
            }
            fun rot(a: Double): DoubleArray {
                val r = Poser.mAx(axis[0], axis[1], axis[2], a)
                return Poser.mul(Poser.mul(Poser.mT(p0[0], p0[1], p0[2]), r), Poser.mT(-p0[0], -p0[1], -p0[2]))
            }
            // the sign that takes the centre of mass down
            val sgn = if (apD(rot(.01), com)[1] < com[1]) 1.0 else -1.0
            fun far(q: DoubleArray): Boolean {
                val v = doubleArrayOf(q[0] - p0[0], 0.0, q[2] - p0[2])
                if (pinned.size == 1) return kotlin.math.hypot(v[0], v[2]) > .15
                val along = v[0] * axis[0] + v[2] * axis[2]
                return kotlin.math.hypot(v[0] - along * axis[0], v[2] - along * axis[2]) > .15
            }
            var hit = -1; var ang = 0.0
            var step = 0
            while (step < (maxTip * 2).toInt()) {
                step++
                ang = sgn * step * PI / 360
                val r = rot(ang)
                hit = c.indices.filter { far(c[it]) }.firstOrNull { bottom(it, apD(r, c[it])) <= p0[1] } ?: -1
                if (hit >= 0) break
            }
            if (hit < 0) return cur
            val r = rot(ang)
            cur = Array(cur.size) { Poser.mul(r, cur[it]) }
            val q = apD(r, c[hit])
            pinned += doubleArrayOf(q[0], q[1] - contacts[hit].r, q[2])
        }
        return cur
    }

    /** lowest surface point of the given kinds */
    private fun lowest(ms: Array<DoubleArray>, kinds: Int) =
        points.filter { it.kind and kinds != 0 }.minOf { pt(ms, it)[1] - it.r }

    /**
     * Moves the body so it rests on its support. For [SUPPORT_HANG] the hands go to the bar at [barY], centred on x = z = 0.
     * Returns the moved matrices.
     */
    fun place(ms: Array<DoubleArray>, support: String, barY: Double = BAR_MIN, rig: Rig = Rig()): Array<DoubleArray> {
        var dx = 0.0; var dz = 0.0
        val dy = when (support) {
            SUPPORT_FLOOR -> -minOf(lowest(ms, TORSO or SEAT or FOOT or LIMB), contacts.takeLast(2).minOf { pt(ms, it)[1] - it.r })
            // flat: the back on the pad; inclined, upright or declined: the hips on the seat, the back against its pad
            SUPPORT_BENCH -> when {
                kotlin.math.abs(trunkIncline(ms)) < FLAT_BENCH -> rig.benchTop - lowest(ms, TORSO)
                facingDown(ms) -> -lowest(ms, FOOT) // chest on an incline pad, standing on the feet
                else -> rig.benchTop - lowest(ms, SEAT)
            }
            SUPPORT_UPPER_BACK -> {
                val al = pt(ms, ankleL); val ar = pt(ms, ankleR)
                dx = -(al[0] + ar[0]) / 2; dz = -(al[2] + ar[2]) / 2
                -lowest(ms, FOOT)
            }
            SUPPORT_SEAT -> rig.seatTop - lowest(ms, SEAT)
            SUPPORT_KNEES -> {
                // the knees stay on one spot of the floor, the shins on it
                val kl = knee(ms, "L"); val kr = knee(ms, "R")
                dx = -(kl[0] + kr[0]) / 2; dz = -(kl[2] + kr[2]) / 2
                -shinPts.minOf { pt(ms, it)[1] - it.r }
            }
            SUPPORT_HANG, SUPPORT_DIP -> {
                val l = grip(ms, "L"); val r = grip(ms, "R")
                dx = -(l[0] + r[0]) / 2; dz = -(l[2] + r[2]) / 2
                barY - (l[1] + r[1]) / 2
            }
            else -> -lowest(ms, FOOT)
        }
        val t = Poser.mT(dx, dy, dz)
        return Array(ms.size) { Poser.mul(t, ms[it]) }
    }

    /** For hanging or dips: the bar height that keeps the feet off the floor in every frame. */
    fun barHeight(frames: List<Array<DoubleArray>>, min: Double = BAR_MIN): Double {
        var need = min
        for (ms in frames) {
            val hung = place(ms, SUPPORT_HANG, 0.0)
            need = maxOf(need, .08 - lowest(hung, FOOT or LIMB or TORSO))
        }
        return need
    }

    /** A bike saddle height that keeps the feet 12 cm off the floor (above the cranks) in every frame. */
    fun saddleHeight(frames: List<Array<DoubleArray>>, min: Double): Double =
        maxOf(min, frames.maxOf { ms -> lowest(ms, SEAT) - lowest(ms, FOOT) } + .12)

    fun lowestAll(ms: Array<DoubleArray>) = lowest(ms, TORSO or SEAT or FOOT or LIMB)

}
