package com.fitnesssupernova

import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.anim.Stage
import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.AppJson
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.Equipment
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.data.Rig
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Seed
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.MovementStrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EquipmentTest {
    private val body = 80.0
    private fun preset(name: String) = Presets.all.getValue(name)

    @Test fun noOwnEquipmentMeansTheGenericRig() {
        val eq = listOf(Equipment("b", "Home bench", "bench", mapOf("height" to .6)))
        assertEquals(Rig(), Gear.rig(preset("Bench press"), eq)) // not picked by the movement
        assertEquals(Rig(), Gear.rig(preset("Bench press").copy(gear = mapOf("bench" to "gone")), eq))
        // a piece of another kind is ignored
        assertEquals(Rig(), Gear.rig(preset("Bench press").copy(gear = mapOf("bench" to "c")), listOf(Equipment("c", "Cable", "cable"))))
        // every setting has its default inside its range
        Gear.kinds.forEach { k -> k.settings.forEach { s -> assertTrue("${k.id}.${s.key}", s.toggle || s.default in s.min..s.max) } }
    }

    @Test fun benchHeightMovesTheBody() {
        val m = preset("Bench press").copy(gear = mapOf("bench" to "b"))
        val rig = Gear.rig(m, listOf(Equipment("b", "High bench", "bench", mapOf("height" to .6))))
        assertEquals(.6, rig.benchTop, 1e-9)
        fun backY(r: Rig) = Baker.frames(m, r).placed[0].let { ms -> Stage.points.filter { it.kind == Stage.TORSO }.minOf { Stage.pt(ms, it)[1] - it.r } }
        assertEquals(.45, backY(Rig()), 1e-6)
        assertEquals(.6, backY(rig), 1e-6)
    }

    @Test fun loggedWeightBecomesTheLoad() {
        val bar = Equipment("bar", "Plates only", "barbell", mapOf("barIncluded" to 0.0, "barKg" to 15.0))
        assertEquals(75.0, Gear.rig(preset("Squat").copy(gear = mapOf("barbell_back" to "bar")), listOf(bar)).load(60.0), 1e-9)
        val db = Equipment("db", "Dumbbells", "dumbbells")
        assertEquals(40.0, Gear.rig(preset("Biceps curl").copy(gear = mapOf("dumbbells" to "db")), listOf(db)).load(20.0), 1e-9)
        val cable = Equipment("c", "2:1 station", "cable", mapOf("ratio" to 2.0))
        assertEquals(20.0, Gear.rig(preset("Triceps pushdown").copy(gear = mapOf("cable_high" to "c")), listOf(cable)).load(40.0), 1e-9)
        assertEquals(0.0, Rig().load(0.0), 1e-9) // body weight stays body weight
    }

    @Test fun strainFollowsTheEquipment() {
        val cable = Equipment("c", "2:1 station", "cable", mapOf("ratio" to 2.0))
        val m = preset("Triceps pushdown").copy(gear = mapOf("cable_high" to "c"))
        val ex = Exercise("x", "Pushdown", strain = mapOf("trilong" to 40, "trilat" to 30, "trimed" to 30), movement = m)
        val d = AppData(exercises = listOf(ex), equipment = listOf(cable))
        fun entry(kg: Double) = Entry("x", RoutineItem("x"), sets = listOf(DoneSet(10, kg)))
        val own = Engine.entryStrain(entry(40.0), ex, body, true, d.rig(ex))
        val half = Engine.entryStrain(entry(20.0), ex, body, true)
        own.forEach { (k, v) -> assertEquals(k, half.getValue(k), v, 1e-6) }
        // the simple model converts the weight too
        assertEquals(Engine.entryStrain(entry(20.0), ex, body)["trilong"]!!, Engine.entryStrain(entry(40.0), ex, body, false, d.rig(ex))["trilong"]!!, 1e-9)
        // a higher pulley changes the path the cable is pulled through
        val tall = Equipment("t", "Tall", "cable", mapOf("high" to 2.6))
        val p0 = MovementStrain.profile(m.copy(gear = emptyMap()))!!
        val p1 = MovementStrain.profile(m, Gear.rig(m.copy(gear = mapOf("cable_high" to "t")), listOf(tall)))!!
        assertNotEquals(p0.loadPath, p1.loadPath, 1e-4)
    }

    @Test fun keptThroughSavesAndPresetRefreshes() {
        val m = preset("Bench press").copy(gear = mapOf("bench" to "b"))
        val d = AppData(exercises = listOf(Exercise("seed_bench", "Bench", movement = m)), equipment = listOf(Equipment("b", "Bench", "bench", mapOf("height" to .5))))
        val back = AppJson.decodeFromString(AppData.serializer(), AppJson.encodeToString(AppData.serializer(), d))
        assertEquals(d, back)
        // older data without equipment still loads
        assertTrue(AppJson.decodeFromString(AppData.serializer(), "{\"exercises\":[]}").equipment.isEmpty())
        // a ready-made movement is refreshed with the app but keeps the chosen equipment
        val old = d.exercises[0].copy(movement = m.copy(seconds = 9f))
        assertEquals(m, Seed.withMovements(listOf(old))[0].movement)
        assertEquals(m, Seed.withMovements(d.exercises)[0].movement)
    }

    @Test fun weightStepsFollowTheEquipment() {
        val prefs = com.fitnesssupernova.data.Prefs(weightStep = 1.0)
        assertEquals(2.5, Gear.weightStep(preset("Bench press"), emptyList(), prefs), 1e-9)
        assertEquals(2.0, Gear.weightStep(preset("Incline dumbbell Y raise"), emptyList(), prefs), 1e-9) // bench holds no weight
        assertEquals(5.0, Gear.weightStep(preset("Preacher curl"), emptyList(), prefs), 1e-9)
        assertEquals(5.0, Gear.weightStep(preset("Leg press"), emptyList(), prefs), 1e-9)
        assertEquals(1.0, Gear.weightStep(preset("Pull-up"), emptyList(), prefs), 1e-9) // body weight: the general step
        assertEquals(1.0, Gear.weightStep(null, emptyList(), prefs), 1e-9)
        // the kind's step from Settings, then the user's own piece
        val p2 = prefs.copy(gearSteps = mapOf("cable" to 2.5))
        assertEquals(2.5, Gear.weightStep(preset("Preacher curl"), emptyList(), p2), 1e-9)
        val own = listOf(Equipment("c", "Home cable", "cable", mapOf(Gear.STEP to 1.25)))
        assertEquals(1.25, Gear.weightStep(preset("Preacher curl").copy(gear = mapOf("cable_low" to "c")), own, p2), 1e-9)
        // steps land on multiples of the step
        assertEquals(14.0, Gear.stepUp(12.5, 2.0), 1e-9)
        assertEquals(12.0, Gear.stepDown(12.5, 2.0), 1e-9)
        assertEquals(25.0, Gear.stepUp(20.0, 5.0), 1e-9)
        assertEquals(0.0, Gear.stepDown(1.0, 2.5), 1e-9)
    }
}
