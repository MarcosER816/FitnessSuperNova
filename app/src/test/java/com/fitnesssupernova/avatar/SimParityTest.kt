package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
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

    private class Scene(val meta: JsonObject, val arr: Fsnb)

    private fun scene(name: String): Scene {
        val dir = File("src/test/resources/native")
        return Scene(Json.parseToJsonElement(File(dir, "$name.json").readText()).jsonObject, Fsnb.of(File(dir, "$name.bin").readBytes()))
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
        sk.solveFK(); sk.plantToes(); fb.solveFibers()
        fb.ACTV.fill(0f)
        fb.buildGrid()
        return fb
    }

    private fun worst(a: FloatArray, b: FloatArray): Pair<Double, Int> {
        var w = 0.0; var at = -1
        for (i in a.indices) { val d = abs(a[i] - b[i].toDouble()); if (d > w || d.isNaN()) { w = d; at = i } }
        return w to at
    }

    private fun check(name: String) {
        val s = scene(name)
        val fb = run(s)
        val out = StringBuilder()
        var ok = true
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
        println(out)
        assertTrue(out.toString(), ok)
    }

    @Test fun rest() = check("rest")
    @Test fun pose() = check("pose")
    @Test fun female() = check("fem")
    @Test fun big() = check("big")
}
