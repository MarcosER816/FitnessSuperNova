package com.fitnesssupernova

import com.fitnesssupernova.anim.AvatarMotion
import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.Poser
import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.anim.Skeleton
import com.fitnesssupernova.anim.Stage
import com.fitnesssupernova.data.DATA_VERSION
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.Seed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MotionTest {
    private fun idx(id: String) = MuscleCatalog.indexOf(id)

    @Test fun everySeedExerciseHasAMovement() {
        Seed.initial().exercises.forEach { assertNotNull(it.name, it.movement) }
    }

    /** frame index at [t] seconds into the loop */
    private fun frameAt(b: Baked, t: Double) = Math.round(t * b.fps).toInt() % b.frames

    @Test fun presetsBakeAndLoop() {
        Presets.all.forEach { (name, m) ->
            val b = Baker.bake(m, emptyMap())
            val want = if (m.keys.size <= 1) 1 else Math.round(m.loopSeconds * Baked.FPS)
            assertEquals(name, want, b.frames)
            assertEquals(name, b.frames * b.pieces.size * 12, b.propRows.size)
            assertEquals(name, m.props.isNotEmpty(), b.pieces.isNotEmpty())
            assertTrue(name, b.rows.all { it.isFinite() } && b.bulge.all { it.isFinite() } && b.propRows.all { it.isFinite() } && b.view.all { it.isFinite() })
            assertEquals(name, name, m.preset)
        }
    }

    @Test fun squatStartsStandingAndBendsTheKnees() {
        val m = Presets.all.getValue("Squat (bodyweight)")
        val b = Baker.bake(m, emptyMap())
        // frame 0 = standing: every bone matrix is the identity
        for (bone in 0 until Poser.NB) for (r in 0 until 3) for (c in 0 until 4)
            assertEquals(if (r == c) 1f else 0f, b.rows[bone * 12 + r * 4 + c], 1e-5f)
        // after the pause at the top and the way down: bottom of the squat, quads stretched (negative)
        val bottom = frameAt(b, (m.holdTime(0) + m.moveTime(0) + m.holdTime(1) / 2).toDouble())
        val nm = Poser.NK * 2
        assertEquals(-115.0 / 200 * .32, b.bulge[bottom * nm + idx("vl")].toDouble(), 1e-4) // reference: vl = -knee/200, stretched × 0.32
        assertTrue(b.bulge[bottom * nm + idx("vl")] == b.bulge[bottom * nm + Poser.NK + idx("vl")]) // both sides alike
    }

    @Test fun tempoHoldsAndMoves() {
        val m = Presets.all.getValue("Biceps curl")
        // lifting is faster than lowering, and the top is held
        assertTrue(m.moveTime(0) < m.moveTime(1))
        val top = m.holdTime(0) + m.moveTime(0)
        assertEquals(135f, Baker.poseAt(m, top + .01)["elbow"]!!["x"]!!, 1e-3f)
        assertEquals(135f, Baker.poseAt(m, top + m.holdTime(1) - .01)["elbow"]!!["x"]!!, 1e-3f)
        assertEquals(5f, Baker.poseAt(m, m.loopSeconds - .001)["elbow"]!!["x"]!!, .1f)
    }

    @Test fun workingMusclesBulgeMoreAndMostWhenContracted() {
        val curl = Seed.initial().exercises.first { it.id == "seed_curl" }
        val m = curl.movement!!
        val b = Baker.bake(m, Baker.effort(curl))
        val plain = Baker.bake(m, emptyMap())
        val top = frameAt(b, (m.holdTime(0) + m.moveTime(0) + m.holdTime(1) / 2).toDouble())
        val nm = Poser.NK * 2
        val k = idx("bic")
        assertTrue(b.bulge[top * nm + k] > plain.bulge[top * nm + k])
        assertTrue(plain.bulge[top * nm + k] > 0.5f) // elbow bent 135°: biceps short
        // the effort follows the rep: at the bottom (biceps long) it eases off to well under the flat 0.35
        assertTrue(b.bulge[k] - plain.bulge[k] < .85f * .35f * .5f)
        assertTrue(b.bulge[k] - plain.bulge[k] > 0f)
    }

    @Test fun oneArmRowMovesOnlyTheLeftArm() {
        val m = Presets.all.getValue("One-arm row")
        val b = Baker.bake(m, emptyMap())
        val nm = Poser.NK * 2
        val top = frameAt(b, (m.holdTime(0) + m.moveTime(0) + m.holdTime(1) / 2).toDouble())
        // neutral (hammer) grip: the biceps shortens less than with palms up, but clearly more than the idle right arm
        assertTrue(b.bulge[top * nm + idx("bic")] > b.bulge[top * nm + Poser.NK + idx("bic")] + 0.15f)
    }

    private fun pelvisY(b: Baked, f: Int) = ((f * b.nb + Skeleton.index.getValue("pelvis")) * 12).let { b.rows[it + 5] * .93f + b.rows[it + 7] } // row 1 · (0, .93, 0, 1)

    @Test fun benchPressLiesOnTheBench() {
        val b = Baker.bake(Presets.all.getValue("Bench press"), emptyMap())
        // pelvis about a body-half above the bench top, not standing (0.93)
        val y = pelvisY(b, 0)
        assertTrue("pelvis at $y", y in (Stage.BENCH_TOP + .05).toFloat()..(Stage.BENCH_TOP + .25).toFloat())
    }

    private fun worldY(b: Baked, f: Int, bone: String, p: FloatArray) =
        ((f * b.nb + Skeleton.index.getValue(bone)) * 12).let { b.rows[it + 4] * p[0] + b.rows[it + 5] * p[1] + b.rows[it + 6] * p[2] + b.rows[it + 7] }

    @Test fun cableCrunchKneelsOnTheFloor() {
        val b = Baker.bake(Presets.all.getValue("Cable crunch"), emptyMap())
        val knee = Skeleton.bones[Skeleton.index.getValue("kneeL")]
        for (f in 0 until b.frames) {
            // knees and ankles rest on the mat instead of the body floating on its toes
            val k = worldY(b, f, "kneeL", knee.p)
            val a = worldY(b, f, "kneeL", knee.end!!)
            assertTrue("knee at $k", k in 0f..0.15f)
            assertTrue("ankle at $a", a in 0f..0.15f)
            assertTrue(pelvisY(b, f) > k + .3f)
        }
    }

    @Test fun inclineBenchSeatsTheHipsAndDrawsABackPad() {
        val m = Presets.all.getValue("Incline dumbbell press")
        val fr = Baker.frames(m)
        assertTrue(Stage.trunkIncline(fr.placed[0]) in 30.0..60.0)
        // the hips sit on the seat (pad top 45 cm): lowest hip point near it
        val hip = Stage.points.filter { it.kind == Stage.SEAT }.minOf { Stage.pt(fr.placed[0], it)[1] - it.r }
        assertEquals(Stage.BENCH_TOP, hip, .02)
        val b = Baker.bake(m, emptyMap())
        assertTrue(b.pieces.size >= 4) // seat, its post, back pad, dumbbells
    }

    @Test fun hipThrustKeepsTheShouldersOnTheBenchAndTheFeetDown() {
        val m = Presets.all.getValue("Hip thrust")
        val fr = Baker.frames(m)
        val top = Baker.poseFrame(m, fr.placed.size, 1)
        for (f in listOf(0, top)) {
            val back = minOf(Stage.pt(fr.placed[f], Stage.points[2])[1] - Stage.points[2].r, Stage.pt(fr.placed[f], Stage.points[3])[1] - Stage.points[3].r)
            assertEquals("frame $f", Stage.BENCH_TOP, back, .04)
            assertEquals(0.0, Stage.lowestAll(fr.placed[f]), .03)
        }
        // the hips rise to the top
        assertTrue(pelvisY(Baker.bake(m, emptyMap()), top) > pelvisY(Baker.bake(m, emptyMap()), 0) + .15f)
    }

    @Test fun dipsHoldTheHandsOnTheBarsAndTheFeetUp() {
        val m = Presets.all.getValue("Dips")
        val fr = Baker.frames(m)
        val g0 = Stage.grip(fr.placed[0], "L")
        for (ms in fr.placed) {
            assertEquals(g0[1], Stage.grip(ms, "L")[1], .01)
            assertTrue(Stage.lowestAll(ms) > .05)
        }
        val b = Baker.bake(m, emptyMap())
        assertTrue(pelvisY(b, Baker.poseFrame(m, b.frames, 1)) < pelvisY(b, 0) - .15f)
    }

    @Test fun cableOnePulleySitsWhereTheCableStarts() {
        val m = Presets.all.getValue("One-arm cable lateral raise")
        val fr = Baker.frames(m)
        val pu = com.fitnesssupernova.anim.Props.loads(m, fr.placed)[0].pulley!!
        // a lateral raise with the left arm pulls from a low pulley on the right side
        assertTrue(pu.toList().toString(), pu[0] < 0.1 && pu[1] < .6)
    }

    @Test fun floorBodiesRestOnSeveralPoints() {
        // a plank rests on forearms and toes, a side plank on the forearm and feet: nothing hangs off one point
        for (name in listOf("Plank", "Side plank", "Push-up")) {
            val ms = Baker.frames(Presets.all.getValue(name)).placed[0]
            val touching = Stage.points.filter { Stage.pt(ms, it)[1] - it.r < .03 }.map { Stage.pt(ms, it) }
            val spread = touching.maxOf { a -> touching.maxOf { b -> kotlin.math.hypot(a[0] - b[0], a[2] - b[2]) } }
            assertTrue("$name spread $spread", spread > .8)
        }
    }

    @Test fun bikeSaddleKeepsTheFeetOffTheFloor() {
        val m = Presets.all.getValue("Cycling")
        val fr = Baker.frames(m)
        for (ms in fr.placed) assertTrue(Stage.lowestAll(ms) > .08)
        assertTrue(Baker.bake(m, emptyMap()).grip.all { it > 0f })
    }

    @Test fun barbellAndCableHandsGrip() {
        assertTrue(Baker.bake(Presets.all.getValue("Bench press"), emptyMap()).grip.all { it > 0f })
        assertTrue(Baker.bake(Presets.all.getValue("Triceps pushdown"), emptyMap()).grip.all { it > 0f })
        val run = Baker.bake(Presets.all.getValue("Run"), emptyMap())
        assertTrue(run.grip.all { it == 0f })
        // the grip survives the baked file
        val g = Baker.bake(Presets.all.getValue("Deadlift"), emptyMap())
        val f = java.io.File.createTempFile("grip", ".bin").apply { deleteOnExit() }
        Baked.write(f, 7, g)
        assertTrue(Baked.read(f)!!.second.grip.contentEquals(g.grip))
    }

    @Test fun pullUpRisesAndKeepsFeetOffTheFloor() {
        val m = Presets.all.getValue("Pull-up")
        val b = Baker.bake(m, emptyMap())
        val top = frameAt(b, (m.holdTime(0) + m.moveTime(0) + m.holdTime(1) / 2).toDouble())
        assertTrue(pelvisY(b, top) > pelvisY(b, 0) + .25f)
        assertTrue(pelvisY(b, 0) > 1.0f)
    }

    @Test fun cablesFollowTheHands() {
        listOf("Cable curl", "Triceps pushdown", "Cable crossover").forEach { name ->
            val b = Baker.bake(Presets.all.getValue(name), emptyMap())
            val np = b.pieces.size
            // some piece (cable or handle) moves between frames, the column does not
            val moving = (0 until np).count { i -> (0 until 12).any { c -> kotlin.math.abs(b.propRows[i * 12 + c] - b.propRows[((b.frames / 2) * np + i) * 12 + c]) > 1e-3 } }
            assertTrue(name, moving in 1 until np)
        }
    }

    @Test fun startersGetTheNewMovementsOnce() {
        val old = Seed.initial().exercises.map { if (it.id == "seed_bench") it.copy(movement = Movement(listOf(emptyMap()))) else it }
        // data from before presets were tracked: replaced
        assertEquals("Bench press", Seed.withMovements(old, 1).first { it.id == "seed_bench" }.movement!!.preset)
        // edited by the user since: kept
        assertEquals(null, Seed.withMovements(old, DATA_VERSION).first { it.id == "seed_bench" }.movement!!.preset)
    }

    @Test fun olderDataGetsTheNewStartersOnce() {
        val old = Seed.initial().exercises.filter { it.id != "seed_chinup" && it.id != "seed_pushup" }
            .map { if (it.id == "seed_preacher") it.copy(id = "mine", name = "PREACHER CURL") else it }
        val added = Seed.withNewStarters(old, 2)
        assertTrue(added.any { it.id == "seed_chinup" } && added.any { it.id == "seed_pushup" })
        assertTrue(added.none { it.id == "seed_preacher" }) // the user's own one with that name is kept instead
        assertEquals(old.size, Seed.withNewStarters(old, DATA_VERSION).size)
    }

    @Test fun preacherPadSitsUnderTheUpperArms() {
        val m = Presets.all.getValue("Preacher curl")
        val b = Baker.bake(m, emptyMap())
        assertTrue(b.pieces.size > 6)
        val fr = Baker.frames(m)
        val el = Skeleton.index.getValue("elbowL")
        val e0 = Poser.ap(fr.placed[0][el], Skeleton.bones[el].p)
        val e1 = Poser.ap(fr.placed[Baker.poseFrame(m, fr.placed.size, 1)][el], Skeleton.bones[el].p)
        // the upper arm stays on the pad while the elbow bends
        for (a in 0 until 3) assertEquals(e0[a], e1[a], .04)
    }

    @Test fun bakedFileRoundTrip() {
        val b = Baker.bake(Presets.all.getValue("Bench press"), emptyMap())
        val f = File.createTempFile("motion", ".bin")
        Baked.write(f, 42, b)
        val (key, back) = Baked.read(f)!!
        assertEquals(42, key)
        assertEquals(b.frames, back.frames)
        assertTrue(b.rows.contentEquals(back.rows) && b.bulge.contentEquals(back.bulge) && b.propRows.contentEquals(back.propRows) && b.view.contentEquals(back.view))
        assertEquals(b.pieces.map { it.shape to it.color }, back.pieces.map { it.shape to it.color })
        f.delete()
    }

    /** With MOTION_DIR set, writes every preset's baked loop, and the JSON the avatar plays (tools/avatar_shots.js). */
    @Test fun dumpForPreview() {
        val dir = System.getenv("MOTION_DIR")?.let { File(it).apply { mkdirs() } } ?: return
        val seed = Seed.initial().exercises
        Presets.all.forEach { (name, m) ->
            val ex = seed.firstOrNull { it.movement == m }
            val b = Baker.bake(m, ex?.let { Baker.effort(it) } ?: emptyMap())
            val file = name.replace(Regex("[^A-Za-z0-9]+"), "_")
            Baked.write(File(dir, "$file.bin"), 0, b)
            File(dir, "$file.json").writeText(AvatarMotion.json(b, name, snap = true))
        }
    }

    /** The avatar gets every frame's angles and pelvis, the equipment and the weights, as plain JSON. */
    @Test fun avatarMotionJson() {
        for (name in listOf("Bench press", "Cable crunch", "Pull-up", "Biceps curl")) {
            val m = Presets.all[name] ?: continue
            val b = Baker.bake(m, emptyMap())
            val j = AvatarMotion.json(b, name)
            assertTrue(name, j.startsWith("{") && j.endsWith("}"))
            for (k in listOf("\"A\":[", "\"P\":[", "\"anchor\":", "\"pieces\":[", "\"view\":[")) assertTrue("$name $k", k in j)
            val a = Regex("\"A\":\\[([^\\]]*)]").find(j)!!.groupValues[1].split(',')
            assertEquals(name, b.frames * Skeleton.bones.count { it.type.isNotEmpty() } * 3, a.size)
            assertTrue(name, a.all { it.toDouble().isFinite() })
        }
    }
}
