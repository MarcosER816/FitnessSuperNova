package com.fitnesssupernova

import com.fitnesssupernova.anim.MovementGuide
import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.anim.Props
import com.fitnesssupernova.anim.Skeleton
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.SUPPORT_FEET
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.Transfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementGuideTest {
    @Test fun guideCoversEverything() {
        val g = MovementGuide.guide()
        Skeleton.joints.keys.forEach { assertTrue(it, g.contains("- $it")) }
        Props.labels.keys.forEach { assertTrue(it, g.contains("- $it:")) }
        listOf("feet", "bench", "seat", "floor", "hang").forEach { assertTrue(it, g.contains("- $it:")) }
        // the examples in the guide load back exactly
        g.lines().filter { it.startsWith("Squat: ") || it.startsWith("Bench press: ") }.forEach { line ->
            val name = line.substringBefore(": ")
            assertEquals(Presets.all.getValue(name).copy(preset = null), MovementGuide.check(line.substringAfter(": ")).movement)
        }
        // the prompts carry it
        assertTrue(Transfer.exercisePrompt(emptyList()).contains("How to write the 3D movement"))
        assertTrue(Transfer.movementPrompt(Exercise("x", "Hip thrust", strain = mapOf("gmax" to 60))).contains("Exercise: Hip thrust"))
    }

    @Test fun everyPresetRoundTrips() {
        Presets.all.forEach { (name, m) ->
            val c = MovementGuide.check(MovementGuide.compact(m))
            assertEquals(name, m.copy(preset = null, seconds = c.movement.seconds), c.movement)
            assertTrue(name + c.notes, c.notes.none { !it.startsWith("tip:") })
        }
    }

    @Test fun cleansWhatAnAiWrites() {
        val c = MovementGuide.check("""```json
            {"movement": {"keys": [{"elbow": {"x": 5}, "elbowL": {"x": 200}, "tail": {"x": 3}, "knee": {"q": 4}},
                                   {"shoulderR": {"z": 90}, "body": {"x": 30}}],
             "moves": [1], "holds": [0.2, 0.4, 9], "support": "rope", "props": ["dumbbells", "trap_bar"], "viewYaw": 9}}
            ```""")
        val m = c.movement
        assertEquals(2, m.keys.size)
        assertEquals(mapOf("x" to 5f), m.keys[0]["elbow"])
        assertEquals(145f, m.keys[0]["elbowL"]!!["x"]) // clipped to the elbow's range
        assertTrue("tail" !in m.keys[0] && "knee" !in m.keys[0])
        assertEquals(listOf(1f, m.seconds / 2), m.moves) // padded to one per pose
        assertEquals(listOf(.2f, .4f), m.holds)
        assertEquals(SUPPORT_FEET, m.support)
        assertEquals(listOf("dumbbells"), m.props)
        assertEquals(3.2f, m.viewYaw)
        listOf("tail", "q", "200", "rope", "trap_bar", "body").forEach { w -> assertTrue("$w in ${c.notes}", c.notes.any { it.contains(w) }) }
    }

    @Test fun exerciseImportKeepsTheMovement() {
        val ex = Transfer.parseExercises("""{"name": "Chin-up", "type": "Weights", "muscles": {"lat": 50, "bic": 50},
            "movement": {"keys": [{"shoulder": {"z": 165}}, {"shoulder": {"z": 45}, "elbow": {"x": 125}}], "support": "hang", "props": ["bar"]}}""").single()
        assertEquals(SUPPORT_HANG, ex.movement!!.support)
        assertEquals(2, ex.movement!!.keys.size)
    }
}
