package com.fitnesssupernova.avatar

import com.fitnesssupernova.anim.AvatarMotion
import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.Presets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream

/** The app's movements played by the native engine: the figure rests where the app's body rested, and nothing goes wrong. */
class NativeMotionTest {
    private val sim by lazy {
        val st = Json.parseToJsonElement(File("src/main/assets/avatar/sim.json").readText()).jsonObject
        val meta = AvatarMeta.parse(File("src/main/assets/avatar/native.json").readText())
        val body = Fsnb(ByteBuffer.wrap(GZIPInputStream(File("src/main/assets/avatar/body.bin.gz").inputStream()).use { it.readBytes() }))
        val bj = body.ints("skin", "bJ")
        AvatarSim(st, meta, body.floatArray("skin", "O0"), IntArray(bj.capacity()) { bj.get(it) }, body.floatArray("skin", "bW"), FloatArray(0))
    }

    private fun play(name: String, check: (AvatarSim, Double) -> Unit) {
        val b = Baker.bake(Presets.all.getValue(name), emptyMap())
        val m = Mot.parse(AvatarMotion.json(b, name))
        sim.setMotion(null); sim.setMotion(m)
        val T = m.frames / m.fps
        for (k in 0 until 8) {
            val t = T * k / 8
            val moving = sim.motionPose(t * m.speed); sim.step(1 / 30.0, moving, k == 0); sim.propUpdate()
            val f = sim.frame()
            for ((n, a) in listOf("BM" to f.BM, "GRID" to f.GRID, "DEL" to f.DEL, "X" to f.X)) assertTrue("$name $n finite at $t", a.all { it.isFinite() })
            check(sim, t)
        }
        sim.setMotion(null)
    }

    @Test fun standingHoldsItselfUp() {
        sim.setMotion(null)
        sim.restFrame()
        val most = sim.fb.ACTV.max()
        assertTrue("standing takes little effort: $most", most < .2)
    }

    private fun lowestSole(s: AvatarSim) = minOf(s.anch("footL")!![1], s.anch("footR")!![1])

    @Test fun squatKeepsTheFeetOnTheFloor() = play("Squat") { s, t ->
        val y = lowestSole(s)
        assertTrue("feet at $y at $t", y in -.03..0.06)
    }

    @Test fun benchPressLiesOnTheBench() = play("Bench press") { s, t ->
        val y = s.sk.JP[s.sk.bi["pelvis"]!!][1]
        assertTrue("pelvis at $y at $t", y in .4..0.8)
        assertTrue("bench drawn", (s.props?.nv ?: 0) > 0)
    }

    @Test fun dipsHangFromTheBars() = play("Dips") { s, t ->
        assertTrue("feet at ${lowestSole(s)} at $t", lowestSole(s) > .03)
    }

    @Test fun curlHoldsTheDumbbells() {
        var bic = 0f
        play("Biceps curl") { s, t ->
            assertTrue("weights in the hands", s.sk.kgL > 0 || s.sk.kgR > 0)
            bic = maxOf(bic, s.fb.rows.filter { it.id == "bic" }.maxOf { s.fb.ACTV[it.i] })
            assertTrue("feet at ${lowestSole(s)} at $t", lowestSole(s) in -.03..0.06)
        }
        assertTrue("the biceps work: $bic", bic > .3)
    }
}
