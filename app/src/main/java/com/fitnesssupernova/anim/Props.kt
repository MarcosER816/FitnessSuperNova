package com.fitnesssupernova.anim

import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_SEAT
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
    )

    private const val STEEL = 0xFFB4BAC4.toInt()
    private const val PLATE = 0xFF3B414D.toInt()
    private const val RUBBER = 0xFF2E333D.toInt()
    private const val PAD = 0xFF39404C.toInt()
    private const val FRAME = 0xFF5A616E.toInt()
    private const val CABLE = 0xFF1C1F26.toInt()
    private const val MAT = 0xFF2A3A4A.toInt()

    class Piece(val shape: Int, val color: Int)

    /** how far each hand (left, right) closes: around a bar, a dumbbell or a cable handle */
    fun grip(m: Movement): FloatArray {
        val p = m.props
        val both = listOf("barbell", "barbell_back", "dumbbells", "bar", "cable_low", "cable_high", "crossover_low", "crossover_high").any { it in p }
        return floatArrayOf(if (both || "dumbbell" in p) 1f else 0f, if (both) 1f else 0f)
    }

    /** The pieces of a movement and their 3×4 rows (unit shape → room) for every frame, frame-major. */
    class Built(val pieces: List<Piece>, val rows: FloatArray)

    private class Frame(val ms: Array<DoubleArray>) {
        val shapes = ArrayList<Piece>()
        val rows = ArrayList<Float>()
        fun put(shape: Int, color: Int, c: DoubleArray, ax: DoubleArray, ay: DoubleArray, az: DoubleArray) {
            shapes += Piece(shape, color)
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
        val pelvis = Stage.pt(f0, Stage.points[0])
        val head = Stage.pt(f0, Stage.points[4])

        for (p in m.props) when (p) {
            "barbell" -> out.forEachIndexed { i, f ->
                var d = sub(gl[i], gr[i]); val l = norm(d)
                d = if (l < .1) doubleArrayOf(1.0, 0.0, 0.0) else scale(d, 1 / l)
                barbell(f, mid(gl[i], gr[i]), d, rig)
            }
            "barbell_back" -> out.forEach { f ->
                val t3 = f.ms[Skeleton.index.getValue("t3")]
                barbell(f, Poser.ap(t3, floatArrayOf(0f, 1.46f, -.12f)), unit(doubleArrayOf(t3[0], t3[1], t3[2])), rig)
            }
            "dumbbells", "dumbbell" -> out.forEachIndexed { i, f ->
                for (s in if (p == "dumbbell") listOf("L") else listOf("L", "R")) {
                    val w = f.ms[Skeleton.index.getValue("wrist$s")]
                    dumbbell(f, if (s == "L") gl[i] else gr[i], unit(doubleArrayOf(w[0], w[1], w[2])))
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
            "cable_low", "cable_high" -> cables(out, gl, gr, high = p == "cable_high", apart = false, rig)
            "crossover_low", "crossover_high" -> cables(out, gl, gr, high = p == "crossover_high", apart = true, rig)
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
            SUPPORT_BENCH -> {
                val d = flat(sub(head, pelvis))
                val a = sub(pelvis, scale(d, .16)); val h = add(head, scale(d, .06))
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
            else -> {
                val g = gr.minBy { it[1] }; val top = if (rig.benchTop != Rig().benchTop) rig.benchTop else (g[1] - .03).coerceIn(.3, .75)
                fun(f: Frame) {
                    f.box(PAD, doubleArrayOf(g[0], top - .04, g[2] - .15), .3, .08, .9)
                    f.box(FRAME, doubleArrayOf(g[0], (top - .08) / 2, g[2] - .15), .1, top - .08, .7)
                }
            }
        }

    /**
     * A cable station, pulley at shin height (low) or overhead (high): one column in front of the body
     * with a handle bar between the hands, or ([apart]) a column on each side with a handle per hand (crossover).
     */
    /**
     * Where the pulleys are: one in front of the hands ([apart] = false), or one on each side (left hand first).
     * Also used by the strain model, since the cable pulls the hands toward them.
     */
    fun pulleys(gl: List<DoubleArray>, gr: List<DoubleArray>, high: Boolean, apart: Boolean, rig: Rig = Rig()): List<DoubleArray> {
        val n = gl.size
        val py = if (high) rig.pulleyHigh else rig.pulleyLow
        return if (!apart) {
            val mids = (0 until n).map { mid(gl[it], gr[it]) }
            val z = if (high) mids.sumOf { it[2] } / n + .3 else mids.maxOf { it[2] } + .45
            listOf(doubleArrayOf(mids.sumOf { it[0] } / n, py, z))
        } else {
            val z = (0 until n).sumOf { (gl[it][2] + gr[it][2]) / 2 } / n - .1
            val x = rig.crossWidth / 2
            listOf(doubleArrayOf(x, py, z), doubleArrayOf(-x, py, z))
        }
    }

    private fun cables(out: List<Frame>, gl: List<DoubleArray>, gr: List<DoubleArray>, high: Boolean, apart: Boolean, rig: Rig) {
        val n = out.size
        val ps = pulleys(gl, gr, high, apart, rig)
        if (!apart) {
            val mids = (0 until n).map { mid(gl[it], gr[it]) }
            val pulley = ps[0]; val x = pulley[0]; val z = pulley[2]
            out.forEachIndexed { i, f ->
                column(f, x, z + .08, pulley, doubleArrayOf(1.0, 0.0, 0.0))
                f.cylBetween(CABLE, pulley, mids[i], .006)
                val d = sub(gl[i], gr[i]); val l = norm(d)
                if (l > .1) f.cyl(STEEL, mids[i], scale(d, 1 / l), l + .08, .013)
                else f.cyl(STEEL, mids[i], doubleArrayOf(1.0, 0.0, 0.0), .16, .013)
            }
        } else {
            out.forEachIndexed { i, f ->
                for ((k, g) in listOf(0 to gl[i], 1 to gr[i])) {
                    val pulley = ps[k]
                    column(f, pulley[0] + (if (pulley[0] > 0) .08 else -.08), pulley[2], pulley, doubleArrayOf(0.0, 0.0, 1.0))
                    f.cylBetween(CABLE, pulley, g, .006)
                    f.cyl(STEEL, g, doubleArrayOf(0.0, 1.0, 0.0), .13, .014)
                }
            }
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
