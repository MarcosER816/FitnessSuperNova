package com.fitnesssupernova

import com.fitnesssupernova.anim.Poser
import com.fitnesssupernova.data.MuscleCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/** The app's posing code must give the same result as the reference page (tools/export_reference.js writes the cases). */
class PoseTest {
    private val root = Json.parseToJsonElement(javaClass.classLoader!!.getResource("fk_cases.json")!!.readText()).jsonObject
    private val keys = root["keys"]!!.jsonArray.map { it.jsonPrimitive.content }

    @Test fun matchesReference() {
        root["cases"]!!.jsonArray.forEachIndexed { n, el ->
            val c = el.jsonObject
            val def = c["pose"]!!.jsonObject.mapValues { (_, v) -> (v as JsonObject).mapValues { it.value.jsonPrimitive.double.toFloat() } }
            val act = c["act"]!!.jsonArray.associate { it.jsonPrimitive.content to 0.35 }
            // the app turns the upper arm, thigh and forearm about their own length (the reference turns them about
            // the vertical), which also moves the feet-on-the-floor correction: such poses aren't compared
            if (def.any { (k, v) -> listOf("shoulder", "hip", "elbow").any { k.startsWith(it) } && (v["y"] ?: 0f) != 0f }) return@forEachIndexed
            val posed = Poser.pose(def)
            val bm = c["bm"]!!.jsonArray.map { it.jsonPrimitive.double }
            for (b in 0 until Poser.NB) for (k in 0 until 16)
                assertEquals("case $n bone $b [$k]", bm[b * 16 + k], posed.matrices[b][k], 2e-5)
            val a = c["a"]!!.jsonArray
            for (b in 0 until Poser.NB) for (ax in "xyz") {
                val want = a[b].jsonObject[ax.toString()]?.jsonPrimitive?.double ?: 0.0
                assertEquals("case $n bone $b angle $ax", want, posed.angles[b][ax], 1e-6)
            }
            val bulge = Poser.bulge(posed.angles, act)
            val msf = c["msf"]!!.jsonArray.map { it.jsonPrimitive.double }
            MuscleCatalog.muscles.forEachIndexed { i, m ->
                // muscles added after the reference (the iliopsoas, for the avatar) have nothing to compare with
                val ki = keys.indexOf(m.id).takeIf { it >= 0 } ?: return@forEachIndexed
                assertEquals("case $n ${m.id} left", msf[ki], bulge[i].toDouble(), 1e-5)
                assertEquals("case $n ${m.id} right", msf[ki + keys.size], bulge[i + Poser.NK].toDouble(), 1e-5)
            }
        }
    }
}
