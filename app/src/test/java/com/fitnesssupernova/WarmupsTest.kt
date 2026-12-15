package com.fitnesssupernova

import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Seed
import com.fitnesssupernova.data.SetPlan
import com.fitnesssupernova.data.Transfer
import com.fitnesssupernova.engine.Advice
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.Warmups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmupsTest {
    private val d = Seed.initial()
    private val warm = d.exercises.filter { it.type == ExType.WARMUP }

    @Test fun everyMuscleGroupHasAWarmUpWithAMovement() {
        MuscleGroup.entries.forEach { g -> assertTrue(g.label, warm.any { Warmups.group(it) == g }) }
        warm.forEach { assertTrue(it.name, it.movement?.preset != null && it.movement!!.preset in Presets.all) }
    }

    @Test fun warmUpsBarelyStrainAndAreNotWorkSets() {
        val squat = d.exercises.first { it.id == "seed_wu_air_squat" }
        val e = Entry(squat.id, RoutineItem(squat.id), List(2) { DoneSet(12, 0.0) })
        val asLift = Engine.entryStrain(e, squat.copy(type = ExType.WEIGHTS), 80.0)
        val asWarm = Engine.entryStrain(e, squat, 80.0)
        assertEquals(asLift.values.sum() * Engine.WARMUP_SHARE, asWarm.values.sum(), 1e-6)
        assertTrue(Engine.entryEffSets(e, squat).isEmpty())
    }

    @Test fun legDayGetsLegWarmUpsFirst() {
        val items = listOf(RoutineItem("seed_squat", sets = List(3) { SetPlan(5, 100.0) }), RoutineItem("seed_legcurl", sets = List(3) { SetPlan(10, 40.0) }))
        val picked = Warmups.pick(d, items)
        assertTrue(picked.isNotEmpty())
        assertEquals(MuscleGroup.LEGS, Warmups.group(picked.first()))
        assertTrue(picked.size <= 2 * MuscleGroup.entries.size)
        // those already in the routine are not offered again
        assertTrue(Warmups.pick(d, items + Warmups.item(picked.first())).none { it.id == picked.first().id })
    }

    @Test fun warmUpsKeepTheirPlan() {
        val r = d.routines.first().let { it.copy(items = listOf(Warmups.item(warm.first())) + it.items) }
        val a = Advice.advise(d, r).first()
        assertTrue(!a.changed)
    }

    @Test fun typeRoundTripsThroughJson() {
        assertEquals(ExType.WARMUP, ExType.parse("Warm-up")); assertEquals(ExType.WARMUP, ExType.parse("warmup"))
        assertEquals(ExType.CARDIO, ExType.parse("Cardio")); assertEquals(ExType.WEIGHTS, ExType.parse(null))
        val back = Transfer.parseExercises(Transfer.exerciseToJson(warm.first())).single()
        assertEquals(ExType.WARMUP, back.type)
    }
}
