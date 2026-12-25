package com.fitnesssupernova.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Session
import com.fitnesssupernova.data.newId
import com.fitnesssupernova.engine.RestAdvice

sealed class Phase {
    data class Lift(val set: Int, val side: String?) : Phase()
    data object Cardio : Phase()
    /** [upNext]: index of the next exercise when the rest leads to a new one (its animation is previewed) */
    data class Rest(val total: Int, val reason: String, val label: String, val then: () -> Unit, val upNext: Int? = null) : Phase()
    data object AskMore : Phase()
    data object Finished : Phase()
}

/** The running workout (play mode). Pure state + transitions; the UI just renders it. */
class Workout(val routine: Routine, private val dataAtStart: AppData) {
    val start = System.currentTimeMillis()
    val items: List<RoutineItem> = routine.items.filter { dataAtStart.exercise(it.exerciseId) != null }
    private val dominantRight = dataAtStart.prefs.dominantRight
    var restEnabled = dataAtStart.prefs.restTimer

    var index by mutableIntStateOf(0)
        private set
    var phase by mutableStateOf<Phase>(Phase.Finished)
        private set
    val results = mutableStateMapOf<Int, Entry>()
    private val extra = mutableStateMapOf<Int, Int>()

    /** what the last set meant (plan, last time, best), shown during the rest after it */
    var feedback by mutableStateOf<com.fitnesssupernova.engine.SetFeedback?>(null)
        private set
    /** the set the last "Set done" finished, while it can still be taken back */
    private var undoTo by mutableStateOf<Phase.Lift?>(null)
    val canUndo: Boolean get() = undoTo != null

    // lift steppers
    var reps by mutableIntStateOf(10)
    var weight by mutableDoubleStateOf(0.0)

    // cardio
    var cardioElapsed by mutableIntStateOf(0)
    var cardioTarget by mutableIntStateOf(0)
    var cardioRunning by mutableStateOf(false)
    /** the camera counts the reps (camera/CameraReps.kt) instead of the 3D body showing them; stays on from set to set */
    var camera by mutableStateOf(false)
    var intensity by mutableDoubleStateOf(5.0)
    var kmh by mutableStateOf<Double?>(null)

    init { if (items.isNotEmpty()) enterItem(0) }

    fun exercise(i: Int = index): Exercise = dataAtStart.exercise(items[i].exerciseId)!!
    val item: RoutineItem get() = items[index]
    fun totalSets(i: Int = index) = items[i].sets.size + (extra[i] ?: 0)

    private val firstSide get() = if (dominantRight) "L" else "R"
    private val secondSide get() = if (dominantRight) "R" else "L"
    fun sideName(s: String?) = when (s) { "L" -> "Left side"; "R" -> "Right side"; else -> "" }

    private fun enterItem(i: Int) {
        index = i
        val ex = exercise(i)
        val it = items[i]
        if (ex.type == ExType.CARDIO) {
            cardioElapsed = 0
            cardioTarget = (it.minutes * 60).toInt()
            cardioRunning = false
            intensity = it.intensity
            kmh = it.kmh
            phase = Phase.Cardio
        } else {
            enterSet(0, if (ex.unilateral) firstSide else null)
        }
    }

    private fun enterSet(set: Int, side: String?) {
        undoTo = null
        val plan = item.sets.getOrNull(set) ?: item.sets.lastOrNull()
        // second side of the same set keeps what was used on the first side
        if (!(side != null && side == secondSide)) {
            reps = plan?.reps ?: 10
            weight = plan?.weight ?: 0.0
        }
        phase = Phase.Lift(set, side)
    }

    private fun rest(seconds: Int, reason: String, label: String, upNext: Int? = null, then: () -> Unit) {
        if (!restEnabled) then() else phase = Phase.Rest(seconds, reason, label, then, upNext)
    }

    fun skipRest() { (phase as? Phase.Rest)?.then?.invoke() }

    private fun record(i: Int, transform: (Entry) -> Entry) {
        val e = results[i] ?: Entry(exerciseId = items[i].exerciseId, planned = items[i])
        results[i] = transform(e)
    }

    fun setDone() {
        val p = phase as? Phase.Lift ?: return
        val ex = exercise()
        val plan = item.sets.getOrNull(p.set)
        feedback = com.fitnesssupernova.engine.SetCheck.of(dataAtStart, ex, p.set, p.side, reps, weight, plan)
        record(index) { it.copy(sets = it.sets + DoneSet(reps, weight, p.side)) }
        undoTo = p
        if (p.side != null && p.side == firstSide) {
            val rec = RestAdvice.recommend(dataAtStart, ex, reps, switchingSides = true)
            rest(rec.seconds, rec.reason, "Next: ${sideName(secondSide)}, set ${p.set + 1}") { enterSet(p.set, secondSide) }
            return
        }
        if (p.set + 1 < totalSets()) {
            val rec = RestAdvice.recommend(dataAtStart, ex, reps)
            rest(rec.seconds, rec.reason, "Next: set ${p.set + 2}/${totalSets()}") { enterSet(p.set + 1, if (ex.unilateral) firstSide else null) }
        } else phase = Phase.AskMore
    }

    /** takes back the last logged set and returns to it, with its reps and weight */
    fun undoLastSet() {
        val p = undoTo ?: return
        val last = results[index]?.sets?.lastOrNull()
        record(index) { it.copy(sets = it.sets.dropLast(1)) }
        if (last != null) { reps = last.reps; weight = last.weight }
        undoTo = null; feedback = null
        phase = p
    }

    fun addSet() {
        undoTo = null
        extra[index] = (extra[index] ?: 0) + 1
        val ex = exercise()
        val set = totalSets() - 1
        val rec = RestAdvice.recommend(dataAtStart, ex, reps)
        rest(rec.seconds, rec.reason, "Next: extra set ${set + 1}") { enterSet(set, if (ex.unilateral) firstSide else null) }
    }

    fun nextExercise() {
        undoTo = null
        if (index + 1 >= items.size) { phase = Phase.Finished; return }
        val next = exercise(index + 1)
        val ex = exercise()
        val rec = RestAdvice.recommend(dataAtStart, ex, reps, nextIsCardio = next.type == ExType.CARDIO)
        val target = index + 1
        rest(rec.seconds, rec.reason, "Next: ${next.name}", upNext = target) { enterItem(target) }
    }

    fun cardioDone() {
        record(index) { it.copy(minutes = cardioElapsed / 60.0, intensity = intensity, kmh = kmh) }
        cardioRunning = false
        nextExercise()
    }

    fun skipExercise() = nextExercise()

    fun toSession(): Session? {
        val entries = results.entries.sortedBy { it.key }.map { it.value }.filter { it.sets.isNotEmpty() || it.minutes > 0 }
        if (entries.isEmpty()) return null
        return Session(id = newId(), routineId = routine.id, routineTitle = routine.title, start = start, end = System.currentTimeMillis(), entries = entries)
    }
}
