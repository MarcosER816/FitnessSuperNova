package com.fitnesssupernova.engine

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.PLAN_REST
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.util.fmtDate
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Verdict { GO, PARTIAL, SKIP }

data class Avoid(val exercise: Exercise, val why: String)

data class RoutineVerdict(
    val routine: Routine,
    val verdict: Verdict,
    val score: Double,
    val reasons: List<String>,
    val avoid: List<Avoid>,
)

data class RestingMuscle(val muscleId: String, val until: Long, val overload: Boolean) {
    fun text(now: Long = System.currentTimeMillis()): String = if (overload) "Too much strain, rest until ${fmtDate(until)}"
    else {
        val days = max(1, Math.ceil((until - now).toDouble() / DAY).toInt())
        "Needs $days day${if (days == 1) "" else "s"} of rest (until ${fmtDate(until)})"
    }
}

object Planner {
    val weekdays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    /** 0 = Monday */
    fun todayIndex(now: Long = System.currentTimeMillis()): Int {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    /** start of the next (or current) occurrence of a weekday */
    fun dateOfDay(day: Int, now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val diff = (day - todayIndex(now) + 7) % 7
        c.add(Calendar.DAY_OF_YEAR, diff)
        return c.timeInMillis
    }

    fun restingMuscles(d: AppData, r: Routine, now: Long = System.currentTimeMillis()): List<RestingMuscle> =
        Engine.routineMuscles(d, r).mapNotNull { m ->
            val rec = d.muscles[m] ?: return@mapNotNull null
            val ol = Engine.overloadRestUntil(rec)
            when {
                ol > now -> RestingMuscle(m, ol, true)
                rec.restUntil > now -> RestingMuscle(m, rec.restUntil, false)
                else -> null
            }
        }.sortedBy { MuscleCatalog.name(it.muscleId) }

    fun avoidList(d: AppData, r: Routine, now: Long = System.currentTimeMillis()): List<Avoid> {
        val resting = restingMuscles(d, r, now).associateBy { it.muscleId }
        return r.items.mapNotNull { d.exercise(it.exerciseId) }.distinctBy { it.id }.mapNotNull { ex ->
            val hits = ex.strain.filterValues { it >= 20 }.keys
            val injured = hits.filter { d.injury(it).ordinal >= Severity.MODERATE.ordinal }
            val rest = hits.filter { it in resting }
            when {
                injured.isNotEmpty() -> Avoid(ex, "${injured.joinToString { MuscleCatalog.name(it) }} injured (${d.injury(injured.first()).label.lowercase()})")
                rest.isNotEmpty() -> Avoid(ex, rest.joinToString { "${MuscleCatalog.name(it)}: ${resting[it]!!.text(now).replaceFirstChar { c -> c.lowercase() }}" })
                else -> null
            }
        }
    }

    fun evaluate(d: AppData, r: Routine, now: Long = System.currentTimeMillis()): RoutineVerdict {
        val sets = Engine.routineSets(d, r)
        val reasons = mutableListOf<String>()
        var need = 0.0
        val gaps = mutableListOf<String>()
        sets.forEach { (m, s) ->
            val wk = Engine.weeklySets(d, m, now)
            val gap = max(0.0, Engine.IDEAL_SETS_LOW - wk)
            if (gap > 0) { need += min(gap, s); if (s >= 1) gaps += MuscleCatalog.name(m) }
            if (wk + s > Engine.IDEAL_SETS_HIGH) need -= (wk + s - Engine.IDEAL_SETS_HIGH)
            val st = Engine.status(d, m, now)
            if (st.level == Level.RED && s >= 1) need += 1.0
        }
        if (gaps.isNotEmpty()) reasons += "Below 10 weekly sets: ${gaps.take(5).joinToString()}${if (gaps.size > 5) "…" else ""}"
        val resting = restingMuscles(d, r, now)
        resting.take(4).forEach { reasons += "${MuscleCatalog.name(it.muscleId)}: ${it.text(now).replaceFirstChar { c -> c.lowercase() }}" }
        val injured = Engine.routineMuscles(d, r).filter { d.injury(it) != Severity.OK }
        injured.forEach { reasons += "${MuscleCatalog.name(it)} injured (${d.injury(it).label.lowercase()}) — loads reduced" }
        val lastDone = d.sessions.filter { it.routineId == r.id }.maxOfOrNull { it.end }
        if (lastDone != null) reasons += "Last done ${((now - lastDone) / DAY).toInt()} days ago" else reasons += "Never done yet"
        val avoid = avoidList(d, r, now)
        val exCount = r.items.mapNotNull { d.exercise(it.exerciseId) }.distinctBy { it.id }.size
        val verdict = when {
            exCount == 0 -> Verdict.SKIP
            avoid.isEmpty() -> Verdict.GO
            avoid.size * 2 > exCount -> Verdict.SKIP
            else -> Verdict.PARTIAL
        }
        val score = need - resting.size * 3.0 - avoid.size * 4.0
        if (verdict == Verdict.GO && need <= 0) reasons.add(0, "Muscles are recovered, but weekly volume is already covered")
        return RoutineVerdict(r, verdict, score, reasons, avoid)
    }

    fun ranked(d: AppData, now: Long = System.currentTimeMillis()): List<RoutineVerdict> =
        d.routines.map { evaluate(d, it, now) }.sortedWith(compareBy<RoutineVerdict> { it.verdict.ordinal }.thenByDescending { it.score })

    // ---------- weekly plan ----------
    fun planSets(d: AppData, plan: List<String?>): Map<String, Double> {
        val out = HashMap<String, Double>()
        plan.forEach { id ->
            val r = id?.let { d.routine(it) } ?: return@forEach
            Engine.routineSets(d, r).forEach { (m, v) -> out[m] = (out[m] ?: 0.0) + v }
        }
        return out
    }

    fun dayWarnings(d: AppData, plan: List<String?>, day: Int, now: Long = System.currentTimeMillis()): List<String> {
        val r = plan[day]?.let { d.routine(it) } ?: return emptyList()
        val out = mutableListOf<String>()
        val mine = Engine.routineSets(d, r)
        val heavy = mine.filterValues { it >= 1.0 }.keys
        val prevIdx = (day + 6) % 7
        val prev = plan[prevIdx]?.let { d.routine(it) }
        if (prev != null) {
            val overlap = heavy.intersect(Engine.routineSets(d, prev).filterValues { it >= 1.0 }.keys)
            if (overlap.isNotEmpty())
                out += "Back-to-back with ${weekdays[prevIdx]}: ${overlap.take(3).joinToString { MuscleCatalog.name(it) }} need 48 h"
        }
        mine.filterValues { it > 12 }.forEach { (m, s) -> out += "${MuscleCatalog.name(m)}: ${fmt1(s)} sets in one day — overload risk" }
        val week = planSets(d, plan)
        heavy.filter { (week[it] ?: 0.0) > Engine.IDEAL_SETS_HIGH }.take(3).forEach {
            out += "${MuscleCatalog.name(it)}: ${fmt1(week[it]!!)} weekly sets — above ${Engine.IDEAL_SETS_HIGH}"
        }
        val date = dateOfDay(day, now)
        restingMuscles(d, r, now).filter { date < it.until }.take(3).forEach {
            out += "${MuscleCatalog.name(it.muscleId)} still resting on ${weekdays[day]} (until ${fmtDate(it.until)})"
        }
        val injured = Engine.routineMuscles(d, r).filter { d.injury(it) != Severity.OK }
        if (injured.isNotEmpty()) out += "Injured: ${injured.joinToString { MuscleCatalog.name(it) }}"
        return out
    }

    /** Fills empty days with the routines that best cover weekly volume gaps. */
    fun fillEmpty(d: AppData, plan: List<String?>): List<String?> {
        val out = plan.toMutableList()
        if (d.routines.isEmpty()) return out
        val emptyDays = out.indices.filter { out[it] == null }
        for (day in emptyDays) {
            val week = planSets(d, out)
            val restDays = out.count { it == PLAN_REST }
            val stillEmpty = out.count { it == null }
            val neighbours = listOf((day + 6) % 7, (day + 1) % 7).mapNotNull { out[it]?.let { id -> d.routine(id) } }
            val neighbourHeavy = neighbours.flatMap { Engine.routineSets(d, it).filterValues { v -> v >= 1 }.keys }.toSet()
            var best: Routine? = null
            var bestScore = 0.0
            for (r in d.routines) {
                val sets = Engine.routineSets(d, r)
                if (sets.isEmpty()) continue
                var score = 0.0
                sets.forEach { (m, s) ->
                    val have = week[m] ?: 0.0
                    score += min(s, max(0.0, Engine.IDEAL_SETS_LOW - have))
                    if (have + s > Engine.IDEAL_SETS_HIGH) score -= (have + s - Engine.IDEAL_SETS_HIGH) * 2
                    if (m in neighbourHeavy && s >= 1) score -= 3
                }
                if (score > bestScore) { bestScore = score; best = r }
            }
            out[day] = if (best == null || (restDays == 0 && stillEmpty == 1 && out.none { it == PLAN_REST })) PLAN_REST else best.id
        }
        return out
    }

    fun estimatedMinutes(d: AppData, r: Routine): Int = r.items.sumOf { item ->
        val ex = d.exercise(item.exerciseId)
        if (ex?.type == ExType.CARDIO) item.minutes else item.sets.size * 2.5
    }.roundToInt()
}
