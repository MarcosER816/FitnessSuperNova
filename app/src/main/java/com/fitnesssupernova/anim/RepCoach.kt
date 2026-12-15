package com.fitnesssupernova.anim

import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.engine.Engine
import kotlin.math.floor

/**
 * Following a movement while doing it: which rep it is and what the body does right now
 * (lifting, lowering or holding), from the movement's poses and tempo.
 */
object RepCoach {
    enum class Kind(val label: String, val arrow: String) { LIFT("Lift", "▲"), LOWER("Lower", "▼"), HOLD("Hold", "■"), MOVE("Move", "●") }

    /** one part of a rep: a pause at a pose or the move to the next one, [start]..[end] seconds into the rep */
    class Segment(val kind: Kind, val start: Double, val end: Double)

    class Plan(val loop: Double, val segments: List<Segment>) {
        /** [reps] done so far, the segment going on and how far into it (0..1), [t] seconds after the start */
        fun at(t: Double): Now {
            val rep = floor(t / loop).toInt()
            val x = t - rep * loop
            val s = segments.firstOrNull { x < it.end } ?: segments.last()
            val f = if (s.end > s.start) ((x - s.start) / (s.end - s.start)).coerceIn(0.0, 1.0) else 1.0
            return Now(rep, s, f, x / loop)
        }
    }

    class Now(val reps: Int, val segment: Segment, val fraction: Double, val repFraction: Double)

    /**
     * The segments of one rep, scaled to [loop] seconds (the baked loop). A move is a lift when the exercise's main
     * muscles get shorter during it (they contract against the load), a lower when they get longer.
     */
    fun plan(m: Movement, ex: Exercise, loop: Double = m.loopSeconds.toDouble()): Plan {
        val n = m.keys.size
        if (n <= 1 || ex.type == ExType.CARDIO) return Plan(loop.coerceAtLeast(.5), listOf(Segment(if (n <= 1) Kind.HOLD else Kind.MOVE, 0.0, loop.coerceAtLeast(.5))))
        val main = Engine.mainMuscles(ex).ifEmpty { Engine.involvedMuscles(ex) }
        val idx = MuscleCatalog.muscles.indices.filter { MuscleCatalog.muscles[it].id in main }
        val nk = MuscleCatalog.muscles.size
        val len = m.keys.map { k -> Poser.lengths(Poser.pose(k).angles) }
        fun total(i: Int) = idx.sumOf { len[i][it] + len[i][it + nk] }
        val k = loop / m.loopSeconds.toDouble().coerceAtLeast(1e-3)
        val out = ArrayList<Segment>()
        var t = 0.0
        for (i in 0 until n) {
            val h = m.holdTime(i) * k
            if (h > 0.05) { out += Segment(Kind.HOLD, t, t + h); t += h }
            val d = m.moveTime(i) * k
            val change = total((i + 1) % n) - total(i)
            val kind = when {
                // a stretch eases into the hold and back: no lifting or lowering against a load
                ex.type == ExType.STRETCH || idx.isEmpty() || kotlin.math.abs(change) < 1e-3 -> Kind.MOVE
                change > 0 -> Kind.LIFT // the length model grows as a muscle contracts
                else -> Kind.LOWER
            }
            out += Segment(kind, t, t + d); t += d
        }
        return Plan(loop, out)
    }

    /** a ready-made movement for an exercise that has none of its own: by its name, else by its main muscle */
    fun guess(ex: Exercise): String? {
        val n = ex.name.lowercase()
        val byName = listOf(
            listOf("leg curl", "hamstring curl") to "Leg curl", listOf("cable curl") to "Cable curl",
            listOf("curl") to "Biceps curl", listOf("bench", "chest press", "floor press") to "Bench press",
            listOf("push-up", "push up", "pushup", "dip") to "Push-up", listOf("plank") to "Plank",
            listOf("overhead", "shoulder press", "military", "arnold") to "Shoulder press",
            listOf("lateral", "side raise") to "Lateral raise", listOf("deadlift", "rdl", "romanian", "good morning", "hinge") to "Deadlift",
            listOf("lunge", "split squat", "step-up", "step up") to "Lunge", listOf("squat", "leg press") to "Squat",
            listOf("pull-up", "pull up", "pullup", "chin") to "Pull-up", listOf("pulldown", "pull-down") to "Lat pulldown",
            listOf("seated row", "cable row") to "Seated cable row", listOf("one-arm row", "single arm row", "one arm row") to "One-arm row",
            listOf("row") to "Bent-over row", listOf("pushdown", "triceps", "tricep", "skull") to "Triceps pushdown",
            listOf("face pull") to "Face pull", listOf("fly", "flye", "crossover") to "Cable crossover",
            listOf("cable crunch") to "Cable crunch", listOf("crunch", "sit-up", "situp", "sit up") to "Crunch",
            listOf("calf") to "Calf raise", listOf("walk", "hike") to "Walk", listOf("run", "jog", "treadmill", "sprint") to "Run",
            listOf("bike", "cycl", "spin") to "Cycling",
        ).firstOrNull { (words, _) -> words.any { w -> Regex("(^|[^a-z])" + Regex.escape(w)).containsMatchIn(n) } }?.second
        if (byName != null) return byName.takeIf { it in Presets.all }
        if (ex.type == ExType.CARDIO) return "Run"
        val top = ex.strain.maxByOrNull { it.value }?.key ?: return null
        return when (top) {
            "pecs", "pecc", "pmin" -> "Bench press"
            "dela", "trapu" -> "Shoulder press"
            "dell", "supra" -> "Lateral raise"
            "delp", "infra", "termin" -> "Face pull"
            "bic", "brach", "brad" -> "Biceps curl"
            "trilong", "trilat", "trimed", "anc" -> "Triceps pushdown"
            "lat", "termaj" -> "Lat pulldown"
            "trapm", "trapl", "rhomb" -> "Bent-over row"
            "rf", "vl", "vm", "vi" -> "Squat"
            "gmax", "bf", "st", "sm", "erec", "addm" -> "Deadlift"
            "gasm", "gasl", "sol" -> "Calf raise"
            "rect", "eobl", "iobl" -> "Crunch"
            else -> null
        }?.takeIf { it in Presets.all }
    }

    /** the exercise as it is shown while doing it: its own movement, or a guessed example (null: nothing fits) */
    fun shown(ex: Exercise): Pair<Exercise, String?>? {
        if (ex.movement != null && ex.movement.keys.isNotEmpty()) return ex to null
        val name = guess(ex) ?: return null
        return ex.copy(movement = Presets.all.getValue(name)) to name
    }
}
