package com.fitnesssupernova

import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleRecord
import com.fitnesssupernova.data.PLAN_REST
import com.fitnesssupernova.data.Prefs
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Seed
import com.fitnesssupernova.data.Session
import com.fitnesssupernova.data.SetPlan
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.data.Stat
import com.fitnesssupernova.data.Transfer
import com.fitnesssupernova.engine.Advice
import com.fitnesssupernova.engine.DAY
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.Level
import com.fitnesssupernova.engine.Planner
import com.fitnesssupernova.engine.RestAdvice
import com.fitnesssupernova.engine.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val now = 1_800_000_000_000L
    private val bench = Exercise("b", "Bench", strain = mapOf("pecs" to 50, "trilat" to 50))
    private val row = Exercise("r", "Row", strain = mapOf("lat" to 100), unilateral = true)
    private val run = Exercise("run", "Run", type = ExType.CARDIO, strain = mapOf("vl" to 100))
    private val base = AppData(exercises = listOf(bench, row, run), stats = listOf(Stat(0, 80.0, 180.0)))

    private fun session(at: Long, vararg e: Entry) = Session("s$at", "rt", "R", at - 3600_000, at, e.toList())
    private fun lift(ex: Exercise, vararg sets: DoneSet) = Entry(ex.id, RoutineItem(ex.id, sets.map { SetPlan(it.reps, it.weight) }), sets.toList())

    @Test fun catalogIdsUniqueAndGrouped() {
        assertEquals(MuscleCatalog.muscles.size, MuscleCatalog.muscles.map { it.id }.toSet().size)
        assertEquals(7, MuscleCatalog.groups.size)
        MuscleCatalog.groups.forEach { assertTrue(MuscleCatalog.inGroup(it).isNotEmpty()) }
    }

    @Test fun strainRepsTimesWeightTimesShare() {
        val e = lift(bench, DoneSet(10, 100.0), DoneSet(10, 100.0))
        val s = Engine.entryStrain(e, bench, 80.0)
        assertEquals(1000.0, s["pecs"]!!, 1e-6) // 2 × 10 × 100 × 50 %
    }

    @Test fun bodyweightCountsSixtyPercent() {
        val e = lift(bench, DoneSet(10, 0.0))
        assertEquals(10 * 48.0 * 0.5, Engine.entryStrain(e, bench, 80.0)["pecs"]!!, 1e-6)
    }

    @Test fun unilateralSidesAveraged() {
        val e = Entry(row.id, RoutineItem(row.id), listOf(DoneSet(10, 20.0, "L"), DoneSet(10, 20.0, "R")))
        assertEquals(200.0, Engine.entryStrain(e, row, 80.0)["lat"]!!, 1e-6)
        assertEquals(1.0, Engine.entryEffSets(e, row)["lat"]!!, 1e-6)
    }

    @Test fun cardioTimeTimesIntensityTimesThree() {
        val e = Entry(run.id, RoutineItem(run.id), minutes = 20.0, intensity = 5.0)
        assertEquals(300.0, Engine.entryStrain(e, run, 80.0)["vl"]!!, 1e-6)
    }

    @Test fun failureSetsBaselineAndOverloadTriggersRest() {
        val s1 = session(now, lift(bench, DoneSet(10, 100.0)))
        val r1 = Engine.commit(base, s1, setOf("pecs"), now)
        val rec = r1.data.muscles["pecs"]!!
        assertTrue(rec.confirmed)
        assertEquals(500.0, rec.baseline, 1e-6)
        assertEquals(1.0, rec.lastRatio, 1e-6)
        assertEquals(now + 48 * 3600_000L, rec.restUntil)
        assertEquals(Level.BLUE, Engine.status(r1.data, "pecs", now + DAY).level)

        // 150 % of ideal → overload
        val later = now + 4 * DAY
        val s2 = session(later, lift(bench, DoneSet(15, 100.0)))
        val r2 = Engine.commit(r1.data, s2, emptySet(), later)
        val rec2 = r2.data.muscles["pecs"]!!
        assertEquals(later, rec2.overloadAt)
        assertTrue(r2.alerts.any { it.muscleId == "pecs" && it.severe })
        assertEquals(Level.PURPLE, Engine.status(r2.data, "pecs", later + DAY).level)
        // band lowered after rest, then recovered after 21 more days
        assertEquals(0.8, Engine.bandFactor(rec2, later + 7 * DAY), 1e-6)
        assertEquals(0.9, Engine.bandFactor(rec2, later + 7 * DAY + 21 * DAY / 2), 1e-6)
        assertEquals(1.0, Engine.bandFactor(rec2, later + 30 * DAY), 1e-6)
    }

    @Test fun unconfirmedNeverOverloads() {
        val r1 = Engine.commit(base, session(now, lift(bench, DoneSet(10, 100.0))), emptySet(), now)
        val r2 = Engine.commit(r1.data, session(now + 3 * DAY, lift(bench, DoneSet(20, 100.0))), emptySet(), now + 3 * DAY)
        assertEquals(0L, r2.data.muscles["pecs"]!!.overloadAt)
    }

    @Test fun untrainedOver14DaysIsRed() {
        val d = base.copy(muscles = mapOf("pecs" to MuscleRecord(baseline = 100.0, lastTrained = now - 15 * DAY, lastRatio = 1.1)))
        assertEquals(Level.RED, Engine.status(d, "pecs", now).level)
        assertEquals(Level.GREY, Engine.status(d, "lat", now).level)
    }

    @Test fun injuryIsPurple() {
        val d = base.copy(injuries = mapOf("lat" to Severity.MILD))
        assertEquals(Level.PURPLE, Engine.status(d, "lat", now).level)
    }

    @Test fun restHoursScaleWithSets() {
        assertEquals(48, Engine.restHours(5.0))
        assertEquals(72, Engine.restHours(8.0))
        assertEquals(96, Engine.restHours(13.0))
    }

    private fun routine(vararg sets: SetPlan) = Routine("rt", "R", items = listOf(RoutineItem(bench.id, sets.toList())))

    @Test fun adviceAddsLoadWhenTargetHit() {
        val d = base.copy(prefs = Prefs(weightStep = 2.5), sessions = listOf(session(now - 3 * DAY, lift(bench, DoneSet(10, 100.0)))))
        val a = Advice.advise(d, routine(SetPlan(10, 100.0)), now)
        assertEquals(102.5, a[0].sets[0].weight, 1e-6)
    }

    @Test fun adviceAddsAtLeastOneStep() {
        val d = base.copy(prefs = Prefs(weightStep = 5.0), sessions = listOf(session(now - 3 * DAY, lift(bench, DoneSet(10, 20.0)))))
        assertEquals(25.0, Advice.advise(d, routine(SetPlan(10, 20.0)), now)[0].sets[0].weight, 1e-6)
    }

    @Test fun adviceRepeatsWithin15AndDropsBeyond() {
        val d1 = base.copy(sessions = listOf(session(now - 3 * DAY, lift(bench, DoneSet(9, 100.0)))))
        assertEquals(100.0, Advice.advise(d1, routine(SetPlan(10, 100.0)), now)[0].sets[0].weight, 1e-6)
        val d2 = base.copy(sessions = listOf(session(now - 3 * DAY, lift(bench, DoneSet(6, 100.0)))))
        assertEquals(95.0, Advice.advise(d2, routine(SetPlan(10, 100.0)), now)[0].sets[0].weight, 1e-6)
    }

    @Test fun adviceCapsForInjury() {
        val d = base.copy(injuries = mapOf("trilat" to Severity.MODERATE), sessions = listOf(session(now - 3 * DAY, lift(bench, DoneSet(9, 100.0)))))
        val a = Advice.advise(d, routine(SetPlan(10, 100.0)), now)[0]
        assertEquals(0.7, a.factor, 1e-6)
        assertEquals(70.0, a.sets[0].weight, 1e-6)
    }

    @Test fun adviceCapsForLayoff() {
        val d = base.copy(sessions = listOf(session(now - 40 * DAY, lift(bench, DoneSet(9, 100.0)))))
        assertEquals(70.0, Advice.advise(d, routine(SetPlan(10, 100.0)), now)[0].sets[0].weight, 1e-6)
    }

    @Test fun restAdvice() {
        val compound = Seed.exercises.first { it.name == "Back squat" }
        val iso = Seed.exercises.first { it.name == "Biceps curl" }
        val d = Seed.initial()
        assertEquals(180, RestAdvice.recommend(d, compound, 5).seconds)
        assertEquals(75, RestAdvice.recommend(d, iso, 12).seconds)
        assertEquals(60, RestAdvice.recommend(d, iso, 12, switchingSides = true).seconds)
        assertEquals(105, RestAdvice.recommend(d.copy(injuries = mapOf("bic" to Severity.MILD)), iso, 12).seconds)
    }

    @Test fun restingMusclesProduceSkipList() {
        val d0 = Seed.initial()
        val arms = d0.routines.first { it.title == "Arm day" }
        val rec = MuscleRecord(baseline = 1.0, confirmed = true, overloadAt = System.currentTimeMillis() - DAY, lastTrained = System.currentTimeMillis() - DAY, lastRatio = 1.5)
        val d = d0.copy(muscles = mapOf("bic" to rec, "brach" to rec, "brad" to rec, "trilat" to rec, "trimed" to rec, "trilong" to rec))
        val v = Planner.evaluate(d, arms)
        assertTrue(v.avoid.isNotEmpty())
        assertTrue(v.verdict != Verdict.GO)
    }

    @Test fun fillEmptyKeepsARestDayAndAvoidsBackToBack() {
        val d = Seed.initial()
        val plan = Planner.fillEmpty(d, List(7) { null })
        assertTrue(plan.none { it == null })
        assertTrue(plan.any { it == PLAN_REST })
        for (i in 0 until 7) {
            val a = plan[i]; val b = plan[(i + 1) % 7]
            if (a != null && a != PLAN_REST) assertFalse("same routine on consecutive days: $plan", a == b)
        }
    }

    @Test fun version6ReplacesEveryRoutine() {
        val old = Seed.initial().copy(routines = listOf(Routine("mine", "My day")), weekPlan = listOf("mine", PLAN_REST, "seed_r_legs", null, null, null, null))
        val d = Seed.replaceRoutines(old, 5)
        assertEquals(listOf("Arm day", "Back day", "Leg day", "Grip", "Abs"), d.routines.map { it.title })
        assertEquals(listOf(null, PLAN_REST, "seed_r_legs", null, null, null, null), d.weekPlan)
        assertEquals(old, Seed.replaceRoutines(old, 6))
        // every item names a starter exercise; each routine starts with warm-ups and ends with stretches
        d.routines.forEach { r ->
            val types = r.items.map { i -> d.exercise(i.exerciseId)!!.type }
            assertEquals(ExType.WARMUP, types.first()); assertEquals(ExType.STRETCH, types.last())
        }
    }

    @Test fun jsonRoundTrip() {
        val d = Seed.initial()
        val ex = d.exercises.first()
        val back = Transfer.parseExercises(Transfer.exerciseToJson(ex)).single()
        assertEquals(ex.name, back.name)
        assertEquals(ex.strain, back.strain)
        val r = d.routines.first()
        val rb = Transfer.parseRoutine(d, Transfer.routineToJson(d, r))
        assertEquals(r.items, rb.items)
    }

    @Test(expected = Transfer.ImportError::class)
    fun unknownMuscleRejected() {
        Transfer.parseExercises("""{"name":"X","muscles":{"not_a_muscle":50}}""")
    }

    @Test fun legacyIdsSplitOnImport() {
        val ex = Transfer.parseExercises("""{"name":"Squat","muscles":{"quads":40,"Glutes":20,"hamstrings":30,"vl":10}}""").single()
        assertEquals(mapOf("rf" to 10, "vl" to 20, "vm" to 10, "vi" to 10, "bf" to 10, "st" to 10, "sm" to 10), ex.strain.filterKeys { it != "gmax" && it != "gmed" })
        assertEquals(100, ex.strain.values.sum())
    }

    @Test fun migrationMovesOldIds() {
        val old = AppData(
            exercises = listOf(Exercise("x", "Old", strain = mapOf("triceps" to 90, "pec_mid" to 10))),
            muscles = mapOf("triceps" to MuscleRecord(baseline = 300.0, confirmed = true)),
            injuries = mapOf("quads" to Severity.MILD),
        )
        val d = com.fitnesssupernova.data.Migration.migrate(old)
        assertEquals(mapOf("trilong" to 30, "trilat" to 30, "trimed" to 30, "pecs" to 10), d.exercises[0].strain)
        assertEquals(100.0, d.muscles["trimed"]!!.baseline, 1e-6)
        assertEquals(Severity.MILD, d.injuries["vi"])
        assertTrue(d.muscles.keys.all { MuscleCatalog.get(it) != null })
    }

    @Test fun setCreditIsRelativeToBiggestShare() {
        val squat = Seed.exercises.first { it.name == "Back squat" }
        val sets = Engine.entryEffSets(lift(squat, DoneSet(5, 100.0), DoneSet(5, 100.0)), squat)
        assertEquals(2.0, sets["vl"]!!, 1e-6)   // a quad head counts fully
        assertEquals(2.0, sets["gmax"]!!, 1e-6)
        assertEquals(1.0, sets["rf"]!!, 1e-6)   // helper
        assertEquals(null, sets["bf"])          // 2 % share: no credit
        assertTrue(Engine.isCompound(squat))
        assertFalse(Engine.isCompound(Seed.exercises.first { it.name == "Triceps pushdown" }))
    }

    @Test fun seedUsesCatalogIds() {
        Seed.exercises.forEach { ex ->
            assertTrue(ex.name, ex.strain.keys.all { MuscleCatalog.get(it) != null })
            assertEquals(ex.name, 100, ex.strain.values.sum())
        }
    }

    @Test fun promptsMentionCatalog() {
        assertTrue(Transfer.exercisePrompt(emptyList()).contains("pecs"))
        assertTrue(Transfer.routinePrompt(Seed.initial()).contains("Bench press"))
    }
}
