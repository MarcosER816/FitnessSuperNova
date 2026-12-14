package com.fitnesssupernova.anim

import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_SEAT
import kotlin.math.PI

/**
 * Puts the posed body in the room: tilts it as a whole ("body" key) and rests it on what holds it up
 * (feet, a bench, a seat, the floor, or the hands on a bar). Runs after the reference posing, while baking.
 */
object Stage {
    const val BENCH_TOP = 0.45
    const val SEAT_TOP = 0.50
    const val BAR_MIN = 2.25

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

    /** Where a hand holds things, in rest-pose coordinates of its wrist bone (palm side, mid-hand). */
    fun gripRest(s: String): FloatArray {
        val w = Skeleton.bones[b("wrist$s")]
        val e = w.end!!
        return floatArrayOf(w.p[0] + (e[0] - w.p[0]) * .5f, w.p[1] + (e[1] - w.p[1]) * .5f, w.p[2] + (e[2] - w.p[2]) * .5f + .03f)
    }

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
            SUPPORT_FLOOR -> -lowest(ms, TORSO or SEAT or FOOT or LIMB)
            SUPPORT_BENCH -> rig.benchTop - lowest(ms, TORSO)
            SUPPORT_SEAT -> rig.seatTop - lowest(ms, SEAT)
            SUPPORT_HANG -> {
                val l = grip(ms, "L"); val r = grip(ms, "R")
                dx = -(l[0] + r[0]) / 2; dz = -(l[2] + r[2]) / 2
                barY - (l[1] + r[1]) / 2
            }
            else -> -lowest(ms, FOOT)
        }
        val t = Poser.mT(dx, dy, dz)
        return Array(ms.size) { Poser.mul(t, ms[it]) }
    }

    /** For hanging: the bar height that keeps the feet off the floor in every frame. */
    fun barHeight(frames: List<Array<DoubleArray>>, min: Double = BAR_MIN): Double {
        var need = min
        for (ms in frames) {
            val hung = place(ms, SUPPORT_HANG, 0.0)
            need = maxOf(need, .08 - lowest(hung, FOOT or LIMB or TORSO))
        }
        return need
    }

    fun lowestAll(ms: Array<DoubleArray>) = lowest(ms, TORSO or SEAT or FOOT or LIMB)

}
