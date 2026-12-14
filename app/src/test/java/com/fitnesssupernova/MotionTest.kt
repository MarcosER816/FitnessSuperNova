package com.fitnesssupernova

import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.Poser
import com.fitnesssupernova.anim.Presets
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

    @Test fun presetsBakeAndLoop() {
        Presets.all.forEach { (name, m) ->
            val b = Baker.bake(m, emptyMap())
            val want = if (m.keys.size <= 1) 1 else Math.round(m.seconds * Baked.FPS)
            assertEquals(name, want, b.frames)
            assertTrue(name, b.rows.all { it.isFinite() } && b.bulge.all { it.isFinite() })
        }
    }

    @Test fun squatStartsStandingAndBendsTheKnees() {
        val b = Baker.bake(Presets.all.getValue("Squat"), emptyMap())
        // frame 0 = standing: every bone matrix is the identity
        for (bone in 0 until Poser.NB) for (r in 0 until 3) for (c in 0 until 4)
            assertEquals(if (r == c) 1f else 0f, b.rows[bone * 12 + r * 4 + c], 1e-5f)
        // half way = bottom of the squat: quads stretched (negative), hamstrings at the knee bent
        val mid = b.frames / 2
        val nm = Poser.NK * 2
        assertEquals(-115.0 / 200 * .32, b.bulge[mid * nm + idx("vl")].toDouble(), 1e-4) // reference: vl = -knee/200, stretched × 0.32
        assertTrue(b.bulge[mid * nm + idx("vl")] == b.bulge[mid * nm + Poser.NK + idx("vl")]) // both sides alike
    }

    @Test fun workingMusclesBulgeMore() {
        val curl = Seed.initial().exercises.first { it.id == "seed_curl" }
        val b = Baker.bake(curl.movement!!, Baker.effort(curl))
        val plain = Baker.bake(curl.movement!!, emptyMap())
        val top = b.frames / 2
        val nm = Poser.NK * 2
        assertTrue(b.bulge[top * nm + idx("bic")] > plain.bulge[top * nm + idx("bic")])
        assertTrue(plain.bulge[top * nm + idx("bic")] > 0.5f) // elbow bent 130°: biceps short
    }

    @Test fun oneArmRowMovesOnlyTheLeftArm() {
        val b = Baker.bake(Presets.all.getValue("One-arm row"), emptyMap())
        val nm = Poser.NK * 2
        val top = b.frames / 2
        assertTrue(b.bulge[top * nm + idx("bic")] > b.bulge[top * nm + Poser.NK + idx("bic")] + 0.3f)
    }

    @Test fun bakedFileRoundTrip() {
        val b = Baker.bake(Presets.all.getValue("Lateral raise"), emptyMap())
        val f = File.createTempFile("motion", ".bin")
        Baked.write(f, 42, b)
        val (key, back) = Baked.read(f)!!
        assertEquals(42, key)
        assertEquals(b.frames, back.frames)
        assertTrue(b.rows.contentEquals(back.rows) && b.bulge.contentEquals(back.bulge))
        f.delete()
    }

    /** With MOTION_DIR set, writes every preset's baked loop for tools/preview_body.js. */
    @Test fun dumpForPreview() {
        val dir = System.getenv("MOTION_DIR")?.let { File(it).apply { mkdirs() } } ?: return
        val seed = Seed.initial().exercises
        Presets.all.forEach { (name, m) ->
            val ex = seed.firstOrNull { it.movement == m }
            Baked.write(File(dir, name.replace(Regex("[^A-Za-z0-9]+"), "_") + ".bin"), 0, Baker.bake(m, ex?.let { Baker.effort(it) } ?: emptyMap()))
        }
    }
}
