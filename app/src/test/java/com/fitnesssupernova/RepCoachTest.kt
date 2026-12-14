package com.fitnesssupernova

import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.anim.RepCoach
import com.fitnesssupernova.anim.RepCoach.Kind
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.gl.MotionClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepCoachTest {
    private fun kinds(name: String, strain: Map<String, Int>) =
        RepCoach.plan(Presets.all.getValue(name), Exercise("x", name, strain = strain)).segments.map { it.kind }.filter { it != Kind.HOLD }

    @Test fun liftsAndLowers() {
        assertEquals(listOf(Kind.LIFT, Kind.LOWER), kinds("Biceps curl", mapOf("bic" to 60, "brach" to 40)))
        assertEquals(listOf(Kind.LOWER, Kind.LIFT), kinds("Squat", mapOf("vl" to 40, "vm" to 30, "gmax" to 30)))
        assertEquals(listOf(Kind.LOWER, Kind.LIFT), kinds("Bench press", mapOf("pecs" to 50, "trilong" to 25, "dela" to 25)))
    }

    @Test fun countsRepsOverTime() {
        val m = Presets.all.getValue("Biceps curl")
        val plan = RepCoach.plan(m, Exercise("x", "Curl", strain = mapOf("bic" to 100)))
        assertEquals(m.loopSeconds.toDouble(), plan.segments.last().end, 1e-6)
        assertEquals(0, plan.at(0.1).reps)
        assertEquals(3, plan.at(plan.loop * 3 + .01).reps)
        assertEquals(Kind.LIFT, plan.at(plan.segments.first { it.kind == Kind.LIFT }.start + .01).segment.kind)
        // scaled to the baked loop
        val half = RepCoach.plan(m, Exercise("x", "Curl", strain = mapOf("bic" to 100)), m.loopSeconds / 2.0)
        assertEquals(m.loopSeconds / 2.0, half.segments.last().end, 1e-6)
    }

    @Test fun guessesAnExampleMovement() {
        assertEquals("Leg curl", RepCoach.guess(Exercise("a", "Lying leg curl")))
        assertEquals("Biceps curl", RepCoach.guess(Exercise("a", "Hammer curl")))
        assertEquals("Squat", RepCoach.guess(Exercise("a", "Goblet squat")))
        assertEquals("Lunge", RepCoach.guess(Exercise("a", "Bulgarian split squat")))
        assertEquals("Bench press", RepCoach.guess(Exercise("a", "Machine thing", strain = mapOf("pecs" to 70, "dela" to 30))))
        assertEquals("Run", RepCoach.guess(Exercise("a", "Elliptical", type = ExType.CARDIO)))
        assertNull(RepCoach.guess(Exercise("a", "Mystery")))
        // its own movement wins
        val own = Exercise("a", "Curl", movement = Presets.all.getValue("Squat"))
        assertEquals(null, RepCoach.shown(own)!!.second)
        assertEquals("Biceps curl", RepCoach.shown(Exercise("a", "Curl"))!!.second)
    }

    @Test fun clockPausesAndSeeks() {
        var ms = 0L
        val c = MotionClock().apply { nowMs = { ms } }
        c.play(); ms = 1500
        assertEquals(1.5, c.now(), 1e-9)
        c.pause(); ms = 5000
        assertEquals(1.5, c.now(), 1e-9)
        c.seek(0.0); c.play(); ms = 5250
        assertEquals(.25, c.now(), 1e-9)
        assertTrue(c.running)
    }
}
