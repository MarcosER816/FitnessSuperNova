package com.fitnesssupernova.camera

import com.fitnesssupernova.data.Movement
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.sqrt

/** A joint angle the camera can measure: the angle at landmark [b] between [a] and [c], of the app's joint [joint]. */
enum class JointAngle(val a: Int, val b: Int, val c: Int, val joint: String, val label: String) {
    ELBOW_L(11, 13, 15, "elbow", "left elbow"), ELBOW_R(12, 14, 16, "elbow", "right elbow"),
    SHOULDER_L(13, 11, 23, "shoulder", "left shoulder"), SHOULDER_R(14, 12, 24, "shoulder", "right shoulder"),
    HIP_L(11, 23, 25, "hip", "left hip"), HIP_R(12, 24, 26, "hip", "right hip"),
    KNEE_L(23, 25, 27, "knee", "left knee"), KNEE_R(24, 26, 28, "knee", "right knee");

    /** the angle now in degrees (0–180), from the landmarks in metres, so it is the same whichever way the person faces; null if unsure */
    fun of(frame: PoseFrame): Double? {
        if (frame.world.size <= maxOf(a, b, c) || !(frame.shown.getOrElse(a) { false } && frame.shown.getOrElse(b) { false } && frame.shown.getOrElse(c) { false })) return null
        val p = frame.world[a]; val q = frame.world[b]; val r = frame.world[c]
        val ux = p.x - q.x; val uy = p.y - q.y; val uz = p.z - q.z
        val vx = r.x - q.x; val vy = r.y - q.y; val vz = r.z - q.z
        val n = sqrt((ux * ux + uy * uy + uz * uz) * (vx * vx + vy * vy + vz * vz))
        if (n < 1e-6) return null
        return Math.toDegrees(acos(((ux * vx + uy * vy + uz * vz) / n).coerceIn(-1f, 1f).toDouble()))
    }
}

/**
 * Counts repetitions from the camera's joint angles.
 *
 * Each watched angle is smoothed and kept for the last few seconds; the one that moves the most is followed. Its range
 * over that time sets where the start and the far end of the rep are: a rep is counted when the angle has gone from
 * the start side to the far side and back (above 70 % and below 30 % of the range, so jitter in between counts
 * nothing). Which side is the start comes from the exercise's movement (its first pose), or else from the side the
 * person was on first. Too small a motion (under [MIN_RANGE] degrees) or a rep faster than [MIN_REP_S] counts nothing.
 */
class RepCounter(
    private val watch: Set<JointAngle> = JointAngle.entries.toSet(),
    /** per app joint ("elbow", "knee"…): true when the rep starts with the camera's angle large (a straight elbow) */
    private val startHigh: Map<String, Boolean> = emptyMap(),
) {
    var reps = 0
        private set
    /** the angle followed now, or null before anything moves enough */
    var active: JointAngle? = null
        private set
    /** where in the rep the person is: 0 at the start, 1 at the far end; null when not moving */
    var position: Float? = null
        private set

    private class Track { var ema = Double.NaN; val hist = ArrayDeque<DoubleArray>() /* (t, angle) */ }
    private val tracks = watch.associateWith { Track() }
    private var state = 0 // 0: not placed yet, 1: at the start side, 2: has reached the far side
    private var startIsHigh: Boolean? = null
    private var lastRepAt = -1e9

    fun reset() {
        reps = 0; active = null; position = null; state = 0; startIsHigh = null; lastRepAt = -1e9
        tracks.values.forEach { it.ema = Double.NaN; it.hist.clear() }
    }

    /** one camera image at [t] seconds; true when it completes a rep */
    fun update(t: Double, frame: PoseFrame?): Boolean = update(t, watch.associateWith { a -> frame?.let { a.of(it) } })

    fun update(t: Double, angles: Map<JointAngle, Double?>): Boolean {
        for ((a, tr) in tracks) {
            val v = angles[a]
            if (tr.hist.isNotEmpty() && t - tr.hist.last()[0] > GAP_S) { tr.hist.clear(); tr.ema = Double.NaN }
            if (v == null) continue
            tr.ema = if (tr.ema.isNaN()) v else tr.ema + SMOOTH * (v - tr.ema)
            tr.hist.addLast(doubleArrayOf(t, tr.ema))
            while (t - tr.hist.first()[0] > WINDOW_S) tr.hist.removeFirst()
        }
        fun range(a: JointAngle): Double = tracks.getValue(a).hist.let { h -> if (h.size < 3) 0.0 else h.maxOf { it[1] } - h.minOf { it[1] } }
        val best = watch.maxByOrNull { range(it) }
        val cur = active
        val lost = cur != null && tracks.getValue(cur).hist.isEmpty()
        // the followed joint went out of sight, or another moves clearly more (not in the middle of a rep, unless it is the
        // same joint on the other side, which keeps the place in the rep)
        val better = best != null && cur != null && best != cur && range(best) > SWITCH * range(cur) && (state != 2 || best.joint == cur.joint)
        if (best != null && range(best) >= MIN_RANGE * (if (lost && best.joint == cur?.joint) .6 else 1.0) && (cur == null || lost || better)) {
            // another joint moves clearly more: follow it (the other side of the same joint keeps the place in the rep)
            if (cur == null || cur.joint != best.joint) { state = 0; startIsHigh = null }
            active = best
        }
        val a = active ?: return false
        val h = tracks.getValue(a).hist
        if (h.isEmpty()) { position = null; return false }
        val lo = h.minOf { it[1] }; val hi = h.maxOf { it[1] }
        if (hi - lo < MIN_RANGE * .6) { position = null; return false }
        fun norm(v: Double) = (v - lo) / (hi - lo)
        val n = norm(h.last()[1])
        if (startIsHigh == null) startIsHigh = startHigh[a.joint]
            ?: h.firstOrNull { norm(it[1]) > HIGH || norm(it[1]) < LOW }?.let { norm(it[1]) > HIGH } ?: return false
        val up = startIsHigh!!
        fun atStart(x: Double) = if (up) x > HIGH else x < LOW
        fun atFar(x: Double) = if (up) x < LOW else x > HIGH
        position = (if (up) 1 - n else n).toFloat().coerceIn(0f, 1f)
        when (state) {
            // placed by what came before: at the far side now, having been at the start a moment ago, is a rep under way
            0 -> if (atStart(n)) state = 1 else if (atFar(n) && h.any { atStart(norm(it[1])) }) state = 2
            1 -> if (atFar(n)) state = 2
            2 -> if (atStart(n) && t - lastRepAt >= MIN_REP_S) { reps++; lastRepAt = t; state = 1; return true }
        }
        return false
    }

    companion object {
        const val MIN_RANGE = 30.0
        const val MIN_REP_S = 0.5
        const val WINDOW_S = 6.0
        const val GAP_S = 1.5
        const val SMOOTH = 0.45
        const val SWITCH = 1.5
        const val HIGH = 0.7
        const val LOW = 0.3

        /**
         * What to watch for a movement: the joints its poses move by more than 20° (both sides), and for each which end
         * its first pose is at. Without a movement, or if it moves none of them, every joint is watched.
         */
        fun forMovement(m: Movement?): RepCounter {
            val keys = m?.keys ?: return RepCounter()
            if (keys.size < 2) return RepCounter()
            val joints = listOf("elbow", "shoulder", "hip", "knee")
            fun axes(k: Map<String, Map<String, Float>>, j: String) = (k[j] ?: k[j + "L"] ?: k[j + "R"] ?: emptyMap())
            // the camera's angle from the app's: elbow, hip and knee bend from straight (180°), the shoulder opens from the trunk (0°)
            fun cam(k: Map<String, Map<String, Float>>, j: String): Double {
                val x = (axes(k, j)["x"] ?: 0f).toDouble(); val z = (axes(k, j)["z"] ?: 0f).toDouble()
                return if (j == "shoulder") hypot(x, z) else 180 - x
            }
            val moved = joints.associateWith { j -> keys.maxOf { abs(cam(it, j) - cam(keys[0], j)) } }.filterValues { it > 20 }
            if (moved.isEmpty()) return RepCounter()
            val watch = JointAngle.entries.filter { it.joint in moved }.toSet()
            val far = moved.keys.associateWith { j -> keys.maxBy { abs(cam(it, j) - cam(keys[0], j)) } }
            return RepCounter(watch, moved.keys.associateWith { j -> cam(keys[0], j) > cam(far.getValue(j), j) })
        }
    }
}
