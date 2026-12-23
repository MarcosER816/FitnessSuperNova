package com.fitnesssupernova.anim

import android.content.Context
import com.fitnesssupernova.data.AppJson
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.SUPPORT_DIP
import com.fitnesssupernova.data.SUPPORT_FEET
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_KNEES
import com.fitnesssupernova.data.SUPPORT_SEAT
import com.fitnesssupernova.data.SUPPORT_UPPER_BACK
import com.fitnesssupernova.engine.Engine
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A movement baked for playback: per frame, every bone as 3 rows of a 3×4 matrix (rest → posed),
 * every muscle's bulge (catalogue order, left side then right) and every piece of equipment's 3×4 rows.
 * [view] = centre x, y, z, radius and best camera yaw, so the camera can frame the whole movement.
 * Playing it costs no posing work.
 */
class Baked(
    val frames: Int, val fps: Int, val rows: FloatArray, val bulge: FloatArray,
    val pieces: List<Props.Piece> = emptyList(), val propRows: FloatArray = FloatArray(0),
    val view: FloatArray = floatArrayOf(0f, .92f, 0f, 1f, .6f),
    /** how far each hand closes around what it holds (left, right; 0 open .. 1 closed) */
    val grip: FloatArray = floatArrayOf(0f, 0f),
    /** the joint angles of every frame (x, y, z degrees per bone), as posed; the avatar takes these */
    val angles: FloatArray = FloatArray(0),
    /** what holds the body up (Movement.support) */
    val support: String = SUPPORT_FEET,
    /** where the weight is and what it resists, for the avatar's effort */
    val loads: List<LoadSpec> = emptyList(),
    /** the exercise's own muscles: how hard each works through the rep (0..1 per frame) */
    val work: Map<String, FloatArray> = emptyMap(),
    /** the equipment props of the movement (Movement.props) */
    val props: List<String> = emptyList(),
) {
    /** a share of the weight: held at [at] (a body point, see [Props.Piece.att]), pulled toward [pulley] or against [dir] */
    class LoadSpec(val at: String, val share: Float, val pulley: FloatArray?, val dir: FloatArray?)

    val nb = rows.size / (frames * 12)
    val nm = bulge.size / frames
    val seconds get() = frames / fps.toFloat()

    /** Fills [outRows] / [outBulge] / [outProps] for time [t] (seconds, looping), blending neighbouring frames. */
    fun sample(t: Double, outRows: FloatArray, outBulge: FloatArray, outProps: FloatArray? = null) {
        val pos = ((t * fps) % frames + frames) % frames
        val f0 = floor(pos).toInt() % frames
        val f1 = (f0 + 1) % frames
        val u = (pos - floor(pos)).toFloat()
        fun lerp(src: FloatArray, n: Int, out: FloatArray) { for (i in 0 until n) out[i] = src[f0 * n + i] * (1 - u) + src[f1 * n + i] * u }
        lerp(rows, nb * 12, outRows)
        lerp(bulge, nm, outBulge)
        if (outProps != null && pieces.isNotEmpty()) lerp(propRows, pieces.size * 12, outProps)
    }

    companion object {
        const val FPS = 20
        private const val MAGIC = 0x46534E41 // "FSNA"
        private const val VERSION = 4

        /** null when missing, unreadable or of an older format (it is then baked again) */
        fun read(f: File): Pair<Int, Baked>? = runCatching {
            val bb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            if (bb.int != MAGIC || bb.int != VERSION) return null
            val key = bb.int; val nb = bb.int; val nm = bb.int; val frames = bb.int; val fps = bb.int; val np = bb.int
            val view = FloatArray(5) { bb.float }
            val grip = FloatArray(2) { bb.float }
            fun str(): String { val b = ByteArray(bb.int); bb.get(b); return String(b, Charsets.UTF_8) }
            val pieces = List(np) { Props.Piece(bb.int, bb.int, str(), bb.int != 0) }
            fun floats(n: Int) = FloatArray(n) { bb.float }
            val rows = floats(frames * nb * 12)
            val bulge = floats(frames * nm)
            val props = floats(frames * np * 12)
            val angles = floats(frames * nb * 3)
            val support = str()
            val loads = List(bb.int) {
                val at = str(); val share = bb.float
                val pulley = if (bb.int != 0) floats(3) else null
                val dir = if (bb.int != 0) floats(3) else null
                LoadSpec(at, share, pulley, dir)
            }
            val work = (0 until bb.int).associate { str() to floats(frames) }
            val propList = List(bb.int) { str() }
            key to Baked(frames, fps, rows, bulge, pieces, props, view, grip, angles, support, loads, work, propList)
        }.getOrNull()

        fun write(f: File, key: Int, b: Baked) {
            fun sz(t: String) = 4 + t.toByteArray(Charsets.UTF_8).size
            val n = 8 * 4 + 5 * 4 + 2 * 4 + b.pieces.sumOf { 12 + sz(it.att) } + (b.rows.size + b.bulge.size + b.propRows.size + b.angles.size) * 4 +
                sz(b.support) + 4 + b.loads.sumOf { sz(it.at) + 12 + (if (it.pulley != null) 12 else 0) + (if (it.dir != null) 12 else 0) } +
                4 + b.work.entries.sumOf { sz(it.key) + it.value.size * 4 } + 4 + b.props.sumOf { sz(it) }
            val bb = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
            fun str(t: String) { val a = t.toByteArray(Charsets.UTF_8); bb.putInt(a.size).put(a) }
            bb.putInt(MAGIC).putInt(VERSION).putInt(key).putInt(b.nb).putInt(b.nm).putInt(b.frames).putInt(b.fps).putInt(b.pieces.size)
            b.view.forEach { bb.putFloat(it) }
            b.grip.forEach { bb.putFloat(it) }
            b.pieces.forEach { bb.putInt(it.shape).putInt(it.color); str(it.att); bb.putInt(if (it.dumbbell) 1 else 0) }
            b.rows.forEach { bb.putFloat(it) }
            b.bulge.forEach { bb.putFloat(it) }
            b.propRows.forEach { bb.putFloat(it) }
            require(b.angles.size == b.frames * b.nb * 3) { "angles" }
            b.angles.forEach { bb.putFloat(it) }
            str(b.support)
            bb.putInt(b.loads.size)
            for (l in b.loads) {
                str(l.at); bb.putFloat(l.share)
                bb.putInt(if (l.pulley != null) 1 else 0); l.pulley?.forEach { bb.putFloat(it) }
                bb.putInt(if (l.dir != null) 1 else 0); l.dir?.forEach { bb.putFloat(it) }
            }
            bb.putInt(b.work.size)
            for ((k, v) in b.work) { str(k); v.forEach { bb.putFloat(it) } }
            bb.putInt(b.props.size)
            b.props.forEach { str(it) }
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            tmp.writeBytes(bb.array())
            tmp.renameTo(f)
        }
    }
}

/** Turns a movement into frames, using the posing code once. */
object Baker {
    /**
     * The pose at time [t] seconds into the loop: each pose is held for its hold time, then eases
     * into the next one over its move time (slow at both ends, like a controlled rep).
     */
    fun poseAt(m: Movement, t: Double): PoseDef {
        val n = m.keys.size
        if (n == 0) return emptyMap()
        if (n == 1) return m.keys[0]
        val total = m.loopSeconds.toDouble()
        var x = ((t % total) + total) % total
        for (i in 0 until n) {
            val h = m.holdTime(i).toDouble(); val d = m.moveTime(i).toDouble().coerceAtLeast(1e-3)
            if (x < h) return m.keys[i]
            x -= h
            if (x < d || i == n - 1) return blend(m.keys[i], m.keys[(i + 1) % n], (.5 - .5 * cos(PI * (x / d).coerceIn(0.0, 1.0))).toFloat())
            x -= d
        }
        return m.keys[0]
    }

    private fun blend(a: PoseDef, b: PoseDef, e: Float): PoseDef = (a.keys + b.keys).associateWith { k ->
        val ja = a[k] ?: emptyMap(); val jb = b[k] ?: emptyMap()
        (ja.keys + jb.keys).associateWith { ax -> (ja[ax] ?: 0f) * (1 - e) + (jb[ax] ?: 0f) * e }
    }

    /** Working muscles bulge more: main muscles as in the reference, helpers half as much. */
    fun effort(ex: Exercise): Map<String, Double> {
        val main = Engine.mainMuscles(ex)
        return Engine.involvedMuscles(ex).associateWith { if (it in main) .35 else .175 }
    }

    fun frameCount(m: Movement) = if (m.keys.size <= 1) 1 else (m.loopSeconds * Baked.FPS).roundToInt().coerceAtLeast(2)

    /** A movement posed and placed in the room, frame by frame (shared by baking and the strain model). */
    class Frames(
        val dt: Double, val placed: List<Array<DoubleArray>>, val lengths: List<DoubleArray>, val barY: Double,
        val defs: List<PoseDef>, val angles: List<Array<Angles>>,
    )

    /** Poses given joint angles and puts the body in the room the way [frames] does (for one frame). */
    fun stage(m: Movement, def: PoseDef, angles: Array<Angles>, barY: Double, rig: Rig = Rig()): Array<DoubleArray> {
        return Stage.place(settle(m, def, Poser.solve(angles), angles, rig), m.support, barY, rig)
    }

    /** standing: balance with flat feet; kneeling: shins on the floor; upper back on a bench: feet flat; otherwise tilt as a whole */
    private fun settle(m: Movement, def: PoseDef, ms: Array<DoubleArray>, angles: Array<Angles>, rig: Rig) = when {
        // leaning on an arm rest: the pad holds the upper arms still, so no balancing shift between frames
        m.support == SUPPORT_FEET && def["body"] == null && "arm_rest" in m.props -> Stage.flatFeet(ms, angles)
        m.support == SUPPORT_FEET && def["body"] == null -> Stage.flatFeet(Stage.balance(ms), angles)
        m.support == SUPPORT_KNEES && def["body"] == null -> Stage.kneel(ms)
        m.support == SUPPORT_UPPER_BACK -> Stage.flatFeet(Stage.upperBack(ms, rig), angles)
        m.support == SUPPORT_FLOOR -> Stage.settle(Stage.tilt(ms, def))
        else -> Stage.tilt(ms, def)
    }

    /** the frame where pose [k] is reached (frame 0 is pose 1) */
    fun poseFrame(m: Movement, frames: Int, k: Int): Int {
        if (k <= 0 || m.keys.size < 2) return 0
        val t = (0 until k.coerceAtMost(m.keys.size - 1)).sumOf { (m.holdTime(it) + m.moveTime(it)).toDouble() }
        return (t / (m.loopSeconds / frames)).roundToInt().coerceIn(0, frames - 1)
    }

    fun frames(m: Movement, rig: Rig = Rig()): Frames {
        val frames = frameCount(m)
        val dt = m.loopSeconds.toDouble() / frames
        // 1. pose every frame; standing: keep balance with flat feet, otherwise tilt as a whole
        val defs = List(frames) { poseAt(m, it * dt) }
        val posed = defs.map { Poser.pose(it) }
        val tilted = posed.indices.map { settle(m, defs[it], posed[it].matrices, posed[it].angles, rig) }
        // 2. rest it on its support (hanging or dips: one bar height that keeps the feet up all the way)
        val barY = when (m.support) {
            SUPPORT_HANG -> Stage.barHeight(tilted, rig.barMin)
            SUPPORT_DIP -> Stage.barHeight(tilted, Stage.DIP_MIN)
            else -> rig.barMin
        }
        // on a bike the saddle is as high as the pedalling feet need
        val seatRig = if (m.support == SUPPORT_SEAT && "bike" in m.props) rig.copy(seatTop = Stage.saddleHeight(tilted, rig.seatTop)) else rig
        val placed = tilted.map { Stage.place(it, m.support, barY, seatRig) }
        return Frames(dt, placed, posed.map { Poser.lengths(it.angles) }, barY, defs, posed.map { it.angles })
    }

    fun bake(m: Movement, act: Map<String, Double>, rig: Rig = Rig()): Baked {
        val fr = frames(m, rig)
        val frames = fr.placed.size
        val nb = Poser.NB; val nk = Poser.NK; val nm = nk * 2
        val placed = fr.placed; val len = fr.lengths; val barY = fr.barY
        // 3. muscles: shape from the joint angles; the working muscles' effort follows the rep,
        //    strongest where each one is shortest (fully contracted), easing off where it is stretched
        val actK = DoubleArray(nm) { k -> act[MuscleCatalog.muscles[k % nk].id] ?: 0.0 }
        val lo = DoubleArray(nm) { k -> len.minOf { it[k] } }
        val hi = DoubleArray(nm) { k -> len.maxOf { it[k] } }
        val rows = FloatArray(frames * nb * 12)
        val bulge = FloatArray(frames * nm)
        for (f in 0 until frames) {
            placed[f].forEachIndexed { b, mx ->
                val o = (f * nb + b) * 12
                for (r in 0 until 3) for (c in 0 until 4) rows[o + r * 4 + c] = mx[c * 4 + r].toFloat()
            }
            for (k in 0 until nm) {
                val range = hi[k] - lo[k]
                val phase = if (range > .08) (len[f][k] - lo[k]) / range else .5
                bulge[f * nm + k] = Poser.squash(len[f][k] + actK[k] * (.35 + 1.3 * phase))
            }
        }
        val props = Props.build(m, placed, barY, rig)
        val angles = FloatArray(frames * nb * 3)
        for (f in 0 until frames) fr.angles[f].forEachIndexed { b, a -> val o = (f * nb + b) * 3; angles[o] = a.x.toFloat(); angles[o + 1] = a.y.toFloat(); angles[o + 2] = a.z.toFloat() }
        val loads = if (m.props.none { it in Props.loadProps }) emptyList() else Props.loads(m, placed, rig).map {
            Baked.LoadSpec(it.code, it.share.toFloat(), it.pulley?.let { p -> FloatArray(3) { k -> p[k].toFloat() } },
                if (it.pulley == null) FloatArray(3) { k -> it.dir[k].toFloat() } else null)
        }
        // the exercise's own muscles work hardest where they are shortest (as the bulge above): main ones up to 0.85, helpers half
        val work = act.filterValues { it > 0 }.mapValues { (id, a) ->
            val k = MuscleCatalog.muscles.indexOfFirst { it.id == id }
            FloatArray(frames) { f ->
                if (k < 0) return@FloatArray (a / .35 * .5).toFloat()
                val ph = listOf(k, k + nk).maxOf { q -> val r = hi[q] - lo[q]; if (r > .08) (len[f][q] - lo[q]) / r else .5 }
                (a / .35 * .85 * (.35 + 1.3 * ph) / 1.65).toFloat().coerceIn(0f, 1f)
            }
        }
        return Baked(frames, Baked.FPS, rows, bulge, props.pieces, props.rows, view(m, placed, props), Props.grip(m),
            angles, m.support, loads, work, m.props)
    }

    /** centre and radius around the whole movement (body and equipment), and the camera yaw */
    private fun view(m: Movement, frames: List<Array<DoubleArray>>, props: Props.Built): FloatArray {
        val lo = DoubleArray(3) { 1e9 }; val hi = DoubleArray(3) { -1e9 }
        fun take(p: DoubleArray, r: Double) { for (i in 0 until 3) { lo[i] = minOf(lo[i], p[i] - r); hi[i] = maxOf(hi[i], p[i] + r) } }
        for (ms in frames) for (p in Stage.points) take(Stage.pt(ms, p), p.r)
        // equipment: centres of the pieces near the body (long bars and columns would zoom out too far)
        val np = props.pieces.size
        for (f in frames.indices) for (i in 0 until np) {
            val o = (f * np + i) * 12
            take(doubleArrayOf(props.rows[o + 3].toDouble(), props.rows[o + 7].toDouble(), props.rows[o + 11].toDouble()), .05)
        }
        val c = DoubleArray(3) { (lo[it] + hi[it]) / 2 }
        val r = sqrt((0 until 3).sumOf { ((hi[it] - lo[it]) / 2).let { d -> d * d } })
        return floatArrayOf(c[0].toFloat(), c[1].toFloat(), c[2].toFloat(), r.toFloat(), m.viewYaw ?: .6f)
    }

    /** One still frame, for the movement editor's live preview (the editor keeps the movement's support and equipment). */
    fun still(def: PoseDef, act: Map<String, Double> = emptyMap(), m: Movement = Movement(), rig: Rig = Rig()) =
        bake(m.copy(keys = listOf(def), holds = emptyList(), moves = emptyList()), act, rig)
}

/**
 * Baked movements are saved next to the data (files/anim/<exercise id>.bin) and only re-baked when
 * the movement or the exercise's muscles change.
 */
object MotionStore {
    private val cache = HashMap<String, Pair<Int, Baked>>()

    private fun key(ex: Exercise, m: Movement, rig: Rig) =
        (AppJson.encodeToString(Movement.serializer(), m.copy(preset = null, gear = emptyMap())) + Baker.effort(ex).toSortedMap().toString() +
            Skeleton.bones.size + rig.geometry.toString()).hashCode()

    private fun file(ctx: Context, id: String) = File(File(ctx.filesDir, "anim"), id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".bin")

    /**
     * The baked movement of an exercise (null if it has none), with the user's equipment ([rig]).
     * Bakes and saves it when missing or stale. Call off the main thread.
     */
    fun get(ctx: Context, ex: Exercise, rig: Rig = Rig()): Baked? {
        val m = ex.movement ?: return null
        if (m.keys.isEmpty()) return null
        val k = key(ex, m, rig)
        synchronized(cache) { cache[ex.id]?.takeIf { it.first == k }?.let { return it.second } }
        val f = file(ctx, ex.id)
        val stored = Baked.read(f)?.takeIf { it.first == k }?.second
        val baked = stored ?: Baker.bake(m, Baker.effort(ex), rig).also { Baked.write(f, k, it) }
        synchronized(cache) { cache[ex.id] = k to baked }
        return baked
    }

    fun delete(ctx: Context, id: String) {
        synchronized(cache) { cache.remove(id) }
        file(ctx, id).delete()
    }
}
