package com.fitnesssupernova

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Session
import com.fitnesssupernova.data.SetPlan
import com.fitnesssupernova.engine.SetCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetFeedbackTest {
    private val ex = Exercise("b", "Bench")
    private fun data(vararg sets: DoneSet) = AppData(
        exercises = listOf(ex),
        sessions = listOf(Session("s", start = 0, end = 1000, entries = listOf(Entry("b", RoutineItem("b"), sets = sets.toList())))),
    )

    @Test fun firstTime() {
        val f = SetCheck.of(AppData(exercises = listOf(ex)), ex, 0, null, 10, 60.0, SetPlan(10, 60.0))
        assertEquals(listOf("Exactly as planned", "First time logging Bench"), f.lines)
        assertNull(f.record)
        assertTrue(f.good)
    }

    @Test fun comparesWithPlanAndLastTime() {
        val d = data(DoneSet(10, 60.0), DoneSet(8, 60.0))
        val f = SetCheck.of(d, ex, 1, null, 6, 60.0, SetPlan(8, 60.0))
        assertEquals("2 reps short of the plan", f.lines[0])
        assertEquals("Last time 8 × 60 kg: −2 reps", f.lines[1])
        assertFalse(f.good)
        val g = SetCheck.of(d, ex, 0, null, 10, 62.5, SetPlan(10, 60.0))
        assertTrue(g.lines[0], g.lines[0].startsWith("Heavier than planned"))
        assertEquals("Last time 10 × 60 kg: +2.5 kg", g.lines[1])
    }

    @Test fun spotsNewBests() {
        val d = data(DoneSet(5, 100.0))
        assertNotNull(SetCheck.of(d, ex, 0, null, 6, 100.0, null).record)   // more reps at the same weight
        assertNull(SetCheck.of(d, ex, 0, null, 5, 100.0, null).record)
        assertNull(SetCheck.of(d, ex, 0, null, 3, 90.0, null).record)
        val bw = data(DoneSet(12, 0.0))
        assertTrue(SetCheck.of(bw, ex, 0, null, 13, 0.0, null).record!!.contains("13 reps"))
    }
}
