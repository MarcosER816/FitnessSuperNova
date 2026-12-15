package com.fitnesssupernova.engine

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Severity

data class RestRec(val seconds: Int, val reason: String)

/**
 * Rest between sets: compound 120–180 s, isolation 75–90 s, +30 s if a loaded
 * muscle is injured, 60 s before cardio or when switching sides.
 */
object RestAdvice {
    fun recommend(d: AppData, ex: Exercise, reps: Int, nextIsCardio: Boolean = false, switchingSides: Boolean = false): RestRec {
        if (switchingSides) return RestRec(60, "Switching sides")
        if (nextIsCardio) return RestRec(60, "Before cardio")
        if (ex.type == ExType.WARMUP) return RestRec(20, "Warm-up: just enough to set up the next one")
        if (ex.type == ExType.STRETCH) return RestRec(15, "Stretch: breathe and set up the next one")
        val compound = Engine.isCompound(ex)
        var (s, why) = if (compound) when {
            reps <= 6 -> 180 to "Compound lift, heavy (≤ 6 reps): 120–180 s"
            reps <= 10 -> 150 to "Compound lift: 120–180 s"
            else -> 120 to "Compound lift, high reps: 120–180 s"
        } else when {
            reps <= 8 -> 90 to "Isolation lift: 75–90 s"
            else -> 75 to "Isolation lift: 75–90 s"
        }
        val injured = Engine.mainMuscles(ex).any { d.injury(it) != Severity.OK }
        if (injured) { s += 30; why += " · +30 s (injured muscle)" }
        return RestRec(s, why)
    }
}
