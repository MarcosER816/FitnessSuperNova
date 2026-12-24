package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream

/** The native avatar editor: the panel's commands do what the page's panel does, and its state reads as the page's. */
class NativeEditorTest {
    private val st by lazy { Json.parseToJsonElement(File("src/main/assets/avatar/sim.json").readText()).jsonObject }
    private val sim by lazy {
        val meta = AvatarMeta.parse(File("src/main/assets/avatar/native.json").readText())
        val body = Fsnb(ByteBuffer.wrap(GZIPInputStream(File("src/main/assets/avatar/body.bin.gz").inputStream()).use { it.readBytes() }))
        val bj = body.ints("skin", "bJ")
        AvatarSim(st, meta, body.floatArray("skin", "O0"), IntArray(bj.capacity()) { bj.get(it) }, body.floatArray("skin", "bW"), FloatArray(0))
    }
    private var t = 1000.0
    private fun run(e: AvatarEdit, ms: Double = 800.0) {
        val end = t + ms
        while (t < end) { t += 16; val moved = e.tick(t); sim.step(.016, moved, e.settle); e.settle = false }
        sim.frame()
    }
    private fun state(e: AvatarEdit) = Json.parseToJsonElement(e.state()).jsonObject

    @Test fun bodiesSexAndUndo() {
        val e = AvatarEdit(sim, st); e.open(null); run(e, 50.0)
        e.cmd("body", "Bodybuilder"); run(e)
        assertEquals(95.0, sim.build.mass, 1e-9)
        assertEquals(5.0, sim.build.fat, 1e-9)
        var s = state(e)
        assertEquals("Bodybuilder", s["body"]!!.jsonPrimitive.content)
        assertTrue(s["undo"]!!.jsonPrimitive.boolean)
        e.cmd("sex", "f"); run(e)
        assertEquals(1.0, sim.build.fem, 1e-9)
        assertEquals(178.0 - 13, sim.build.fr["height"]!!, 1e-9)
        s = state(e)
        assertTrue(s["fem"]!!.jsonPrimitive.boolean)
        assertTrue("bust slider shows", !s["sl"]!!.jsonObject["bust"]!!.jsonObject["h"]!!.jsonPrimitive.boolean)
        e.cmd("undo"); run(e)
        assertEquals(0.0, sim.build.fem, 1e-9)
        e.cmd("sl", mapOf("id" to "mass", "v" to 30, "first" to true)); run(e, 50.0)
        assertEquals(30.0, sim.build.mass, 1e-9)
        assertTrue(e.savedNow().contains("\"mass\":30"))
    }

    @Test fun jointsStopWhereTheBodyDoes() {
        val e = AvatarEdit(sim, st); e.open(null)
        e.cmd("rest"); run(e)
        e.cmd("joint", sim.sk.bi["kneeL"]!!)
        e.cmd("sl", mapOf("id" to "j-x", "v" to 150)); run(e, 50.0)
        val s = state(e)
        assertEquals("the knee stops where the front of the thigh is at full stretch", 135.0, sim.sk.bone("kneeL").a.x, 1e-9)
        assertTrue("and says why: ${s["why"]}", s["why"]!!.jsonPrimitive.content.contains("front of the thigh"))
        assertEquals("mirrored", sim.sk.bone("kneeL").a.x, sim.sk.bone("kneeR").a.x, 1e-9)
        e.cmd("joint", sim.sk.bi["elbowL"]!!)
        assertEquals(listOf("j-x", "j-y"), state(e)["axes"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test fun posesMovesAndMuscles() {
        val e = AvatarEdit(sim, st); e.open(null)
        e.cmd("pose", "Double biceps"); run(e)
        assertEquals(122.0, sim.sk.bone("elbowL").a.x, 1e-6)
        e.cmd("move", "Biceps curl"); run(e, 1500.0)
        var s = state(e)
        assertEquals("Biceps curl", s["move"]!!.jsonPrimitive.content)
        assertEquals(9.0, s["sl"]!!.jsonObject["kg"]!!.jsonObject["v"]!!.jsonPrimitive.double, 1e-9)
        e.cmd("tab", "pose")
        s = state(e)
        assertEquals(5, s["top"]!!.jsonArray.size)
        e.cmd("move", "Biceps curl"); run(e)
        e.cmd("select", "bic")
        s = state(e)
        val sel = s["sel"]!!.jsonObject
        assertEquals("Biceps brachii", sel["name"]!!.jsonPrimitive.content)
        assertTrue(sel["own"]!!.jsonPrimitive.boolean)
        e.cmd("best"); run(e)
        assertTrue("flexed", state(e)["held"]!!.jsonArray.isNotEmpty())
        assertEquals(128.0, sim.sk.bone("elbowL").a.x, 1e-6)
        e.cmd("relax"); e.cmd("hide"); s = state(e)
        assertEquals(1, s["hidden"]!!.jsonPrimitive.int)
        e.cmd("showAll"); e.cmd("group", "Core")
        assertTrue(state(e)["sel"]!!.jsonObject["group"]!!.jsonPrimitive.content.endsWith("muscles"))
        val cat = Json.parseToJsonElement(e.catalog()).jsonObject
        assertTrue(cat["groups"]!!.jsonArray.size >= 10)
        assertTrue(cat["joints"]!!.jsonArray.any { it.jsonArray[1].jsonPrimitive.content == "Left elbow" })
    }
}
