package com.fitnesssupernova.camera

import com.fitnesssupernova.anim.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/** The camera's rep counter on made-up joint angles: what the camera would measure at 20 images a second. */
class RepCounterTest {
    private val fps = 20.0
    private val rnd = Random(7)

    /**
     * [reps] reps of [joint] between [start] and [far] degrees, [period] seconds each, after [still] seconds at the start;
     * other joints hold still; every angle gets ±[noise]° of jitter. [visible] says which angles the camera sees at t.
     */
    private fun run(c: RepCounter, joint: Set<JointAngle>, start: Double, far: Double, reps: Int, period: Double = 2.4,
                    still: Double = 1.5, noise: Double = 3.0, tail: Double = 1.5, visible: (JointAngle, Double) -> Boolean = { _, _ -> true }): Int {
        val total = still + reps * period + tail
        var t = 0.0
        while (t < total) {
            val u = ((t - still) / period).coerceIn(0.0, reps.toDouble())
            val moving = start + (far - start) * (1 - cos(2 * PI * u)) / 2
            c.update(t, JointAngle.entries.associateWith { a ->
                if (!visible(a, t)) null
                else (if (a in joint) moving else 150.0) + (rnd.nextDouble() * 2 - 1) * noise
            })
            t += 1 / fps
        }
        return c.reps
    }

    @Test fun countsCurls() {
        val c = RepCounter.forMovement(Presets.all.getValue("Biceps curl"))
        assertEquals(8, run(c, setOf(JointAngle.ELBOW_L, JointAngle.ELBOW_R), 170.0, 45.0, 8))
        assertEquals("elbow", c.active?.joint)
    }

    @Test fun countsSquatsWithoutAMovement() {
        val c = RepCounter()
        assertEquals(5, run(c, setOf(JointAngle.KNEE_L, JointAngle.KNEE_R, JointAngle.HIP_L, JointAngle.HIP_R), 175.0, 70.0, 5, period = 3.0))
    }

    @Test fun countsLateralRaisesAtTheShoulder() {
        val c = RepCounter.forMovement(Presets.all.getValue("Lateral raise"))
        assertEquals(6, run(c, setOf(JointAngle.SHOULDER_L, JointAngle.SHOULDER_R), 12.0, 88.0, 6))
        assertEquals("shoulder", c.active?.joint)
    }

    @Test fun fastRepsCount() {
        assertEquals(10, run(RepCounter(), setOf(JointAngle.ELBOW_R), 160.0, 60.0, 10, period = 1.0))
    }

    @Test fun jitterAndSmallMovesCountNothing() {
        assertEquals(0, run(RepCounter(), setOf(JointAngle.ELBOW_L), 150.0, 135.0, 6, noise = 6.0))
        assertEquals(0, run(RepCounter(), emptySet(), 0.0, 0.0, 0, still = 8.0, noise = 8.0))
    }

    @Test fun keepsCountingWhenOneSideHides() {
        // turned side-on halfway: the camera loses the left elbow and sees the right one
        val c = RepCounter.forMovement(Presets.all.getValue("Biceps curl"))
        val n = run(c, setOf(JointAngle.ELBOW_L, JointAngle.ELBOW_R), 170.0, 45.0, 8) { a, t ->
            if (t < 8) a != JointAngle.ELBOW_R else a != JointAngle.ELBOW_L
        }
        assertTrue("counted $n of 8", n in 7..8)
    }

    @Test fun watchesWhatTheMovementMoves() {
        val squat = RepCounter.forMovement(Presets.all.getValue("Squat"))
        // the squat's arms hold the bar: a waving arm is not a rep
        assertEquals(0, run(squat, setOf(JointAngle.ELBOW_L), 170.0, 40.0, 5))
    }
}
