package com.fitnesssupernova.anim

import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_DIP
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_KNEES
import com.fitnesssupernova.data.SUPPORT_SEAT
import com.fitnesssupernova.data.SUPPORT_UPPER_BACK

/**
 * A baked movement as the avatar page wants it (tools/muscle_generator/src/75_motion.js): the joint angles of every frame,
 * where the pelvis is in the room, what the body rests on and where the planning body touched it, the equipment and the body
 * points it moves with, the weights and the muscles the exercise works. The avatar poses itself from the angles and moves to
 * touch the same things, so a taller or heavier avatar still lies on the bench and holds the bar.
 */
object AvatarMotion {
    /** the bones the avatar takes angles for: the jointed ones (they have the same names there) */
    private val jointed = Skeleton.bones.withIndex().filter { it.value.type.isNotEmpty() }

    /** usual weight when the app does not know it: per prop, all of it (both hands together) */
    private fun defaultKg(props: List<String>) = when {
        props.any { it.startsWith("barbell") } -> 40.0
        "dumbbells" in props -> 20.0
        "dumbbell" in props -> 10.0
        "kettlebell" in props -> 16.0
        "leg_press" in props -> 80.0
        props.any { it.startsWith("cable") || it.startsWith("crossover") } -> 20.0
        props.any { it in Props.loadProps } -> 30.0
        else -> 0.0
    }

    /**
     * JSON for FSN.set({motion}). [key] names the movement (a new key starts it over); [kg] is the weight (all of it),
     * null for a usual one; [frame] moves the camera to the movement, [snap] without flying there.
     */
    fun json(b: Baked, key: String, kg: Double? = null, frame: Boolean = true, snap: Boolean = false, speed: Double = 1.0): String {
        val nf = b.frames
        val ms = List(nf) { f -> Array(b.nb) { bone -> mat(b, f, bone) } }
        val j = Json()
        j.obj {
            str("key", key); num("fps", b.fps.toDouble()); num("frames", nf.toDouble()); num("speed", speed)
            bool("frame", frame); bool("snap", snap)
            arr("bones") { jointed.forEach { s(it.value.key) } }
            nums("A", 2) { for (f in 0 until nf) for ((i, _) in jointed) for (a in 0 until 3) add(b.angles.getOrElse((f * b.nb + i) * 3 + a) { 0f }.toDouble()) }
            val pelvis = Skeleton.index.getValue("pelvis")
            nums("P", 5) { for (f in 0 until nf) for (k in 0 until 12) add(b.rows[(f * b.nb + pelvis) * 12 + k].toDouble()) }
            nums("grip", 2) { add(b.grip[0].toDouble()); add(b.grip[1].toDouble()) }
            str("support", b.support)
            // what the planning body rested on, and where it touched it, so the avatar touches the same place
            val (anchor, ref) = anchor(b.support, ms)
            raw("anchor", anchor)
            nums("ref", 4) { ref.forEach { p -> p.forEach { add(it) } } }
            // the equipment, but the dumbbells: the avatar holds its own
            val keep = b.pieces.withIndex().filter { !it.value.dumbbell }
            arr("pieces") { keep.forEach { (_, p) -> o { num("s", p.shape.toDouble()); num("c", p.color.toLong().and(0xFFFFFFFFL).toDouble()); str("a", p.att) } } }
            val np = b.pieces.size
            nums("R", 4) { for (f in 0 until nf) for ((i, _) in keep) for (k in 0 until 12) add(b.propRows[(f * np + i) * 12 + k].toDouble()) }
            val used = (keep.map { it.value.att.removePrefix("~") } + b.loads.map { it.at }).filter { it.isNotEmpty() }.toSet()
            obj("pts") { for (k in used) point(k)?.let { at -> nums(k, 4) { ms.forEach { m -> at(m).forEach { add(it) } } } } }
            val total = kg ?: defaultKg(b.props)
            obj("hold") {
                val each = if ("dumbbells" in b.props) total / 2 else total
                num("L", if ("dumbbells" in b.props || "dumbbell" in b.props) each else 0.0)
                num("R", if ("dumbbells" in b.props) each else 0.0)
            }
            arr("loads") {
                if (total > 0) b.loads.forEach { l ->
                    o {
                        str("at", l.at); num("kg", total * l.share)
                        l.pulley?.let { p -> nums("pulley", 4) { p.forEach { add(it.toDouble()) } } }
                        l.dir?.let { d -> nums("dir", 4) { d.forEach { add(it.toDouble()) } } }
                    }
                }
            }
            obj("work") { for ((id, v) in b.work) nums(id, 3) { v.forEach { add(it.toDouble()) } } }
            nums("view", 4) { b.view.forEach { add(it.toDouble()) } }
        }
        return j.toString()
    }

    /** bone [i] of frame [f] as a column-major 4×4 matrix (rest → room) */
    private fun mat(b: Baked, f: Int, i: Int): DoubleArray {
        val o = (f * b.nb + i) * 12
        val m = DoubleArray(16)
        for (r in 0 until 3) for (c in 0 until 4) m[c * 4 + r] = b.rows[o + r * 4 + c].toDouble()
        m[15] = 1.0
        return m
    }

    private fun bone(k: String) = Skeleton.index.getValue(k)
    private fun at(ms: Array<DoubleArray>, k: String, p: FloatArray) = Poser.ap(ms[bone(k)], p)
    private fun joint(ms: Array<DoubleArray>, k: String) = Poser.ap(ms[bone(k)], Skeleton.bones[bone(k)].p)
    private fun mid(a: DoubleArray, b: DoubleArray) = DoubleArray(3) { (a[it] + b[it]) / 2 }

    /** body points the avatar shares with the app (the same names in 75_motion.js) */
    private fun point(k: String): ((Array<DoubleArray>) -> DoubleArray)? = when (k) {
        "gripL", "gripR" -> { m -> Stage.grip(m, k.takeLast(1)) }
        "grips" -> { m -> mid(Stage.grip(m, "L"), Stage.grip(m, "R")) }
        "feet" -> { m -> Props.feet(m) }
        "footL", "footR" -> { m -> Stage.pt(m, Props.foot(k.takeLast(1))) }
        "shinL", "shinR" -> { m -> Props.shin(m, k.takeLast(1)) }
        "shins" -> { m -> mid(Props.shin(m, "L"), Props.shin(m, "R")) }
        "hips" -> { m -> Stage.pt(m, Props.HIPS) }
        "back" -> { m -> at(m, "t3", floatArrayOf(0f, 1.46f, -.12f)) }
        "ankles" -> { m -> mid(joint(m, "ankleL"), joint(m, "ankleR")) }
        "knees" -> { m -> mid(joint(m, "kneeL"), joint(m, "kneeR")) }
        else -> null
    }

    private fun lowest(m: Array<DoubleArray>, kinds: Int, pts: List<Stage.Pt> = Stage.points) =
        pts.filter { it.kind and kinds != 0 }.minOf { Stage.pt(m, it)[1] - it.r }

    private val shinPts = Stage.points.filter { Skeleton.bones[it.bone].key.let { k -> k.startsWith("knee") || k.startsWith("ankle") } }

    /**
     * How the avatar is moved to rest on the same thing (as Stage.place does): JSON of {y, xz | xyz} and, per frame,
     * the planning body's reference point (x, y, z). y: "sole" = the soles on the floor, a number = the lowest body points of
     * those kinds (1 trunk, 2 seat, 4 foot, 8 limb), "shin" = the shins; xz / xyz: a body point kept in place.
     */
    private fun anchor(support: String, ms: List<Array<DoubleArray>>): Pair<String, List<DoubleArray>> {
        fun refs(xz: String?, y: (Array<DoubleArray>) -> Double) = ms.map { m ->
            val p = xz?.let { point(it)!!(m) } ?: DoubleArray(3)
            doubleArrayOf(p[0], y(m), p[2])
        }
        return when (support) {
            SUPPORT_HANG, SUPPORT_DIP -> """{"xyz":"grips"}""" to ms.map { point("grips")!!(it) }
            SUPPORT_FLOOR -> """{"y":15}""" to refs(null) { lowest(it, 15) }
            SUPPORT_BENCH -> {
                val m0 = ms[0]
                when {
                    kotlin.math.abs(Stage.trunkIncline(m0)) < Stage.FLAT_BENCH -> """{"y":1}""" to refs(null) { lowest(it, Stage.TORSO) }
                    Stage.facingDown(m0) -> """{"y":"sole"}""" to refs(null) { 0.0 }
                    else -> """{"y":2}""" to refs(null) { lowest(it, Stage.SEAT) }
                }
            }
            SUPPORT_SEAT -> """{"y":2}""" to refs(null) { lowest(it, Stage.SEAT) }
            SUPPORT_KNEES -> """{"y":"shin","xz":"knees"}""" to refs("knees") { lowest(it, 15, shinPts) }
            SUPPORT_UPPER_BACK -> """{"y":"sole","xz":"ankles"}""" to refs("ankles") { 0.0 }
            else -> """{"y":"sole","xz":"ankles"}""" to refs("ankles") { 0.0 }
        }
    }

    /** a small JSON writer: numbers rounded to a few decimals keep the message short */
    private class Json {
        private val sb = StringBuilder()
        private var first = true
        private fun sep() { if (!first) sb.append(','); first = false }
        private fun key(k: String) { sep(); q(k); sb.append(':') }
        private fun q(t: String) {
            sb.append('"')
            for (c in t) when (c) { '"' -> sb.append("\\\""); '\\' -> sb.append("\\\\"); '\n' -> sb.append("\\n"); else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c) }
            sb.append('"')
        }
        fun obj(f: Json.() -> Unit) { sep(); sb.append('{'); first = true; f(); sb.append('}'); first = false }
        fun o(f: Json.() -> Unit) = obj(f)
        fun obj(k: String, f: Json.() -> Unit) { key(k); sb.append('{'); first = true; f(); sb.append('}'); first = false }
        fun arr(k: String, f: Json.() -> Unit) { key(k); sb.append('['); first = true; f(); sb.append(']'); first = false }
        fun s(v: String) { sep(); q(v) }
        fun str(k: String, v: String) { key(k); q(v) }
        fun bool(k: String, v: Boolean) { key(k); sb.append(v) }
        fun raw(k: String, v: String) { key(k); sb.append(v) }
        fun num(k: String, v: Double) { key(k); n(v, 6) }
        private fun n(v: Double, d: Int) {
            if (!v.isFinite()) { sb.append(0); return }
            val p = Math.pow(10.0, d.toDouble())
            val r = Math.round(v * p) / p
            if (r == kotlin.math.floor(r) && kotlin.math.abs(r) < 1e15) sb.append(r.toLong()) else sb.append(r)
        }
        /** an array of numbers with [d] decimals */
        fun nums(k: String, d: Int, f: Nums.() -> Unit) { key(k); sb.append('['); val w = Nums(this, d); w.f(); sb.append(']'); first = false }
        class Nums(private val j: Json, private val d: Int) {
            private var any = false
            fun add(v: Double) { if (any) j.sb.append(','); any = true; j.n(v, d) }
        }
        override fun toString() = sb.toString()
    }
}
