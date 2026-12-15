package com.fitnesssupernova.engine

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.SetPlan

/** Warm-ups for a routine: for each muscle group its lifts work, the warm-ups that best prepare those muscles. */
object Warmups {
    /** how a warm-up is planned when added: a couple of easy sets, body weight */
    fun item(ex: Exercise) = RoutineItem(ex.id, sets = List(if (ex.unilateral) 1 else 2) { SetPlan(12, 0.0) })

    /** the muscle group an exercise works most */
    fun group(ex: Exercise): MuscleGroup? =
        ex.strain.entries.groupBy { MuscleCatalog.byId[it.key]?.group }.filterKeys { it != null }
            .maxByOrNull { (_, v) -> v.sumOf { it.value } }?.key

    /** muscle → summed share over the routine's lifts and cardio (warm-ups left out) */
    fun worked(d: AppData, items: List<RoutineItem>): Map<String, Double> {
        val out = HashMap<String, Double>()
        items.mapNotNull { d.exercise(it.exerciseId) }.filter { it.type != ExType.WARMUP }
            .forEach { ex -> ex.strain.forEach { (m, s) -> out[m] = (out[m] ?: 0.0) + s } }
        return out
    }

    /**
     * Warm-ups to put before [items]: the groups the routine works, most worked first, each with up to [perGroup]
     * of the user's warm-up exercises (the ones covering the worked muscles best), leaving out those already in it.
     */
    fun pick(d: AppData, items: List<RoutineItem>, perGroup: Int = 2): List<Exercise> {
        val worked = worked(d, items)
        val have = items.map { it.exerciseId }.toSet()
        val warm = d.exercises.filter { it.type == ExType.WARMUP && it.id !in have }
        val groups = worked.entries.groupBy { MuscleCatalog.byId[it.key]?.group }
            .mapNotNull { (g, v) -> g?.let { it to v.sumOf { e -> e.value } } }
            .filter { it.second >= 15 }.sortedByDescending { it.second }.map { it.first }
        fun cover(ex: Exercise) = ex.strain.entries.sumOf { (m, s) -> s * (worked[m] ?: 0.0) }
        return groups.flatMap { g -> warm.filter { group(it) == g }.sortedByDescending { cover(it) }.take(perGroup) }.distinct()
    }
}
