package com.fitnesssupernova

import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.MovementStrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementStrainTest {
    private val body = 80.0
    private fun split(name: String, kg: Double, uni: Boolean = false) =
        MovementStrain.profile(Presets.all.getValue(name))!!.shares(kg, body, uni)
    private fun Map<String, Int>.sum(vararg ids: String) = ids.sumOf { this[it] ?: 0 }

    @Test fun workGoesToTheMusclesThatMoveTheWeight() {
        assertTrue(split("Biceps curl", 15.0).sum("bic", "brach", "brad") >= 80)
        assertTrue(split("Triceps pushdown", 30.0).sum("trilong", "trilat", "trimed", "anc") >= 70)
        assertTrue(split("Calf raise", 40.0).sum("gasl", "gasm", "sol") >= 50)
        assertTrue(split("Crunch", 0.0).sum("rect", "eobl", "iobl", "scm") >= 90) // the neck flexes too
        assertEquals("dell", split("Lateral raise", 10.0).keys.first())
        split("Squat", 100.0).let { assertTrue(it.toString(), it.sum("vl", "vi", "vm", "rf") >= 35 && it.sum("gmax") >= 15) }
        split("Deadlift", 140.0).let { assertTrue(it.toString(), it.sum("gmax", "st", "bf", "sm") >= 60) }
        split("Bench press", 80.0).let { assertTrue(it.toString(), it.sum("pecs", "pecc", "dela", "trilong", "trilat", "trimed", "anc") >= 70) }
        split("Lunge", 30.0).let { assertTrue(it.toString(), it.sum("vl", "vi", "vm", "rf", "gmax") >= 70) }
    }

    @Test fun machinesResistTheWayTheyMove() {
        split("Leg press", 120.0).let { assertTrue(it.toString(), it.sum("vl", "vi", "vm", "rf", "gmax") >= 70) }
        split("Leg extension", 40.0).let { assertTrue(it.toString(), it.sum("vl", "vi", "vm", "rf") >= 85) }
        split("Leg curl", 40.0).let { assertTrue(it.toString(), it.sum("bf", "st", "sm") >= 45) }
        split("Chest press machine", 50.0).let { assertTrue(it.toString(), it.sum("pecs", "pecc", "dela", "trilong", "trilat", "trimed", "anc") >= 60) }
        split("Pec deck", 40.0).let { assertTrue(it.toString(), it.sum("pecs", "pecc", "dela", "cbr") >= 55) }
        split("One-arm cable lateral raise", 10.0, uni = true).let { assertEquals(it.toString(), "dell", it.keys.first()) }
        split("Hip thrust", 100.0).let { assertEquals(it.toString(), "gmax", it.keys.first()) }
        split("Dips", 0.0).let { assertTrue(it.toString(), it.sum("trilong", "trilat", "trimed", "anc", "dela", "pecs", "pecc") >= 70) }
        split("Face pull", 20.0).let { assertTrue(it.toString(), it.sum("delp", "trapm", "rhomb", "infra", "termin") >= 35) }
        split("Cable crunch", 40.0).let { assertTrue(it.toString(), it.sum("rect", "eobl", "iobl") >= 50) }
    }

    @Test fun newStartersWorkTheRightMuscles() {
        split("Preacher curl", 20.0).let { assertTrue(it.toString(), it.sum("bic", "brach", "brad") >= 70) }
        split("Zottman hammer curl", 12.0).let { assertTrue(it.toString(), it.sum("bic", "brach", "brad") >= 70) }
        split("Triceps pressdown with bar", 30.0).let { assertTrue(it.toString(), it.sum("trilong", "trilat", "trimed", "anc") >= 70) }
        split("Cable triceps kickback", 10.0, uni = true).let { assertTrue(it.toString(), it.sum("trilong", "trilat", "trimed", "anc") >= 60) }
        split("Dumbbell overhead press", 30.0).let { assertTrue(it.toString(), it.sum("dela", "dell", "trilong", "trilat", "trimed", "anc", "trapu", "serr") >= 60) }
        split("Cable deadlift", 80.0).let { assertTrue(it.toString(), it.sum("gmax", "st", "bf", "sm", "erec", "addm") >= 40) } // the front pulley also pulls the arms forward
        split("Lean-in dumbbell lateral raise", 10.0, uni = true).let { assertEquals(it.toString(), "dell", it.keys.first()) }
        split("Roman chair leg raise", 0.0).let { assertTrue(it.toString(), it.sum("rect", "eobl", "iobl", "rf", "sart", "tfl", "pect") >= 60) }
    }

    @Test fun sameScaleAsTheSimpleModel() {
        // a curl moves the dumbbells ~0.6 m: strain per rep near the weight (× path / 0.5 m)
        val p = MovementStrain.profile(Presets.all.getValue("Biceps curl"))!!
        val perRep = p.perRep(15.0, body, false).values.sum()
        assertTrue("$perRep", perRep in 15.0..25.0)
        // every extra kg adds the same (the forearms' own weight is the small constant part)
        fun at(kg: Double) = p.perRep(kg, body, false).values.sum()
        assertEquals(at(15.0) - at(0.0), at(30.0) - at(15.0), .02 * perRep)
        // a squat also lifts the body
        val sq = MovementStrain.profile(Presets.all.getValue("Squat"))!!
        assertTrue(sq.bodyPath > .25)
        assertTrue(sq.perRep(100.0, body, false).values.sum() > sq.perRep(100.0, 0.0, false).values.sum() + 40)
    }

    @Test fun oneSidedMovementLoadsOneSide() {
        val p = MovementStrain.profile(Presets.all.getValue("One-arm row"))!!
        val sides = p.perRepSides(30.0, body)
        val nk = sides.size / 2
        assertTrue(sides.take(nk).sum() > 3 * sides.drop(nk).sum())
    }

    @Test fun holdsKeepTheSimpleModel() {
        assertNull(MovementStrain.profile(Presets.all.getValue("Plank")))
        val ex = Exercise("x", "Plank", strain = mapOf("rect" to 100), movement = Presets.all.getValue("Plank"))
        val e = Entry("x", RoutineItem("x"), sets = listOf(DoneSet(1, 0.0)))
        assertEquals(Engine.entryStrain(e, ex, body), Engine.entryStrain(e, ex, body, fromMovement = true))
    }

    @Test fun engineUsesTheMovement() {
        val m = Presets.all.getValue("Biceps curl")
        val p = MovementStrain.profile(m)!!
        val all = p.perRep(15.0, body, false)
        // listing every muscle: the movement's own split
        val full = Exercise("x", "Curl", strain = all.mapValues { 1 }, movement = m)
        val e = Entry("x", RoutineItem("x"), sets = listOf(DoneSet(10, 15.0), DoneSet(8, 15.0)))
        val got = Engine.entryStrain(e, full, body, fromMovement = true)
        assertEquals(all.keys, got.keys)
        all.forEach { (k, v) -> assertEquals(k, v * 18, got.getValue(k), 1e-9) }
        // listing only biceps and brachialis: the same total work, shared between those two by the movement's proportions
        val two = Exercise("x", "Curl", strain = mapOf("bic" to 70, "brach" to 30), movement = m)
        val g2 = Engine.entryStrain(e, two, body, fromMovement = true)
        assertEquals(setOf("bic", "brach"), g2.keys)
        assertEquals(all.values.sum() * 18, g2.values.sum(), 1e-6)
        assertEquals(all.getValue("bic") / all.getValue("brach"), g2.getValue("bic") / g2.getValue("brach"), 1e-9)
    }
}
