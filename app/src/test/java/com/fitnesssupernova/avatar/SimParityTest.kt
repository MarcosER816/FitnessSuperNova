package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/**
 * The app's port of the skeleton and the fibers against the generator page itself: tools/export_native.js dumps what the page
 * computes for a few bodies and poses (app/src/test/resources/native), and the port must come out the same.
 */
class SimParityTest {
    private val st by lazy { Json.parseToJsonElement(File("src/main/assets/avatar/sim.json").readText()).jsonObject }

    private class Scene(val name: String, val meta: JsonObject, val arr: Fsnb)
    private val scenes by lazy { Json.parseToJsonElement(File("../tools/native_scenes/parity.json").readText()).jsonObject }

    private val body by lazy { Fsnb(java.nio.ByteBuffer.wrap(java.util.zip.GZIPInputStream(File("src/main/assets/avatar/body.bin.gz").inputStream()).use { it.readBytes() })) }
    private val meta by lazy { AvatarMeta.parse(File("src/main/assets/avatar/native.json").readText()) }

    private fun scene(name: String): Scene {
        val dir = File("src/test/resources/native")
        return Scene(name, Json.parseToJsonElement(File(dir, "$name.json").readText()).jsonObject, Fsnb.of(File(dir, "$name.bin").readBytes()))
    }

    /** the port posed as the scene: its build, its angles, no collisions, effort or jiggle */
    private fun run(s: Scene): Fibers {
        val sk = Skeleton(st)
        val fb = Fibers(st, sk)
        val b = s.meta["build"]!!.jsonObject
        fb.build.fem = b.d("fem"); fb.build.bust = b.d("bust"); fb.build.mass = b.d("mass"); fb.build.fat = b.d("fat"); fb.build.place = b.d("place")
        for ((k, v) in b["reg"]!!.jsonObject) fb.build.reg[k] = v.jsonPrimitive.double
        for ((k, v) in b["fr"]!!.jsonObject) fb.build.fr[k] = v.jsonPrimitive.double
        fb.rebase()
        fb.restWidths()
        for ((i, e) in s.meta["bones"]!!.jsonArray.withIndex()) {
            val a = e.jsonObject["a"]!!.jsonObject
            fun g(k: String) = a[k]?.jsonPrimitive?.double ?: 0.0
            sk.bones[i].a = Ang(g("x"), g("y"), g("z"), g("g"))
            sk.bones[i].bend = 0.0
        }
        val kg = scenes[s.name]!!.jsonObject["kg"]?.jsonPrimitive?.double ?: 0.0
        sk.kgL = kg; sk.kgR = kg; fb.gripScale()
        sk.solveFK(); sk.plantToes(); fb.solveFibers()
        fb.ACTV.fill(0f)
        fb.buildGrid()
        return fb
    }

    /** the same through AvatarSim, with the skin's CPU half */
    private fun runSim(s: Scene): AvatarSim {
        val bj = body.ints("skin", "bJ")
        val sim = AvatarSim(st, meta, body.floatArray("skin", "O0"), IntArray(bj.capacity()) { bj.get(it) }, body.floatArray("skin", "bW"), FloatArray(0))
        val b = s.meta["build"]!!.jsonObject
        val av = """{"b":$b,"tone":${s.meta["opt"]!!.jsonObject["tone"]}}"""
        sim.applySaved(av)
        sim.layer = s.meta["opt"]!!.jsonObject["layer"]!!.jsonPrimitive.content
        for ((i, e) in s.meta["bones"]!!.jsonArray.withIndex()) {
            val a = e.jsonObject["a"]!!.jsonObject
            fun g(k: String) = a[k]?.jsonPrimitive?.double ?: 0.0
            sim.sk.bones[i].a = Ang(g("x"), g("y"), g("z"), g("g")); sim.sk.bones[i].bend = 0.0
        }
        val sc = scenes[s.name]!!.jsonObject
        val kg = sc["kg"]?.jsonPrimitive?.double ?: 0.0
        sim.handKg = kg; sim.sk.kgL = kg; sim.sk.kgR = kg; sim.fb.gripScale()
        sim.fb.glideOn = false
        sim.sk.solveFK()
        val range = sc["range"]?.jsonPrimitive?.content == "true"
        val uL = if (range) sim.range.resolveLegs() else null; val uA = if (range) sim.range.resolveArms() else null
        sim.sk.plantToes(); sim.fb.solveFibers()
        sim.fb.ACTV.fill(0f)
        sim.fb.buildGrid(); sim.skinCpu()
        sc["effort"]?.jsonPrimitive?.int?.let { n -> sim.effort.solveEffort(n) }
        if (range) assertTrue("${s.name}: arms and legs had to give way", uA != null && uL != null)
        uA?.invoke(); uL?.invoke()
        return sim
    }

    private fun worst(a: FloatArray, b: FloatArray): Pair<Double, Int> {
        var w = 0.0; var at = -1
        for (i in a.indices) { val d = abs(a[i] - b[i].toDouble()); if (d > w || d.isNaN()) { w = d; at = i } }
        return w to at
    }

    private fun check(name: String) {
        val s = scene(name)
        val sim = runSim(s)
        val fb = sim.fb
        val out = StringBuilder()
        var ok = true
        fun cmp2(k: String, mine: FloatArray, ref: FloatArray) {
            val (w, _) = worst(mine, ref)
            if (mine.size != ref.size || !(w <= 1e-6)) { ok = false; out.append("$name $k ${mine.toList()} vs ${ref.toList()}\n") }
        }
        fun cmp(k: String, mine: FloatArray, tol: Double) {
            val ref = s.arr.floatArray("d", k)
            assertTrue("$name $k size ${mine.size} vs ${ref.size}", mine.size == ref.size)
            val (w, at) = worst(mine, ref)
            out.append("$name $k worst ${"%.3g".format(w)} at $at\n")
            if (!(w <= tol)) ok = false
        }
        cmp("BM", fb.sk.BM, 2e-5)
        cmp("X", fb.X, 2e-4)
        cmp("XN", fb.XN, 2e-3)
        cmp("GRID", fb.GRID, 5e-4)
        cmp("STR", fb.STR, 2e-3)
        cmp("DEL", sim.DEL, 5e-4)
        cmp("FAT", sim.FAT, 5e-4)
        cmp("EFF", sim.effort.EFF, 2e-3)
        // the skin passes' settings
        val U = sim.skinU(); val R = AvatarMeta.skinU(s.meta["skinU"]!!.jsonObject)
        for ((k, a, b) in listOf(Triple("uDf", U.uDf, R.uDf), Triple("uFc", U.uFc, R.uFc), Triple("uBust", U.uBust, R.uBust), Triple("uPl", U.uPl, R.uPl), Triple("uBend", U.uBend, R.uBend),
            Triple("uBend2", U.uBend2, R.uBend2), Triple("misc", floatArrayOf(U.uFat, U.uEv, U.uFem, U.uPush, U.uOff), floatArrayOf(R.uFat, R.uEv, R.uFem, R.uPush, R.uOff)))) cmp2("$k", a, b)
        if (U.steps.size != R.steps.size || U.steps.indices.any { !U.steps[it].contentEquals(R.steps[it]) }) { ok = false; out.append("$name steps differ\n") }
        println(out)
        assertTrue(out.toString(), ok)
    }

    @Test fun rest() = check("rest")
    @Test fun pose() = check("pose")
    @Test fun female() = check("fem")
    @Test fun big() = check("big")
    @Test fun femaleFatLayer() = check("femfat")
    @Test fun armsAndLegsGiveWay() = check("cross")
    @Test fun armsGiveWayToTheBust() = check("fcross")
}
