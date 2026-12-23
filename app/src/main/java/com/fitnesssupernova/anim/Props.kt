package com.fitnesssupernova.anim

import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_DIP
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_SEAT
import com.fitnesssupernova.data.SUPPORT_UPPER_BACK
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Equipment drawn with a movement: bars, dumbbells, a bench, a pull-up bar, cable stations.
 * Each piece is a scaled cylinder or box; hand-held pieces follow the grips frame by frame. Built while baking.
 */
object Props {
    const val CYL = 0
    const val BOX = 1

    /** id → label, in the order the editor shows them */
    val labels: Map<String, String> = linkedMapOf(
        "barbell" to "Barbell", "barbell_back" to "Barbell on back", "dumbbells" to "Dumbbells", "dumbbell" to "Dumbbell (left)",
        "bench" to "Bench / seat", "mat" to "Mat", "bar" to "Pull-up bar", "cable_low" to "Low cable (shin)", "cable_high" to "High cable (overhead)",
        "crossover_low" to "Two low cables", "crossover_high" to "Two high cables",
        "cable_mid" to "Middle cable (chest)", "cable_one" to "One-hand cable (left)", "kettlebell" to "Kettlebell / one weight in both hands",
        "barbell_hips" to "Barbell on the hips", "dip_bars" to "Dip bars", "leg_press" to "Leg press", "leg_extension" to "Leg extension machine",
        "leg_curl" to "Leg curl machine", "machine_handles" to "Machine handles", "bike" to "Bike",
        "arm_rest" to "Arm rest (preacher pad)", "roman_chair" to "Roman chair (arm pads)",
    )
    private val bothHands = listOf("barbell", "barbell_back", "barbell_hips", "dumbbells", "bar", "cable_low", "cable_high", "cable_mid",
        "crossover_low", "crossover_high", "kettlebell", "dip_bars", "machine_handles", "bike", "roman_chair")
    /** props that carry the logged weight */
    val loadProps = setOf("barbell", "barbell_back", "barbell_hips", "dumbbells", "dumbbell", "kettlebell", "cable_low", "cable_high", "cable_mid",
        "crossover_low", "crossover_high", "cable_one", "leg_press", "leg_extension", "leg_curl", "machine_handles")
    private val pulleyProps = listOf("cable_low", "cable_high", "cable_mid", "crossover_low", "crossover_high", "cable_one")

    private const val STEEL = 0xFFB4BAC4.toInt()
    private const val PLATE = 0xFF3B414D.toInt()
    private const val RUBBER = 0xFF2E333D.toInt()
    private const val PAD = 0xFF39404C.toInt()
    private const val FRAME = 0xFF5A616E.toInt()
    private const val CABLE = 0xFF1C1F26.toInt()
    private const val MAT = 0xFF2A3A4A.toInt()

    /**
     * One piece of equipment. [att]: the point of the body it moves with when the avatar's proportions differ from the
     * planning body ("gripL", "grips", "feet", ...; "~" + point: a cable, stretched from its fixed end to that point; "" stays put).
     * [dumbbell]: a dumbbell, which the avatar draws itself in its hand.
     */
    class Piece(val shape: Int, val color: Int, val att: String = "", val dumbbell: Boolean = false)

    /** how far each hand (left, right) closes: around a bar, a dumbbell or a cable handle */
    fun grip(m: Movement): FloatArray {
        val p = m.props
        val both = m.support == SUPPORT_DIP || bothHands.any { it in p }
        return floatArrayOf(if (both || "dumbbell" in p || "cable_one" in p) 1f else 0f, if (both) 1f else 0f)
    }

    /** The pieces of a movement and their 3×4 rows (unit shape → room) for every frame, frame-major. */
    class Built(val pieces: List<Piece>, val rows: FloatArray)

    private class Frame(val ms: Array<DoubleArray>) {
        val shapes = ArrayList<Piece>()
        val rows = ArrayList<Float>()
        /** what the next pieces are attached to (see [Piece.att]) */
        var att = ""
        var dumbbell = false
        /** runs [f] with the pieces it makes attached to [a] */
        inline fun on(a: String, f: Frame.() -> Unit) { val o = att; att = a; f(); att = o }
        fun put(shape: Int, color: Int, c: DoubleArray, ax: DoubleArray, ay: DoubleArray, az: DoubleArray) {
            shapes += Piece(shape, color, att, dumbbell)
            for (r in 0 until 3) { rows += ax[r].toFloat(); rows += ay[r].toFloat(); rows += az[r].toFloat(); rows += c[r].toFloat() }
        }
        /** cylinder from its centre along [dir] (unit), [len] long */
        fun cyl(color: Int, c: DoubleArray, dir: DoubleArray, len: Double, radius: Double) {
            val (u, w) = perp(dir)
            put(CYL, color, c, scale(u, radius), scale(dir, len), scale(w, radius))
        }
        fun cylBetween(color: Int, a: DoubleArray, b: DoubleArray, radius: Double) {
            val d = sub(b, a); val l = norm(d)
            if (l < 1e-6) return cyl(color, a, doubleArrayOf(0.0, 1.0, 0.0), 1e-4, radius)
            cyl(color, mid(a, b), scale(d, 1 / l), l, radius)
        }
        /** box with sizes along x (width), y (height), z (depth); [fwd] = its z direction on the floor */
        /** box along any three perpendicular unit axes, with its sizes along them */
        fun boxAxes(color: Int, c: DoubleArray, ax: DoubleArray, sx: Double, ay: DoubleArray, sy: Double, az: DoubleArray, sz: Double) =
            put(BOX, color, c, scale(ax, sx), scale(ay, sy), scale(az, sz))
        fun box(color: Int, c: DoubleArray, sx: Double, sy: Double, sz: Double, fwd: DoubleArray = doubleArrayOf(0.0, 0.0, 1.0)) {
            val z = flat(fwd); val x = doubleArrayOf(z[2], 0.0, -z[0])
            put(BOX, color, c, scale(x, sx), doubleArrayOf(0.0, sy, 0.0), scale(z, sz))
        }
    }

    fun build(m: Movement, frames: List<Array<DoubleArray>>, barY: Double, rig: Rig = Rig()): Built {
        val out = frames.map { Frame(it) }
        if (frames.isEmpty() || m.props.isEmpty()) return Built(emptyList(), FloatArray(0))
        val f0 = frames[0]
        val gl = frames.map { Stage.grip(it, "L") }
        val gr = frames.map { Stage.grip(it, "R") }
        val i2 = Baker.poseFrame(m, frames.size, 1)
        val pelvis = Stage.pt(f0, Stage.points[0])
        val head = Stage.pt(f0, Stage.points[4])

        for (p in m.props) when (p) {
            "barbell" -> out.forEachIndexed { i, f ->
                var d = sub(gl[i], gr[i]); val l = norm(d)
                d = if (l < .1) doubleArrayOf(1.0, 0.0, 0.0) else scale(d, 1 / l)
                f.on("grips") { barbell(f, mid(gl[i], gr[i]), d, rig) }
            }
            "barbell_back" -> out.forEach { f ->
                val t3 = f.ms[Skeleton.index.getValue("t3")]
                f.on("back") { barbell(f, Poser.ap(t3, floatArrayOf(0f, 1.46f, -.12f)), unit(doubleArrayOf(t3[0], t3[1], t3[2])), rig) }
            }
            "dumbbells", "dumbbell" -> out.forEachIndexed { i, f ->
                for (s in if (p == "dumbbell") listOf("L") else listOf("L", "R")) {
                    val w = f.ms[Skeleton.index.getValue("wrist$s")]
                    f.dumbbell = true
                    f.on("grip$s") { dumbbell(f, if (s == "L") gl[i] else gr[i], unit(doubleArrayOf(w[0], w[1], w[2]))) }
                    f.dumbbell = false
                }
            }
            "bench" -> {
                val bench = benchFor(m, f0, pelvis, head, gr, rig)
                out.forEach { f -> bench(f) }
            }
            "mat" -> {
                val d = flat(sub(head, pelvis)).takeIf { m.support == SUPPORT_FLOOR || m.support == SUPPORT_BENCH } ?: doubleArrayOf(0.0, 0.0, 1.0)
                val c = doubleArrayOf(pelvis[0] + d[0] * .25, .004, pelvis[2] + d[2] * .25)
                out.forEach { it.box(MAT, c, rig.matWidth, .008, rig.matLength, d) }
            }
            "bar" -> {
                val y = if (m.support == SUPPORT_HANG) barY else frames.indices.maxOf { (gl[it][1] + gr[it][1]) / 2 }
                val z = if (m.support == SUPPORT_HANG) 0.0 else (gl[0][2] + gr[0][2]) / 2
                out.forEach { f ->
                    f.cyl(STEEL, doubleArrayOf(0.0, y, z), doubleArrayOf(1.0, 0.0, 0.0), rig.barWidth, .016)
                    for (x in listOf(-rig.barWidth / 2 - .01, rig.barWidth / 2 + .01)) f.box(FRAME, doubleArrayOf(x, (y + .06) / 2, z), .06, y + .06, .06)
                }
            }
            "cable_low", "cable_high", "cable_mid", "crossover_low", "crossover_high" -> cables(out, gl, gr, p, rig)
            "cable_one" -> {
                val pulley = pulleys(gl, gr, p, rig, i2)[0]
                out.forEachIndexed { i, f ->
                    column(f, pulley[0] + (if (pulley[0] > gl[0][0]) .08 else -.08), pulley[2], pulley, doubleArrayOf(0.0, 0.0, 1.0))
                    f.on("~gripL") { cylBetween(CABLE, pulley, gl[i], .006) }
                    val w = f.ms[Skeleton.index.getValue("wristL")]
                    f.on("gripL") { cyl(STEEL, gl[i], unit(doubleArrayOf(w[0], w[1], w[2])), .13, .014) }
                }
            }
            "kettlebell" -> out.forEachIndexed { i, f ->
                val c = mid(gl[i], gr[i]); var d = sub(gl[i], gr[i]); val l = norm(d)
                d = if (l < .05) doubleArrayOf(1.0, 0.0, 0.0) else scale(d, 1 / l)
                f.on("grips") {
                    cyl(STEEL, c, d, maxOf(.14, l + .04), .012)
                    cyl(PLATE, add(c, doubleArrayOf(0.0, -.13, 0.0)), doubleArrayOf(0.0, 1.0, 0.0), .15, .09)
                }
            }
            "barbell_hips" -> out.forEach { f ->
                val pv = f.ms[Skeleton.index.getValue("pelvis")]
                f.on("hips") { barbell(f, Stage.pt(f.ms, HIPS), unit(doubleArrayOf(pv[0], pv[1], pv[2])), rig) }
            }
            "dip_bars" -> {
                val y = if (m.support == SUPPORT_DIP) barY else frames.indices.maxOf { (gl[it][1] + gr[it][1]) / 2 }
                val zc = (gl[0][2] + gr[0][2]) / 2
                val xs = listOf(gl[0][0] + .02, gr[0][0] - .02)
                out.forEach { f ->
                    for (x in xs) {
                        f.cyl(STEEL, doubleArrayOf(x, y, zc), doubleArrayOf(0.0, 0.0, 1.0), .8, .02)
                        for (z in listOf(zc - .35, zc + .35)) f.box(FRAME, doubleArrayOf(x, (y - .02) / 2, z), .05, y - .02, .05)
                    }
                }
            }
            "leg_press" -> legPress(out, m, frames, i2)
            "bike" -> bike(out, frames, gl, gr)
            "arm_rest" -> {
                val draw = armRest(f0, if ("cable_low" in m.props) pulleys(gl, gr, "cable_low", rig)[0] else null)
                out.forEach(draw)
            }
            "roman_chair" -> {
                val draw = romanChair(f0, gl[0], gr[0])
                out.forEach(draw)
            }
            "leg_extension", "leg_curl" -> legPad(out, frames, i2)
            "machine_handles" -> {
                val piv = listOf("L", "R").map { s ->
                    val sh = Stage.pt(f0, Stage.points.first { it.bone == Skeleton.index.getValue("shoulder$s") })
                    doubleArrayOf(sh[0] + (if (sh[0] > 0) .3 else -.3), sh[1] + .3, sh[2] - .2)
                }
                val h = piv.maxOf { it[1] } + .1; val zb = piv.minOf { it[2] } - .1
                out.forEachIndexed { i, f ->
                    for ((k, g) in listOf(gl[i], gr[i]).withIndex()) {
                        val w = f.ms[Skeleton.index.getValue(if (k == 0) "wristL" else "wristR")]
                        val s = if (k == 0) "L" else "R"
                        f.on("grip$s") { cyl(STEEL, g, unit(doubleArrayOf(w[0], w[1], w[2])), .15, .016) }
                        f.on("~grip$s") { cylBetween(FRAME, piv[k], g, .022) }
                    }
                    f.box(FRAME, doubleArrayOf(0.0, h / 2, zb), .14, h, .1)
                    f.cylBetween(FRAME, piv[0], piv[1], .03)
                }
            }
        }
        val pieces = out[0].shapes
        val rows = FloatArray(out.size * pieces.size * 12)
        out.forEachIndexed { i, f -> f.rows.forEachIndexed { k, v -> rows[i * pieces.size * 12 + k] = v } }
        return Built(pieces, rows)
    }

    private fun barbell(f: Frame, c: DoubleArray, d: DoubleArray, rig: Rig) {
        val h = rig.barbellLength / 2
        f.cyl(STEEL, c, d, rig.barbellLength, .014)
        for (s in listOf(-1.0, 1.0)) {
            f.cyl(STEEL, add(c, scale(d, s * (h - .34))), d, .05, .032)
            f.cyl(PLATE, add(c, scale(d, s * (h - .28))), d, .055, rig.plateRadius)
            f.cyl(RUBBER, add(c, scale(d, s * (h - .225))), d, .04, rig.plateRadius * .75)
        }
    }

    private fun dumbbell(f: Frame, c: DoubleArray, d: DoubleArray) {
        f.cyl(STEEL, c, d, .14, .016)
        for (s in listOf(-1.0, 1.0)) f.cyl(PLATE, add(c, scale(d, s * .1)), d, .065, .055)
    }

    /** a bench under the back (lying), a seat under the hips (sitting), or a bench under the right hand (standing) */
    private fun benchFor(m: Movement, f0: Array<DoubleArray>, pelvis: DoubleArray, head: DoubleArray, gr: List<DoubleArray>, rig: Rig): (Frame) -> Unit =
        when (m.support) {
            SUPPORT_BENCH -> if (kotlin.math.abs(Stage.trunkIncline(f0)) >= Stage.FLAT_BENCH) adjustableBench(f0, rig) else {
                val d = flat(sub(head, pelvis))
                // a leg curl bench reaches the knees, so the thighs lie on it
                val kn = Skeleton.index.getValue("kneeL")
                val knee = Poser.ap(f0[kn], Skeleton.bones[kn].p)
                val back = if ("leg_curl" in m.props) maxOf(.16, dot(sub(pelvis, knee), d) - .04) else .16
                val a = sub(pelvis, scale(d, back)); val h = add(head, scale(d, .06))
                val len = norm(flat3(sub(h, a))); val c = mid(a, h)
                val top = rig.benchTop
                fun(f: Frame) {
                    f.box(PAD, doubleArrayOf(c[0], top - .04, c[2]), .3, .08, len, d)
                    f.box(FRAME, doubleArrayOf(c[0], (top - .08) / 2, c[2]), .1, top - .08, len * .8, d)
                }
            }
            SUPPORT_SEAT -> {
                val c = Stage.pt(f0, Stage.points[0]); val top = rig.seatTop
                fun(f: Frame) {
                    f.box(PAD, doubleArrayOf(c[0], top - .04, c[2] - .02), .36, .08, .36)
                    f.box(FRAME, doubleArrayOf(c[0], (top - .08) / 2, c[2] - .02), .08, top - .08, .08)
                }
            }
            SUPPORT_UPPER_BACK -> {
                // a bench across the back, its front edge at the shoulder blades
                val d = flat(sub(head, pelvis)); val bp = Stage.pt(f0, Stage.points[2]); val top = rig.benchTop
                val c = add(doubleArrayOf(bp[0], 0.0, bp[2]), scale(d, .14))
                fun(f: Frame) {
                    f.box(PAD, doubleArrayOf(c[0], top - .04, c[2]), 1.2, .08, .36, d)
                    f.box(FRAME, doubleArrayOf(c[0], (top - .08) / 2, c[2]), .9, top - .08, .1, d)
                }
            }
            else -> footBench(f0, rig) ?: run {
                val g = gr.minBy { it[1] }; val top = if (rig.benchTop != Rig().benchTop) rig.benchTop else (g[1] - .03).coerceIn(.3, .75)
                fun(f: Frame) {
                    f.box(PAD, doubleArrayOf(g[0], top - .04, g[2] - .15), .3, .08, .9)
                    f.box(FRAME, doubleArrayOf(g[0], (top - .08) / 2, g[2] - .15), .1, top - .08, .7)
                }
            }
        }

    /**
     * Where the pulleys are, for a cable prop: one in front of the hands (cable_low / _mid / _high), one on each side
     * (crossovers, left hand first), or, for the one-hand cable, along the line the hand pulls away from: the cable
     * points at its pulley at the start of the rep (pose 1, frame 0) and the hand moves away from it toward pose 2 (frame [i2]).
     * Also used by the strain model, since the cable pulls the hands toward them.
     */
    fun pulleys(gl: List<DoubleArray>, gr: List<DoubleArray>, prop: String, rig: Rig = Rig(), i2: Int = 0): List<DoubleArray> {
        val n = gl.size
        val py = when { prop.endsWith("high") -> rig.pulleyHigh; prop.endsWith("mid") -> rig.pulleyMid; else -> rig.pulleyLow }
        return when (prop) {
            "cable_one" -> {
                val a = gl[0]; val b = gl[i2.coerceIn(0, n - 1)]
                val d = sub(a, b); val l = norm(d)
                val u = if (l < .05) doubleArrayOf(0.0, 0.0, 1.0) else scale(d, 1 / l)
                val q = add(a, scale(u, .9))
                listOf(doubleArrayOf(q[0], q[1].coerceIn(.1, 2.3), q[2]))
            }
            "crossover_low", "crossover_high" -> {
                val z = (0 until n).sumOf { (gl[it][2] + gr[it][2]) / 2 } / n - .1
                val x = rig.crossWidth / 2
                listOf(doubleArrayOf(x, py, z), doubleArrayOf(-x, py, z))
            }
            else -> {
                val mids = (0 until n).map { mid(gl[it], gr[it]) }
                // high: above the middle of the hands' path, a little in front, so the cable stretches as they pull down
                val z = if (prop == "cable_high") (mids.minOf { it[2] } + mids.maxOf { it[2] }) / 2 + .15 else mids.maxOf { it[2] } + .45
                listOf(doubleArrayOf(mids.sumOf { it[0] } / n, py, z))
            }
        }
    }

    /** a cable station: one column in front with a handle bar between the hands, or a column on each side with a handle per hand */
    private fun cables(out: List<Frame>, gl: List<DoubleArray>, gr: List<DoubleArray>, prop: String, rig: Rig) {
        val n = out.size
        val ps = pulleys(gl, gr, prop, rig)
        if (!prop.startsWith("crossover")) {
            val mids = (0 until n).map { mid(gl[it], gr[it]) }
            val pulley = ps[0]; val x = pulley[0]; val z = pulley[2]
            out.forEachIndexed { i, f ->
                column(f, x, z + .08, pulley, doubleArrayOf(1.0, 0.0, 0.0))
                f.on("~grips") { cylBetween(CABLE, pulley, mids[i], .006) }
                val d = sub(gl[i], gr[i]); val l = norm(d)
                f.on("grips") {
                    if (l > .1) cyl(STEEL, mids[i], scale(d, 1 / l), l + .08, .013)
                    else cyl(STEEL, mids[i], doubleArrayOf(1.0, 0.0, 0.0), .16, .013)
                }
            }
        } else {
            out.forEachIndexed { i, f ->
                for ((k, g) in listOf(0 to gl[i], 1 to gr[i])) {
                    val pulley = ps[k]
                    column(f, pulley[0] + (if (pulley[0] > 0) .08 else -.08), pulley[2], pulley, doubleArrayOf(0.0, 0.0, 1.0))
                    val s = if (k == 0) "L" else "R"
                    f.on("~grip$s") { cylBetween(CABLE, pulley, g, .006) }
                    f.on("grip$s") { cyl(STEEL, g, doubleArrayOf(0.0, 1.0, 0.0), .13, .014) }
                }
            }
        }
    }

    // ---------- machines ----------
    /** across the front of the hips, where a hip-thrust bar rests */
    val HIPS = Stage.Pt(Skeleton.index.getValue("pelvis"), floatArrayOf(0f, .86f, .15f), 0.0, 0)
    /** the balls of the feet (a leg press platform) */
    fun foot(s: String) = Stage.Pt(Skeleton.index.getValue("ankle$s"), floatArrayOf(if (s == "L") .125f else -.125f, .025f, .09f), 0.0, 0)
    fun feet(ms: Array<DoubleArray>) = mid(Stage.pt(ms, foot("L")), Stage.pt(ms, foot("R")))
    /** low on the shin, where a leg extension or leg curl pad sits */
    fun shin(ms: Array<DoubleArray>, s: String) =
        Stage.pt(ms, Stage.Pt(Skeleton.index.getValue("knee$s"), floatArrayOf(if (s == "L") .117f else -.117f, .14f, -.01f), 0.0, 0))

    /** the way a point moves from pose 1 (frame 0) to pose 2 (frame [i2]): the way the machine resists */
    private fun way(at: (Array<DoubleArray>) -> DoubleArray, frames: List<Array<DoubleArray>>, i2: Int): DoubleArray {
        val d = sub(at(frames[i2.coerceIn(0, frames.size - 1)]), at(frames[0])); val l = norm(d)
        return if (l < .02) UP else scale(d, 1 / l)
    }

    private fun legPress(out: List<Frame>, m: Movement, frames: List<Array<DoubleArray>>, i2: Int) {
        val n = way(::feet, frames, i2)
        val x = doubleArrayOf(1.0, 0.0, 0.0)
        val h = unit(cross(n, x))
        val c0 = feet(frames[0])
        val railStart = add(c0, scale(h, -.28))
        out.forEach { f ->
            val c = add(feet(f.ms), scale(n, .035))
            f.on("feet") {
                boxAxes(PLATE, c, x, .7, n, .04, h, .55)
                for (s in listOf(-.45, .45)) cyl(PLATE, add(add(c, scale(n, .2)), scale(x, s)), x, .08, .2)
            }
            for (s in listOf(-.3, .3)) {
                val a = add(railStart, scale(x, s))
                f.cylBetween(STEEL, a, add(a, scale(n, 1.1)), .025)
                f.box(FRAME, doubleArrayOf(a[0], a[1].coerceAtLeast(.05) / 2, a[2]), .06, a[1].coerceAtLeast(.05), .06)
            }
        }
    }

    private fun legPad(out: List<Frame>, frames: List<Array<DoubleArray>>, i2: Int) {
        val wl = way({ shin(it, "L") }, frames, i2); val wr = way({ shin(it, "R") }, frames, i2)
        val kn = Skeleton.index.getValue("kneeR")
        val k0 = Poser.ap(frames[0][kn], Skeleton.bones[kn].p)
        val pivot = doubleArrayOf(-.3, k0[1], k0[2])
        out.forEach { f ->
            val c = mid(add(shin(f.ms, "L"), scale(wl, .07)), add(shin(f.ms, "R"), scale(wr, .07)))
            f.on("shins") { cyl(PAD, c, doubleArrayOf(1.0, 0.0, 0.0), .5, .045) }
            f.on("~shins") { cylBetween(FRAME, pivot, doubleArrayOf(-.3, c[1], c[2]), .025) }
            f.box(FRAME, doubleArrayOf(-.3, pivot[1] / 2, pivot[2]), .06, pivot[1], .06)
        }
    }

    /**
     * A stationary bike: the saddle under the hips, cranks turning about the middle of the feet's path,
     * a flywheel, and the handlebar where the hands are.
     */
    private fun bike(out: List<Frame>, frames: List<Array<DoubleArray>>, gl: List<DoubleArray>, gr: List<DoubleArray>) {
        val n = frames.size
        val fl = frames.map { Stage.pt(it, foot("L")) }; val fr = frames.map { Stage.pt(it, foot("R")) }
        val c = doubleArrayOf(0.0, (fl + fr).sumOf { it[1] } / (2 * n), (fl + fr).sumOf { it[2] } / (2 * n))
        val f0 = frames[0]
        val seatPts = Stage.points.filter { it.kind == Stage.SEAT }
        val saddleY = seatPts.minOf { Stage.pt(f0, it)[1] - it.r }
        val pv = Stage.pt(f0, Stage.points[0])
        val saddle = doubleArrayOf(pv[0], saddleY - .03, pv[2])
        val hand = DoubleArray(3) { a -> (0 until n).sumOf { gl[it][a] + gr[it][a] } / (2 * n) }
        val fz = maxOf(hand[2], c[2] + .25)
        val x = doubleArrayOf(1.0, 0.0, 0.0)
        out.forEachIndexed { i, f ->
            f.box(PAD, saddle, .16, .06, .26)
            f.cylBetween(FRAME, doubleArrayOf(saddle[0], saddle[1] - .03, saddle[2]), c, .02)
            f.cylBetween(FRAME, c, doubleArrayOf(0.0, hand[1] - .04, fz), .02)
            f.cyl(STEEL, doubleArrayOf(0.0, hand[1], hand[2]), x, .48, .014)
            f.cylBetween(FRAME, doubleArrayOf(0.0, hand[1] - .04, fz), doubleArrayOf(0.0, hand[1], hand[2]), .016)
            f.cylBetween(FRAME, doubleArrayOf(0.0, .04, fz + .05), doubleArrayOf(0.0, hand[1] - .04, fz), .025)
            f.cyl(PLATE, doubleArrayOf(0.0, c[1] + .05, (c[2] + fz) / 2 + .05), x, .05, .22)
            f.box(FRAME, doubleArrayOf(0.0, .03, (saddle[2] + fz) / 2), .5, .06, kotlin.math.abs(fz - saddle[2]) + .5)
            f.cyl(STEEL, c, x, .06, .09)
            for ((s, q) in listOf("L" to fl[i], "R" to fr[i])) {
                f.on("~foot$s") { cylBetween(STEEL, doubleArrayOf(q[0] * .6, c[1], c[2]), doubleArrayOf(q[0] * .6, q[1] - .02, q[2]), .012) }
                f.on("foot$s") { box(RUBBER, doubleArrayOf(q[0], q[1] - .03, q[2]), .1, .02, .1) }
            }
        }
    }

    /** a bench set at an angle: a seat under the hips and a back pad along the trunk (incline, upright or decline) */
    private fun adjustableBench(f0: Array<DoubleArray>, rig: Rig): (Frame) -> Unit {
        val top = rig.benchTop
        val pv = Stage.pt(f0, Stage.points[0]); val up = Stage.pt(f0, Stage.points[3])
        val t = unit(sub(up, pv))
        val pm = f0[Skeleton.index.getValue("pelvis")]
        // the pad is behind the back, or under the chest when lying face down on it (chest-supported raises)
        val down = Stage.facingDown(f0)
        var nb = unit(if (down) doubleArrayOf(pm[8], pm[9], pm[10]) else doubleArrayOf(-pm[8], -pm[9], -pm[10]))
        nb = unit(sub(nb, scale(t, dot(nb, t))))
        val w = unit(cross(t, nb))
        val a = add(pv, scale(t, .02)); val e = add(up, scale(t, .3))
        val c = add(mid(a, e), scale(nb, .16))
        val len = norm(sub(e, a))
        val fwd = flat(scale(t, -1.0))
        return fun(f: Frame) {
            if (!down) {
                f.box(PAD, doubleArrayOf(pv[0], top - .04, pv[2]), .34, .08, .38, fwd)
                f.box(FRAME, doubleArrayOf(pv[0], (top - .08) / 2, pv[2]), .08, top - .08, .08)
            }
            f.boxAxes(PAD, c, w, .3, nb, .07, t, len)
            val foot = doubleArrayOf(c[0], 0.0, c[2]); val brace = add(c, scale(nb, .04))
            if (brace[1] > top) f.cylBetween(FRAME, foot, brace, .025)
        }
    }

    /**
     * A preacher pad under the upper arms, set where they are at the start of the rep, on a post; mounted on the
     * low cable column when there is one ([pulley]).
     */
    private fun armRest(f0: Array<DoubleArray>, pulley: DoubleArray?): (Frame) -> Unit {
        val bi = Skeleton.index
        fun joint(k: String) = Poser.ap(f0[bi.getValue(k)], Skeleton.bones[bi.getValue(k)].p)
        val sh = mid(joint("shoulderL"), joint("shoulderR")); val el = mid(joint("elbowL"), joint("elbowR"))
        val len = norm(sub(el, sh)); val u = unit(sub(el, sh))
        val dn = doubleArrayOf(0.0, -1.0, 0.0)
        val n = unit(sub(dn, scale(u, dot(dn, u))).let { if (norm(it) < .1) doubleArrayOf(0.0, 0.0, -1.0) else it })
        val x = unit(cross(n, u))
        val wide = norm(sub(joint("elbowL"), joint("elbowR"))) + .2
        // The top face sits under the backs of the upper arms (arm radius + a little), the pad is 4 cm thick
        val top = .06; val thick = .04
        // It starts where its back face clears the trunk (so it never cuts into the chest) and ends just
        // above the elbows, so the forearms hang over its edge and curl freely
        val trunk = Stage.points.filter { it.kind == Stage.TORSO }.map { Stage.pt(f0, it) to it.r + .005 }
        fun clear(t: Double) = (-4..4).all { k ->
            val q = add(add(sh, scale(u, t * len)), add(scale(n, top + thick), scale(x, wide * k / 8.0)))
            trunk.all { (c, r) -> norm(sub(q, c)) > r } }
        val t1 = .92
        val t0 = generateSequence(.05) { it + .02 }.takeWhile { it < t1 - .3 }.firstOrNull { clear(it) } ?: (t1 - .3)
        val c = add(add(sh, scale(u, (t0 + t1) / 2 * len)), scale(n, top + thick / 2))
        val base = add(c, scale(n, thick / 2))
        return fun(f: Frame) {
            f.boxAxes(PAD, c, x, wide, n, thick, u, (t1 - t0) * len)
            f.cylBetween(FRAME, base, doubleArrayOf(base[0], .03, base[2]), .03)
            f.box(FRAME, doubleArrayOf(base[0], .015, base[2]), .4, .03, .4)
            if (pulley != null) {
                val y = (base[1] * .55).coerceAtLeast(.3)
                f.cylBetween(FRAME, doubleArrayOf(base[0], y, base[2]), doubleArrayOf(pulley[0], y, pulley[2] + .08), .025)
            }
        }
    }

    /** A captain's chair: forearm pads with handles at the hands and a back pad behind the trunk. */
    private fun romanChair(f0: Array<DoubleArray>, gl: DoubleArray, gr: DoubleArray): (Frame) -> Unit {
        val bi = Skeleton.index
        fun joint(k: String) = Poser.ap(f0[bi.getValue(k)], Skeleton.bones[bi.getValue(k)].p)
        val arms = listOf(joint("elbowL") to gl, joint("elbowR") to gr)
        val backZ = minOf(Stage.pt(f0, Stage.points[2])[2] - Stage.points[2].r, Stage.pt(f0, Stage.points[0])[2] - Stage.points[0].r) - .04
        val pv = Stage.pt(f0, Stage.points[0]); val up = Stage.pt(f0, Stage.points[3])
        val padY = (pv[1] + up[1]) / 2
        return fun(f: Frame) {
            for ((e, g) in arms) {
                val d = flat(sub(g, e)); val c = mid(e, g)
                f.box(PAD, doubleArrayOf(c[0], minOf(e[1], g[1]) - .07, c[2] - d[2] * .05), .11, .05, norm(flat3(sub(g, e))) + .12, d)
                f.cyl(STEEL, doubleArrayOf(g[0], g[1], g[2]), doubleArrayOf(0.0, 1.0, 0.0), .12, .016)
                val px = g[0] + (if (g[0] > 0) .1 else -.1)
                f.box(FRAME, doubleArrayOf(px, (g[1] - .08) / 2, backZ), .05, g[1] - .08, .05)
                f.cylBetween(FRAME, doubleArrayOf(px, g[1] - .1, backZ), doubleArrayOf(px, g[1] - .1, g[2]), .02)
            }
            f.box(PAD, doubleArrayOf(0.0, padY, backZ - .03), .36, maxOf(.4, up[1] - pv[1] + .2), .06)
            f.box(FRAME, doubleArrayOf(0.0, .02, backZ - .1), .9, .04, .5)
        }
    }

    /** standing with one foot up behind (Bulgarian split squat): a bench under that foot's toes */
    private fun footBench(f0: Array<DoubleArray>, rig: Rig): ((Frame) -> Unit)? {
        val toes = listOf("L", "R").map { s ->
            Stage.pt(f0, Stage.Pt(Skeleton.index.getValue("ankle$s"), floatArrayOf(if (s == "L") .13f else -.13f, .02f, .15f), 0.0, 0))
        }
        val t = toes.maxBy { it[1] }
        if (t[1] < .25) return null
        val top = (t[1] - .02).coerceIn(.3, .75)
        return fun(f: Frame) {
            f.box(PAD, doubleArrayOf(t[0], top - .04, t[2] - .3), .3, .08, .75)
            f.box(FRAME, doubleArrayOf(t[0], (top - .08) / 2, t[2] - .3), .1, top - .08, .6)
        }
    }

    /**
     * A share of the weight, where it is held in a posed body, and what it resists: the pull toward a pulley, or a
     * direction ([dir], up for a free weight; a machine resists the way its pad or handle moves from pose 1 to pose 2).
     */
    class Load(val share: Double, val at: (Array<DoubleArray>) -> DoubleArray, val pulley: DoubleArray?, val dir: DoubleArray = UP, val code: String = "grips") {
        /** how far the load has moved against what holds it back */
        fun pos(ms: Array<DoubleArray>): Double {
            val q = at(ms)
            return pulley?.let { pu -> sqrt((0 until 3).sumOf { (q[it] - pu[it]).let { d -> d * d } }) } ?: dot(q, dir)
        }
    }

    /** where the weight of a movement is: a bar, dumbbells, a cable, a machine pad or handles (one entry per part) */
    fun loads(m: Movement, frames: List<Array<DoubleArray>>, rig: Rig = Rig()): List<Load> {
        val gripL: (Array<DoubleArray>) -> DoubleArray = { Stage.grip(it, "L") }
        val gripR: (Array<DoubleArray>) -> DoubleArray = { Stage.grip(it, "R") }
        val hands: (Array<DoubleArray>) -> DoubleArray = { mid(Stage.grip(it, "L"), Stage.grip(it, "R")) }
        val back = Stage.Pt(Skeleton.index.getValue("t3"), floatArrayOf(0f, 1.46f, -.12f), 0.0, 0)
        val p = m.props
        val i2 = Baker.poseFrame(m, frames.size, 1)
        val gl by lazy { frames.map(gripL) }
        val gr by lazy { frames.map(gripR) }
        val cable = pulleyProps.firstOrNull { it in p }
        return when {
            "barbell_back" in p -> listOf(Load(1.0, { Stage.pt(it, back) }, null, code = "back"))
            "barbell_hips" in p -> listOf(Load(1.0, { Stage.pt(it, HIPS) }, null, code = "hips"))
            "barbell" in p -> listOf(Load(1.0, hands, null))
            "dumbbells" in p -> listOf(Load(.5, gripL, null, code = "gripL"), Load(.5, gripR, null, code = "gripR"))
            "dumbbell" in p -> listOf(Load(1.0, gripL, null, code = "gripL"))
            "kettlebell" in p -> listOf(Load(1.0, hands, null))
            cable == "cable_one" -> listOf(Load(1.0, gripL, pulleys(gl, gr, cable, rig, i2)[0], code = "gripL"))
            cable != null && cable.startsWith("crossover") -> pulleys(gl, gr, cable, rig).let { listOf(Load(.5, gripL, it[0], code = "gripL"), Load(.5, gripR, it[1], code = "gripR")) }
            cable != null -> listOf(Load(1.0, hands, pulleys(gl, gr, cable, rig)[0]))
            "leg_press" in p -> listOf(Load(1.0, ::feet, null, way(::feet, frames, i2), "feet"))
            "leg_extension" in p || "leg_curl" in p -> listOf("L", "R").map { s -> val at = { ms: Array<DoubleArray> -> shin(ms, s) }; Load(.5, at, null, way(at, frames, i2), "shin$s") }
            "machine_handles" in p -> listOf(Load(.5, gripL, null, way(gripL, frames, i2), "gripL"), Load(.5, gripR, null, way(gripR, frames, i2), "gripR"))
            else -> listOf(Load(1.0, hands, null)) // anything else held: assume the hands move it
        }
    }

    private fun column(f: Frame, x: Double, z: Double, pulley: DoubleArray, wheelAxis: DoubleArray) {
        val h = maxOf(2.3, pulley[1] + .15)
        f.box(FRAME, doubleArrayOf(x, h / 2, z), .1, h, .1)
        f.box(PLATE, doubleArrayOf(x, .3, z), .2, .5, .14)
        f.cyl(STEEL, pulley, wheelAxis, .03, .05)
    }

    // ---------- small vector helpers ----------
    private fun add(a: DoubleArray, b: DoubleArray) = DoubleArray(3) { a[it] + b[it] }
    private fun sub(a: DoubleArray, b: DoubleArray) = DoubleArray(3) { a[it] - b[it] }
    private fun scale(a: DoubleArray, k: Double) = DoubleArray(3) { a[it] * k }
    private fun mid(a: DoubleArray, b: DoubleArray) = DoubleArray(3) { (a[it] + b[it]) / 2 }
    private fun norm(a: DoubleArray) = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
    private fun unit(a: DoubleArray) = scale(a, 1 / norm(a).coerceAtLeast(1e-9))
    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    private val UP = doubleArrayOf(0.0, 1.0, 0.0)
    private fun flat3(a: DoubleArray) = doubleArrayOf(a[0], 0.0, a[2])
    /** horizontal unit direction (z if [a] is vertical) */
    private fun flat(a: DoubleArray): DoubleArray {
        val l = sqrt(a[0] * a[0] + a[2] * a[2])
        return if (l < 1e-3) doubleArrayOf(0.0, 0.0, 1.0) else doubleArrayOf(a[0] / l, 0.0, a[2] / l)
    }
    /** two unit vectors perpendicular to [d] and each other */
    private fun perp(d: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val h = if (abs(d[1]) < .9) doubleArrayOf(0.0, 1.0, 0.0) else doubleArrayOf(1.0, 0.0, 0.0)
        val u = unit(doubleArrayOf(h[1] * d[2] - h[2] * d[1], h[2] * d[0] - h[0] * d[2], h[0] * d[1] - h[1] * d[0]))
        val w = doubleArrayOf(u[1] * d[2] - u[2] * d[1], u[2] * d[0] - u[0] * d[2], u[0] * d[1] - u[1] * d[0]) // u × d keeps the shape un-mirrored
        return u to w
    }
}
