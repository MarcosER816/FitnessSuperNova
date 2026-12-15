package com.fitnesssupernova.engine

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.SetPlan
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.util.fmtDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class SetAdvice(
    val index: Int,
    val planReps: Int,
    val planWeight: Double,
    val reps: Int,
    val weight: Double,
    val reason: String,
)

data class ItemAdvice(
    val itemIndex: Int,
    val item: RoutineItem,
    val exercise: Exercise,
    val sets: List<SetAdvice>,
    val minutes: Double,
    val intensity: Double,
    val kmh: Double?,
    val reason: String,
    val notes: List<String>,
    val factor: Double,
) {
    val changed: Boolean
        get() = sets.any { it.reps != it.planReps || it.weight != it.planWeight } ||
            minutes != item.minutes || intensity != item.intensity || kmh != item.kmh

    fun applied(): RoutineItem = if (exercise.type == ExType.CARDIO) item.copy(minutes = minutes, intensity = intensity, kmh = kmh)
    else item.copy(sets = sets.map { SetPlan(it.reps, it.weight) })
}

/**
 * Double progression with safety caps.
 * - Hit the target reps last time → add load (2.5 %, at least one weight step; 5 % if under-trained).
 * - Within 15 % of the target → repeat.
 * - Further off → drop 5 %.
 * Then the most restrictive cap applies: injury, overload rest, incomplete recovery,
 * weekly volume above the limit, post-overload recovery, long layoff.
 */
object Advice {
    fun roundTo(w: Double, step: Double, mode: Int = 0): Double {
        if (step <= 0) return w
        val q = w / step
        val r = when {
            mode > 0 -> ceil(q - 1e-9)
            mode < 0 -> floor(q + 1e-9)
            else -> Math.round(q).toDouble()
        }
        return max(0.0, r * step)
    }

    fun advise(d: AppData, r: Routine, now: Long = System.currentTimeMillis()): List<ItemAdvice> {
        val statuses = Engine.allStatuses(d, now)
        return r.items.mapIndexedNotNull { idx, item ->
            val ex = d.exercise(item.exerciseId) ?: return@mapIndexedNotNull null
            // advice moves by the exercise's own equipment step (plates, dumbbell pairs, the stack)
            val step = d.weightStep(ex)
            val loaded = Engine.mainMuscles(ex)
            val notes = mutableListOf<String>()
            var factor = 1.0
            fun cap(f: Double, note: String) {
                notes += note
                factor = minOf(factor, f)
            }
            // injuries
            val worst = loaded.maxByOrNull { d.injury(it).ordinal }
            if (worst != null && d.injury(worst) != Severity.OK) {
                val sev = d.injury(worst)
                cap(sev.factor, "Injury (${sev.label.lowercase()}) in ${MuscleCatalog.name(worst)}: load capped at ${(sev.factor * 100).roundToInt()} %")
            }
            loaded.forEach { m ->
                val st = statuses[m] ?: return@forEach
                val name = MuscleCatalog.name(m)
                if (st.overloadRestUntil > now) cap(0.6, "$name: overload rest until ${fmtDate(st.overloadRestUntil)} — 60 %")
                else {
                    val bf = Engine.bandFactor(d.muscles[m], now)
                    if (bf < 0.999) cap(bf, "$name: recovering from overload — band at ${(bf * 100).roundToInt()} %")
                }
                if (st.recoveringUntil > now) cap(0.85, "$name: recovery incomplete until ${fmtDate(st.recoveringUntil)} — 85 %")
                if (st.weeklySets > Engine.IDEAL_SETS_HIGH) cap(0.9, "$name: ${fmt1(st.weeklySets)} weekly sets (> ${Engine.IDEAL_SETS_HIGH}) — 90 %")
            }
            val last = Engine.lastEntry(d, ex.id, now)
            if (last != null) {
                val days = ((now - last.first.end) / DAY).toInt()
                if (days > 30) cap(0.7, "Long layoff: $days days since last done — 70 %")
                else if (days > 14) cap(0.85, "Layoff: $days days since last done — 85 %")
            }
            val primary = ex.strain.maxByOrNull { it.value }?.key
            val underTrained = primary != null && statuses[primary]?.level in setOf(Level.RED, Level.YELLOW)

            if (ex.type == ExType.CARDIO) {
                val e = last?.second
                var minutes = item.minutes
                var reason = "No history yet — follow the plan"
                if (e != null) {
                    reason = if (e.minutes >= item.minutes) { minutes = (item.minutes * 1.05 * 2).roundToInt() / 2.0; "Completed last time → +5 % time" }
                    else if (e.minutes >= item.minutes * 0.85) "Close to the plan last time → repeat"
                    else { minutes = (item.minutes * 0.95 * 2).roundToInt() / 2.0; "Fell short last time → −5 % time" }
                }
                val intensity = if (factor < 1) (item.intensity * factor * 2).roundToInt() / 2.0 else item.intensity
                val kmh = item.kmh?.let { if (factor < 1) (it * factor * 10).roundToInt() / 10.0 else it }
                return@mapIndexedNotNull ItemAdvice(idx, item, ex, emptyList(), minutes, intensity, kmh, reason, notes, factor)
            }

            if (ex.type.light) {
                val why = if (ex.type == ExType.STRETCH) "Stretch: hold it relaxed, no progression" else "Warm-up: keep it easy, no progression"
                return@mapIndexedNotNull ItemAdvice(idx, item, ex, item.sets.mapIndexed { i, s -> SetAdvice(i, s.reps, s.weight, s.reps, s.weight, why) },
                    item.minutes, item.intensity, item.kmh, why, emptyList(), 1.0)
            }

            val lastSets: List<DoneSet> = last?.second?.sets?.let { sets ->
                if (ex.unilateral) {
                    // the weaker side decides
                    val l = sets.filter { it.side == "L" }
                    val rr = sets.filter { it.side == "R" }
                    List(max(l.size, rr.size)) { i ->
                        val a = l.getOrNull(i); val b = rr.getOrNull(i)
                        if (a == null) b!! else if (b == null) a else if (a.reps <= b.reps) a else b
                    }
                } else sets
            } ?: emptyList()

            var mainReason = ""
            val sets = item.sets.mapIndexed { i, plan ->
                val done = lastSets.getOrNull(i) ?: lastSets.lastOrNull()
                var reps = plan.reps
                var w = plan.weight
                val reason: String
                if (done == null) reason = "No history yet — follow the plan"
                else if (done.reps >= plan.reps) {
                    if (done.weight <= 0 && plan.weight <= 0) {
                        reps = plan.reps + 1; reason = "Last: ${done.reps} × bodyweight, hit ${plan.reps} → +1 rep"
                    } else {
                        val pct = if (underTrained) 0.05 else 0.025
                        val from = max(done.weight, 0.0)
                        w = roundTo(from + max(from * pct, step), step, 1)
                        if (w <= from) w = from + step
                        reason = "Last: ${done.reps} × ${fmtW(done.weight)}, hit ${plan.reps} → add load (+${if (underTrained) "5" else "2.5"} %)"
                    }
                } else if (done.reps >= plan.reps * 0.85) {
                    w = done.weight; reason = "Last: ${done.reps} × ${fmtW(done.weight)}, within 15 % of ${plan.reps} → repeat"
                } else {
                    if (done.weight <= 0) { reps = max(1, (plan.reps * 0.95).roundToInt()); reason = "Last: ${done.reps} of ${plan.reps} reps → fewer reps" }
                    else { w = roundTo(done.weight * 0.95, step, -1); reason = "Last: ${done.reps} × ${fmtW(done.weight)}, more than 15 % short of ${plan.reps} → drop 5 %" }
                }
                if (factor < 1) {
                    if (w > 0) w = roundTo(w * factor, step, -1)
                    else reps = max(1, ceil(reps * factor).toInt())
                }
                if (i == 0) mainReason = reason
                SetAdvice(i, plan.reps, plan.weight, reps, w, reason)
            }
            if (underTrained && last != null) notes += "${MuscleCatalog.name(primary!!)} is under-trained — faster progression"
            ItemAdvice(idx, item, ex, sets, item.minutes, item.intensity, item.kmh, mainReason, notes, factor)
        }
    }

    fun apply(r: Routine, advice: List<ItemAdvice>): Routine {
        val byIdx = advice.associateBy { it.itemIndex }
        return r.copy(items = r.items.mapIndexed { i, it -> byIdx[i]?.applied() ?: it })
    }
}

fun fmtW(w: Double): String = if (w <= 0) "bodyweight" else "${fmt1(w)} kg"
