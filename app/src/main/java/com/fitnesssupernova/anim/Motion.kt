package com.fitnesssupernova.anim

import android.content.Context
import com.fitnesssupernova.data.AppJson
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.engine.Engine
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A movement baked for playback: per frame, every bone as 3 rows of a 3×4 matrix (rest → posed),
 * and every muscle's bulge (catalogue order, left side then right). Playing it costs no posing work.
 */
class Baked(val frames: Int, val fps: Int, val rows: FloatArray, val bulge: FloatArray) {
    val nb = rows.size / (frames * 12)
    val nm = bulge.size / frames
    val seconds get() = frames / fps.toFloat()

    /** Fills [outRows] / [outBulge] for time [t] (seconds, looping), blending neighbouring frames. */
    fun sample(t: Double, outRows: FloatArray, outBulge: FloatArray) {
        val pos = ((t * fps) % frames + frames) % frames
        val f0 = floor(pos).toInt() % frames
        val f1 = (f0 + 1) % frames
        val u = (pos - floor(pos)).toFloat()
        val rs = nb * 12
        for (i in 0 until rs) outRows[i] = rows[f0 * rs + i] * (1 - u) + rows[f1 * rs + i] * u
        for (i in 0 until nm) outBulge[i] = bulge[f0 * nm + i] * (1 - u) + bulge[f1 * nm + i] * u
    }

    companion object {
        const val FPS = 20
        private const val MAGIC = 0x46534E41 // "FSNA"

        fun read(f: File): Pair<Int, Baked>? = runCatching {
            val bb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            if (bb.int != MAGIC || bb.int != 1) return null
            val key = bb.int; val nb = bb.int; val nm = bb.int; val frames = bb.int; val fps = bb.int
            val rows = FloatArray(frames * nb * 12).also { bb.asFloatBuffer().get(it) }
            bb.position(bb.position() + rows.size * 4)
            val bulge = FloatArray(frames * nm).also { bb.asFloatBuffer().get(it) }
            key to Baked(frames, fps, rows, bulge)
        }.getOrNull()

        fun write(f: File, key: Int, b: Baked) {
            val bb = ByteBuffer.allocate(28 + (b.rows.size + b.bulge.size) * 4).order(ByteOrder.LITTLE_ENDIAN)
            bb.putInt(MAGIC).putInt(1).putInt(key).putInt(b.nb).putInt(b.nm).putInt(b.frames).putInt(b.fps)
            b.rows.forEach { bb.putFloat(it) }
            b.bulge.forEach { bb.putFloat(it) }
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            tmp.writeBytes(bb.array())
            tmp.renameTo(f)
        }
    }
}

/** Turns a movement into frames, using the posing code once. */
object Baker {
    /** The pose at loop phase [ph] (0..1): keyframes in a loop, cosine-eased between neighbours. */
    fun poseAt(m: Movement, ph: Double): PoseDef {
        val n = m.keys.size
        if (n == 0) return emptyMap()
        if (n == 1) return m.keys[0]
        val seg = ph * n
        val i = floor(seg).toInt() % n
        val e = (.5 - .5 * cos(PI * (seg - floor(seg)))).toFloat()
        val a = m.keys[i]; val b = m.keys[(i + 1) % n]
        return (a.keys + b.keys).associateWith { k ->
            val ja = a[k] ?: emptyMap(); val jb = b[k] ?: emptyMap()
            (ja.keys + jb.keys).associateWith { ax -> (ja[ax] ?: 0f) * (1 - e) + (jb[ax] ?: 0f) * e }
        }
    }

    /** Working muscles bulge more: main muscles as in the reference, helpers half as much. */
    fun effort(ex: Exercise): Map<String, Double> {
        val main = Engine.mainMuscles(ex)
        return Engine.involvedMuscles(ex).associateWith { if (it in main) .35 else .175 }
    }

    fun bake(m: Movement, act: Map<String, Double>): Baked {
        val frames = if (m.keys.size <= 1) 1 else (m.seconds * Baked.FPS).roundToInt().coerceAtLeast(2)
        val nb = Poser.NB; val nm = Poser.NK * 2
        val rows = FloatArray(frames * nb * 12)
        val bulge = FloatArray(frames * nm)
        for (f in 0 until frames) {
            val posed = Poser.pose(poseAt(m, f.toDouble() / frames))
            posed.matrices.forEachIndexed { b, mx ->
                val o = (f * nb + b) * 12
                for (r in 0 until 3) for (c in 0 until 4) rows[o + r * 4 + c] = mx[c * 4 + r].toFloat()
            }
            Poser.bulge(posed.angles, act).copyInto(bulge, f * nm)
        }
        return Baked(frames, Baked.FPS, rows, bulge)
    }

    /** One still frame, for the movement editor's live preview. */
    fun still(def: PoseDef, act: Map<String, Double> = emptyMap()) = bake(Movement(listOf(def)), act)
}

/**
 * Baked movements are saved next to the data (files/anim/<exercise id>.bin) and only re-baked when
 * the movement or the exercise's muscles change.
 */
object MotionStore {
    private val cache = HashMap<String, Pair<Int, Baked>>()

    private fun key(ex: Exercise, m: Movement) =
        (AppJson.encodeToString(Movement.serializer(), m) + Baker.effort(ex).toSortedMap().toString() + Skeleton.bones.size).hashCode()

    private fun file(ctx: Context, id: String) = File(File(ctx.filesDir, "anim"), id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".bin")

    /** The baked movement of an exercise (null if it has none). Bakes and saves it when missing or stale. Call off the main thread. */
    fun get(ctx: Context, ex: Exercise): Baked? {
        val m = ex.movement ?: return null
        if (m.keys.isEmpty()) return null
        val k = key(ex, m)
        synchronized(cache) { cache[ex.id]?.takeIf { it.first == k }?.let { return it.second } }
        val f = file(ctx, ex.id)
        val stored = Baked.read(f)?.takeIf { it.first == k }?.second
        val baked = stored ?: Baker.bake(m, Baker.effort(ex)).also { Baked.write(f, k, it) }
        synchronized(cache) { cache[ex.id] = k to baked }
        return baked
    }

    fun delete(ctx: Context, id: String) {
        synchronized(cache) { cache.remove(id) }
        file(ctx, id).delete()
    }
}
