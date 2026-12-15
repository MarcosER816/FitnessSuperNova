package com.fitnesssupernova.engine

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.MuscleRecord
import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Session
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.util.fmtDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val HOUR = 3_600_000L
const val DAY = 24 * HOUR

enum class Level(val label: String) {
    GREY("No data"), RED("Under-trained"), YELLOW("Low"), GREEN("Good"), BLUE("Ideal band"), PURPLE("Too much / resting / injured")
}

data class Band(val low: Double, val high: Double)

data class MuscleStatus(
    val id: String,
    val level: Level,
    val ratio: Double,
    val band: Band,
    /** close to the top of the band */
    val warning: Boolean,
    val overloadRestUntil: Long,
    val recoveringUntil: Long,
    val injury: Severity,
    val weeklySets: Double,
    val lastTrained: Long,
    val reason: String,
) {
    val overloadResting get() = overloadRestUntil > System.currentTimeMillis()
}

data class Alert(val muscleId: String?, val text: String, val severe: Boolean = false)

/**
 * The recovery and strain model.
 *
 * - Strain of a set = reps × weight × share (bodyweight sets use 60 % of body mass), or, for exercises with a
 *   movement, the work it takes split between the muscles by how they shorten and lengthen (MovementStrain).
 * - Cardio strain = minutes × intensity × 3 × share.
 * - Unilateral work: the two sides are averaged.
 * - Ratio = session strain / the muscle's ideal strain (baseline). Target band 100–120 %.
 * - Above the band = overload: 7 days of rest, then the band starts at 80 % and recovers over 21 days.
 * - After a hard session the muscle needs 48 h (72 h above ~7 sets, 96 h above ~12).
 */
object Engine {
    const val BAND_LOW = 1.0
    const val BAND_HIGH = 1.2
    const val OVERLOAD_REST_DAYS = 7
    const val BAND_RECOVERY_DAYS = 21
    const val OVERLOAD_BAND_FACTOR = 0.8
    const val UNTRAINED_DAYS = 14
    const val IDEAL_SETS_LOW = 10
    const val IDEAL_SETS_HIGH = 20
    const val BODYWEIGHT_SHARE = 0.6

    // ---------- band & rest ----------
    fun overloadRestUntil(r: MuscleRecord): Long = if (r.overloadAt > 0) r.overloadAt + OVERLOAD_REST_DAYS * DAY else 0

    fun bandFactor(r: MuscleRecord?, now: Long): Double {
        if (r == null || r.overloadAt <= 0) return 1.0
        val t = now - r.overloadAt
        val restEnd = OVERLOAD_REST_DAYS * DAY
        return when {
            t < restEnd -> OVERLOAD_BAND_FACTOR
            t < restEnd + BAND_RECOVERY_DAYS * DAY ->
                OVERLOAD_BAND_FACTOR + (1 - OVERLOAD_BAND_FACTOR) * (t - restEnd).toDouble() / (BAND_RECOVERY_DAYS * DAY)
            else -> 1.0
        }
    }

    fun band(r: MuscleRecord?, now: Long): Band {
        val f = bandFactor(r, now)
        return Band(BAND_LOW * f, BAND_HIGH * f)
    }

    fun restHours(effSets: Double): Int = when {
        effSets > 12 -> 96
        effSets > 7 -> 72
        else -> 48
    }

    // ---------- status ----------
    fun status(d: AppData, id: String, now: Long = System.currentTimeMillis()): MuscleStatus {
        val r = d.muscles[id]
        val inj = d.injury(id)
        val weekly = weeklySets(d, id, now)
        val band = band(r, now)
        if (r == null || r.lastTrained <= 0) {
            val lvl = if (inj != Severity.OK) Level.PURPLE else Level.GREY
            return MuscleStatus(id, lvl, 0.0, band, false, 0, 0, inj, weekly, 0,
                if (inj != Severity.OK) "Injured (${inj.label.lowercase()})" else "No data yet")
        }
        val olUntil = overloadRestUntil(r)
        val days = (now - r.lastTrained).toDouble() / DAY
        val ratio = r.lastRatio
        val warning = ratio >= band.high - 0.05 * bandFactor(r, now) && ratio <= band.high
        val (lvl, why) = when {
            inj != Severity.OK -> Level.PURPLE to "Injured (${inj.label.lowercase()})"
            olUntil > now -> Level.PURPLE to "Too much strain — resting until ${fmtDate(olUntil)}"
            days > UNTRAINED_DAYS -> Level.RED to "Not trained for ${days.toInt()} days"
            ratio > band.high -> Level.PURPLE to "Strain above the band"
            ratio >= band.low -> Level.BLUE to "In the ideal band"
            ratio >= 0.85 * band.low -> Level.GREEN to "Just under the ideal band"
            ratio >= 0.6 * band.low -> Level.YELLOW to "Below the ideal band"
            else -> Level.RED to "Under-trained"
        }
        return MuscleStatus(id, lvl, ratio, band, warning, olUntil, r.restUntil, inj, weekly, r.lastTrained, why)
    }

    fun allStatuses(d: AppData, now: Long = System.currentTimeMillis()): Map<String, MuscleStatus> =
        MuscleCatalog.muscles.associate { it.id to status(d, it.id, now) }

    // ---------- strain ----------
    fun cardioIntensity(intensity: Double, kmh: Double?): Double =
        if (intensity > 0) intensity.coerceIn(1.0, 10.0)
        else if (kmh != null && kmh > 0) (kmh / 2.0).coerceIn(1.0, 10.0)
        else 5.0

    /**
     * Effective set credit for a muscle's share of an exercise (Pelland 2024: direct = 1, indirect = 0.5).
     * Shares are judged against the exercise's biggest share, because a movement driven by one
     * big muscle spreads its strain over several heads (e.g. the four quadriceps).
     */
    fun setCredit(share: Int, maxShare: Int): Double = when {
        share < 3 || maxShare <= 0 -> 0.0
        share >= MAIN_K * maxShare -> 1.0
        share >= HELPER_K * maxShare -> 0.5
        else -> 0.0
    }

    const val MAIN_K = 0.35
    const val HELPER_K = 0.15

    private fun maxShare(ex: Exercise) = ex.strain.values.maxOrNull() ?: 0

    /** muscles that drive the exercise (direct work) */
    fun mainMuscles(ex: Exercise): Set<String> {
        val mx = maxShare(ex)
        return ex.strain.filter { (_, s) -> s >= 5 && s >= MAIN_K * mx }.keys
    }

    /** muscles that do noticeable work (direct or helping) */
    fun involvedMuscles(ex: Exercise): Set<String> {
        val mx = maxShare(ex)
        return ex.strain.filter { (_, s) -> s >= 3 && s >= HELPER_K * mx }.keys
    }

    /**
     * Strain of one exercise entry. [rig]: the user's equipment for it, which turns the logged weight into the load
     * the body moves (dumbbells logged per hand, a 2:1 pulley, a bar not included in the log) and places the pulleys.
     */
    fun entryStrain(e: Entry, ex: Exercise, bodyMass: Double, fromMovement: Boolean = false, rig: Rig = Rig()): Map<String, Double> =
        rawStrain(e, ex, bodyMass, fromMovement, rig).let { s ->
            when (ex.type) {
                ExType.WARMUP -> s.mapValues { it.value * WARMUP_SHARE }
                // a stretch's reps are seconds held: count each second as a tiny fraction of a body-weight rep
                ExType.STRETCH -> s.mapValues { it.value * STRETCH_SHARE }
                else -> s
            }
        }

    /** a warm-up counts this much of the same work done as a lift: it prepares the muscles, it hardly tires them */
    const val WARMUP_SHARE = 0.2
    /** a stretch held for a second counts this much of one rep: stretching loosens, it does not load */
    const val STRETCH_SHARE = 0.01

    private fun rawStrain(e: Entry, ex: Exercise, bodyMass: Double, fromMovement: Boolean, rig: Rig): Map<String, Double> {
        val out = HashMap<String, Double>()
        if (ex.type == ExType.CARDIO) {
            val base = e.minutes * cardioIntensity(e.intensity, e.kmh) * 3.0
            ex.strain.forEach { (m, s) -> out[m] = base * s / 100.0 }
            return out
        }
        val prof = if (fromMovement) ex.movement?.let { MovementStrain.profile(it, rig) } else null
        if (prof != null) {
            val l = HashMap<String, Double>(); val r = HashMap<String, Double>()
            var used = false
            for (set in e.sets) {
                val w = rig.load(set.weight)
                val rep = prof.perRepFor(ex.strain, w, bodyMass, ex.unilateral)
                val simple = set.reps * (if (w <= 0) BODYWEIGHT_SHARE * bodyMass else w)
                // a movement that does (almost) no work, like a plank or a hold, keeps the simple model
                val per = if (rep.values.sum() * set.reps >= .1 * simple) { used = true; rep.mapValues { it.value * set.reps } }
                else ex.strain.mapValues { simple * it.value / 100.0 }
                if (!ex.unilateral || set.side != "R") per.forEach { (m, v) -> l[m] = (l[m] ?: 0.0) + v }
                if (ex.unilateral && set.side != "L") per.forEach { (m, v) -> r[m] = (r[m] ?: 0.0) + v }
            }
            if (used) {
                if (!ex.unilateral) return l
                (l.keys + r.keys).forEach { m -> out[m] = ((l[m] ?: 0.0) + (r[m] ?: 0.0)) / 2.0 }
                return out
            }
        }
        fun setLoad(reps: Int, logged: Double) = rig.load(logged).let { w -> reps * (if (w <= 0) BODYWEIGHT_SHARE * bodyMass else w) }
        val total = if (ex.unilateral) {
            val l = e.sets.filter { it.side != "R" }.sumOf { setLoad(it.reps, it.weight) }
            val r = e.sets.filter { it.side != "L" }.sumOf { setLoad(it.reps, it.weight) }
            (l + r) / 2.0
        } else e.sets.sumOf { setLoad(it.reps, it.weight) }
        ex.strain.forEach { (m, s) -> out[m] = total * s / 100.0 }
        return out
    }

    fun entryEffSets(e: Entry, ex: Exercise): Map<String, Double> {
        val n = if (ex.type == ExType.CARDIO) e.minutes / 10.0
        else if (ex.type.light) 0.0 // warm-up and stretch sets are not work sets
        else if (ex.unilateral) e.sets.size / 2.0 else e.sets.size.toDouble()
        val mx = maxShare(ex)
        return ex.strain.mapValues { (_, s) -> n * setCredit(s, mx) }.filterValues { it > 0 }
    }

    fun itemEffSets(it: RoutineItem, ex: Exercise): Map<String, Double> {
        val n = when (ex.type) { ExType.CARDIO -> it.minutes / 10.0; ExType.WARMUP, ExType.STRETCH -> 0.0; else -> it.sets.size.toDouble() }
        val mx = maxShare(ex)
        return ex.strain.mapValues { (_, s) -> n * setCredit(s, mx) }.filterValues { v -> v > 0 }
    }

    fun routineSets(d: AppData, r: Routine): Map<String, Double> {
        val out = HashMap<String, Double>()
        r.items.forEach { item ->
            val ex = d.exercise(item.exerciseId) ?: return@forEach
            itemEffSets(item, ex).forEach { (m, v) -> out[m] = (out[m] ?: 0.0) + v }
        }
        return out
    }

    /** muscles a routine loads meaningfully (share ≥ 20 % in at least one exercise) */
    fun routineMuscles(d: AppData, r: Routine): Set<String> = r.items.flatMap { item ->
        d.exercise(item.exerciseId)?.let { mainMuscles(it) } ?: emptySet()
    }.toSet()

    fun sessionStrain(d: AppData, entries: List<Entry>): Pair<Map<String, Double>, Map<String, Double>> {
        val strain = HashMap<String, Double>()
        val sets = HashMap<String, Double>()
        entries.forEach { e ->
            val ex = d.exercise(e.exerciseId) ?: return@forEach
            entryStrain(e, ex, d.bodyMass, d.prefs.movementStrain, d.rig(ex)).forEach { (m, v) -> strain[m] = (strain[m] ?: 0.0) + v }
            entryEffSets(e, ex).forEach { (m, v) -> sets[m] = (sets[m] ?: 0.0) + v }
        }
        return strain.filterValues { it > 0 } to sets
    }

    fun weeklySets(d: AppData, id: String, now: Long = System.currentTimeMillis()): Double =
        d.sessions.filter { now - it.end in 0..(7 * DAY) }.sumOf { it.effSets[id] ?: 0.0 }

    fun groupSets(perMuscle: Map<String, Double>): Map<MuscleGroup, Double> =
        MuscleGroup.entries.associateWith { g -> MuscleCatalog.inGroup(g).maxOfOrNull { perMuscle[it.id] ?: 0.0 } ?: 0.0 }

    // ---------- commit ----------
    data class CommitResult(val data: AppData, val session: Session, val alerts: List<Alert>)

    /**
     * Turns a finished workout into history: computes strain, updates baselines with
     * the failure answers, sets rest/overload periods and produces "Heads up" alerts.
     */
    fun commit(d: AppData, draft: Session, failureYes: Set<String>, now: Long = System.currentTimeMillis()): CommitResult {
        val (strain, effSets) = sessionStrain(d, draft.entries)
        val muscles = d.muscles.toMutableMap()
        val load = HashMap<String, Double>()
        val alerts = mutableListOf<Alert>()
        val prior = d.sessions
        strain.forEach { (m, s) ->
            val old = muscles[m] ?: MuscleRecord()
            var base = old.baseline
            var confirmed = old.confirmed
            if (m in failureYes) {
                base = if (!confirmed || base <= 0) s else (base + s) / 2.0
                confirmed = true
            }
            val b = band(old, now)
            var ratio = if (base <= 0) 1.0 else s / base
            if (!confirmed) {
                // without a confirmed failure point the baseline is only an estimate:
                // follow the user's progress and never claim an overload
                ratio = min(ratio, b.high - 0.01)
                base = max(base, s / 1.1)
            } else if (ratio in b.low..b.high && s / 1.1 > base) {
                base = base * 0.8 + (s / 1.1) * 0.2
            }
            var overloadAt = old.overloadAt
            val name = MuscleCatalog.name(m)
            if (confirmed && ratio > b.high) {
                overloadAt = now
                alerts += Alert(m, "$name: strain ${(ratio * 100).roundToInt()} % of ideal — too much. Rest until ${fmtDate(now + OVERLOAD_REST_DAYS * DAY)}; the target band is lowered and recovers over $BAND_RECOVERY_DAYS days.", true)
            } else if (ratio >= b.high - 0.05) {
                alerts += Alert(m, "$name is near the top of its band (${(ratio * 100).roundToInt()} %). Strain is high — keep the next session lighter.")
            }
            val eff = effSets[m] ?: 0.0
            val restUntil = if (ratio >= 0.5) max(old.restUntil, now + restHours(eff) * HOUR) else old.restUntil
            muscles[m] = old.copy(baseline = base, confirmed = confirmed, restUntil = restUntil, overloadAt = overloadAt, lastTrained = now, lastRatio = ratio)
            load[m] = ratio
            val inj = d.injury(m)
            if (inj != Severity.OK) alerts += Alert(m, "$name is injured (${inj.label.lowercase()}). Watch for pain and keep loads reduced.", inj == Severity.SEVERE)
        }
        val session = draft.copy(strain = strain, load = load, effSets = effSets, end = if (draft.end > 0) draft.end else now)
        val newData = d.copy(sessions = prior + session, muscles = muscles)
        // weekly volume after this session
        effSets.keys.forEach { m ->
            val w = weeklySets(newData, m, now)
            if (w > IDEAL_SETS_HIGH) alerts += Alert(m, "${MuscleCatalog.name(m)}: ${fmt1(w)} effective sets this week — above the $IDEAL_SETS_HIGH-set limit.")
        }
        return CommitResult(newData, session, alerts)
    }

    // ---------- history helpers ----------
    fun lastEntry(d: AppData, exerciseId: String, before: Long = Long.MAX_VALUE): Pair<Session, Entry>? =
        d.sessions.filter { it.end < before }.sortedByDescending { it.end }.firstNotNullOfOrNull { s ->
            s.entries.lastOrNull { it.exerciseId == exerciseId && (it.sets.isNotEmpty() || it.minutes > 0) }?.let { s to it }
        }

    fun isCompound(ex: Exercise): Boolean {
        // several joints: the main muscles sit in two regions, or many muscles share the work
        val mx = maxShare(ex)
        val big = ex.strain.filter { (_, s) -> s >= 5 && s >= 0.3 * mx }.keys
        val groups = big.mapNotNull { MuscleCatalog.get(it)?.group }.toSet()
        return big.size >= 5 || groups.size >= 2
    }
}

fun fmt1(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else String.format("%.1f", v)
