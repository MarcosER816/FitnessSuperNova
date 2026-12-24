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
            // where the planning body's hands and feet touched the floor or equipment that stays put, so the avatar's
            // reach them too, whatever its proportions
            val touch = touches(b, ms, keep.map { it.index })
            if (touch.isNotEmpty()) obj("touch") { for ((k, v) in touch) nums(k, 4) { v.forEach { add(it) } } }
            if (keep.isNotEmpty()) nums("clear", 3) { clears(b, ms, keep.map { it.index }, touch).forEach { add(it) } }
            // the pieces the planning body rests on (its trunk or seat on them): they stay, the avatar's body goes up off them
            arr("rest") { rests(b, ms, keep.map { it.index }).forEach { s(it.toString()) } }
            nums("view", 4) { b.view.forEach { add(it.toDouble()) } }
        }
        return j.toString()
    }

    /** the ends that can touch something: hands where they hold, the toes and heels (with the radius of their points) */
    private val ends: List<Pair<String, (Array<DoubleArray>) -> DoubleArray>> = buildList {
        for (s in listOf("L", "R")) {
            val x = if (s == "L") 1f else -1f
            add("grip$s" to { m -> Stage.grip(m, s) })
            add("toe$s" to { m -> Poser.ap(m[bone("ankle$s")], floatArrayOf(.13f * x, .02f, .15f)) })
            add("heel$s" to { m -> Poser.ap(m[bone("ankle$s")], floatArrayOf(.117f * x, .03f, -.06f)) })
        }
    }
    private val endR = mapOf("toe" to .02, "heel" to .03, "grip" to .0)

    /** how far [p] is from piece [i] of frame [f] (its 3×4 rows: axes scaled by the sizes, then the centre); inside: 0 */
    fun pieceDist(b: Baked, f: Int, i: Int, p: DoubleArray): Double {
        val np = b.pieces.size
        val r = DoubleArray(12) { b.propRows[(f * np + i) * 12 + it].toDouble() }
        val M = arrayOf(doubleArrayOf(r[0], r[1], r[2]), doubleArrayOf(r[4], r[5], r[6]), doubleArrayOf(r[8], r[9], r[10]))
        val d = doubleArrayOf(p[0] - r[3], p[1] - r[7], p[2] - r[11])
        val l = solve3(M, d) ?: return 1e9
        if (b.pieces[i].shape == Props.BOX) for (k in 0 until 3) l[k] = l[k].coerceIn(-.5, .5)
        else {
            l[1] = l[1].coerceIn(-.5, .5)
            val q = kotlin.math.hypot(l[0], l[2]); if (q > 1) { l[0] /= q; l[2] /= q }
        }
        // from p to the nearest point of the piece, M·l + c
        val w = DoubleArray(3) { p[it] - (M[it][0] * l[0] + M[it][1] * l[1] + M[it][2] * l[2] + r[it * 4 + 3]) }
        return kotlin.math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2])
    }

    private fun solve3(M: Array<DoubleArray>, v: DoubleArray): DoubleArray? {
        val a = M; val det = a[0][0] * (a[1][1] * a[2][2] - a[1][2] * a[2][1]) - a[0][1] * (a[1][0] * a[2][2] - a[1][2] * a[2][0]) + a[0][2] * (a[1][0] * a[2][1] - a[1][1] * a[2][0])
        if (kotlin.math.abs(det) < 1e-12) return null
        fun col(c: Int) = Array(3) { r -> DoubleArray(3) { k -> if (k == c) v[r] else a[r][k] } }
        fun d3(m: Array<DoubleArray>) = m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])
        return DoubleArray(3) { d3(col(it)) / det }
    }

    /**
     * Per end that touches something in some frame: per frame kind (0 free, 1 the floor, 2 + i: piece i of the exported
     * pieces, one that stays put) and the point where the planning body had it. The cables and pieces that move with the body don't count: they follow it.
     */
    fun touches(b: Baked, ms: List<Array<DoubleArray>>, kept: List<Int>): Map<String, List<Double>> {
        val fixed = kept.filter { b.pieces[it].att.isEmpty() }
        val out = LinkedHashMap<String, List<Double>>()
        for ((k, at) in ends) {
            val r = endR.entries.first { k.startsWith(it.key) }.value
            var any = false
            val v = ArrayList<Double>()
            for ((f, m) in ms.withIndex()) {
                val p = at(m)
                val near = fixed.minByOrNull { pieceDist(b, f, it, p) }?.takeIf { pieceDist(b, f, it, p) - r < (if (k.startsWith("grip")) .04 else .03) }
                val kind = when {
                    near != null -> 2 + kept.indexOf(near)
                    p[1] - r < (if (k.startsWith("grip")) .05 else .02) && b.support != SUPPORT_HANG -> 1
                    else -> 0
                }
                if (kind != 0) any = true
                v.add(kind.toDouble()); v.add(p[0]); v.add(p[1]); v.add(p[2])
            }
            if (any) out[k] = v
        }
        return out
    }

    /**
     * Per exported piece: how deep the planning body's rounded points (Stage.points) go into it, the hands and feet that
     * touch it on purpose left out; the avatar's points may go as deep before the piece moves back for them.
     */
    fun clears(b: Baked, ms: List<Array<DoubleArray>>, kept: List<Int>, touch: Map<String, List<Double>>): List<Double> {
        val np = b.pieces.size
        return kept.mapIndexed { j, i ->
            if (b.pieces[i].att.isNotEmpty()) return@mapIndexed 0.0
            var worst = 0.0
            for ((f, m) in ms.withIndex()) {
                val r = DoubleArray(12) { b.propRows[(f * np + i) * 12 + it].toDouble() }
                val on = touch.filter { (_, v) -> v[f * 4].toInt() == 2 + j }.keys.map { (if (it.startsWith("grip")) "arm" else "leg") + it.takeLast(1) }
                for (p in Stage.points) {
                    val k = Skeleton.bones[p.bone].key; val S = k.takeLast(1)
                    if ("arm$S" in on && (k.startsWith("wrist") || k.startsWith("elbow")) || "leg$S" in on && (k.startsWith("ankle") || k.startsWith("knee"))) continue
                    val d = com.fitnesssupernova.avatar.MotionFit.pieceNear(b.pieces[i].shape == Props.BOX, r, Stage.pt(m, p)).first
                    worst = maxOf(worst, p.r - d)
                }
            }
            worst
        }
    }

    /** the exported pieces (their index among them) that the planning body's trunk or seat rests on */
    fun rests(b: Baked, ms: List<Array<DoubleArray>>, kept: List<Int>): List<Int> {
        val np = b.pieces.size
        val trunk = Stage.points.filter { it.kind and (Stage.TORSO or Stage.SEAT) != 0 && it.kind and Stage.LIMB == 0 }
        return kept.indices.filter { j ->
            val i = kept[j]
            b.pieces[i].att.isEmpty() && listOf(0, ms.size / 2).any { f ->
                val r = DoubleArray(12) { b.propRows[(f * np + i) * 12 + it].toDouble() }
                trunk.any { p ->
                    // close, and under it
                    val q = Stage.pt(ms[f], p)
                    val (d, near) = com.fitnesssupernova.avatar.MotionFit.pieceNear(b.pieces[i].shape == Props.BOX, r, q)
                    d - p.r < .03 && (d < 0 || q[1] - near[1] > .5 * d)
                }
            }
        }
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
