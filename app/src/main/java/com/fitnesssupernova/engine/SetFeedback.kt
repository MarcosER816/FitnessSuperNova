package com.fitnesssupernova.engine

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.SetPlan
import kotlin.math.abs

/**
 * What a just-finished set means: against the plan, against the same set last time, and whether it is a new best
 * (estimated one-rep max for weighted sets, most reps for bodyweight sets). Shown during the rest that follows.
 */
class SetFeedback(val title: String, val lines: List<String>, val record: String?, val good: Boolean)

object SetCheck {
    /** Epley estimate of the one-rep max */
    fun e1rm(reps: Int, weight: Double) = if (weight <= 0 || reps <= 0) 0.0 else weight * (1 + reps / 30.0)

    fun of(d: AppData, ex: Exercise, set: Int, side: String?, reps: Int, weight: Double, plan: SetPlan?, before: Long = Long.MAX_VALUE): SetFeedback {
        val lines = ArrayList<String>()
        var good = true
        // against the plan
        if (plan != null) {
            val dr = reps - plan.reps; val dw = weight - plan.weight
            lines += when {
                dr == 0 && abs(dw) < 1e-6 -> "Exactly as planned"
                dw > 1e-6 && dr >= 0 -> "Heavier than planned (+${fmt1(dw)} kg)" + if (dr > 0) " and $dr more rep${s(dr)}" else ""
                dr > 0 && abs(dw) < 1e-6 -> "$dr rep${s(dr)} more than planned"
                dr < 0 && abs(dw) < 1e-6 -> { good = false; "${-dr} rep${s(-dr)} short of the plan" }
                dw < -1e-6 && dr >= 0 -> "${fmt1(-dw)} kg lighter than planned" + if (dr > 0) ", $dr more rep${s(dr)}" else ""
                else -> { good = false; "Below the plan: ${plan.reps} × ${fmtW(plan.weight)} planned" }
            }
        }
        // against the same set last time
        val last = Engine.lastEntry(d, ex.id, before)
        val prev = last?.second?.sets?.filter { it.side == side }?.getOrNull(set)
        if (prev != null) {
            val dw = weight - prev.weight; val dr = reps - prev.reps
            lines += "Last time ${prev.reps} × ${fmtW(prev.weight)}: " + when {
                abs(dw) < 1e-6 && dr == 0 -> "the same"
                abs(dw) < 1e-6 -> "${if (dr > 0) "+" else "−"}${abs(dr)} rep${s(abs(dr))}"
                dr == 0 -> "${if (dw > 0) "+" else "−"}${fmt1(abs(dw))} kg"
                else -> "${if (dw > 0) "+" else "−"}${fmt1(abs(dw))} kg, ${if (dr > 0) "+" else "−"}${abs(dr)} rep${s(abs(dr))}"
            }
        } else if (last == null) lines += "First time logging ${ex.name}"
        // a new best?
        val history = d.sessions.filter { it.end < before }.flatMap { it.entries }.filter { it.exerciseId == ex.id }.flatMap { it.sets }
        var record: String? = null
        if (history.isNotEmpty()) {
            if (weight > 0) {
                val best = history.maxOf { e1rm(it.reps, it.weight) }
                val now = e1rm(reps, weight)
                if (now > best + .25) record = "New best for ${ex.name}: estimated 1-rep max ${fmt1(Math.round(now * 2) / 2.0)} kg (was ${fmt1(Math.round(best * 2) / 2.0)})"
                else if (weight > history.maxOf { it.weight } + 1e-6) record = "Heaviest ${ex.name} yet: ${fmt1(weight)} kg"
            } else if (history.all { it.weight <= 0 }) {
                val best = history.maxOf { it.reps }
                if (reps > best) record = "New best for ${ex.name}: $reps reps (was $best)"
            }
        }
        val title = "${reps} × ${fmtW(weight)} logged" + (side?.let { if (it == "L") " · left" else " · right" } ?: "")
        return SetFeedback(title, lines, record, good || record != null)
    }

    private fun s(n: Int) = if (n == 1) "" else "s"
}
