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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The app's movements with equipment played by very different avatars: the hands and feet reach what the planning body
 * touched (the floor, a bar, a platform), and nothing of the body goes through the floor or the equipment.
 */
class MotionFitTest {
    private val sim by lazy {
        val st = Json.parseToJsonElement(File("src/main/assets/avatar/sim.json").readText()).jsonObject
        val meta = AvatarMeta.parse(File("src/main/assets/avatar/native.json").readText())
        val body = Fsnb(ByteBuffer.wrap(GZIPInputStream(File("src/main/assets/avatar/body.bin.gz").inputStream()).use { it.readBytes() }))
        val bj = body.ints("skin", "bJ")
        AvatarSim(st, meta, body.floatArray("skin", "O0"), IntArray(bj.capacity()) { bj.get(it) }, body.floatArray("skin", "bW"), FloatArray(0))
    }

    companion object {
        val BODIES = linkedMapOf(
            "standard" to """{"b":{"fem":0,"mass":50,"fat":13,"place":0,"fr":{"height":180,"shoulders":0,"hips":0,"torso":0,"legs":0,"arms":0,"head":0},"reg":{}}}""",
            "tall" to """{"b":{"fem":0,"mass":65,"fat":14,"place":0,"fr":{"height":205,"shoulders":30,"hips":0,"torso":0,"legs":40,"arms":40,"head":0},"reg":{}}}""",
            "short" to """{"b":{"fem":1,"bust":70,"mass":40,"fat":28,"place":40,"fr":{"height":150,"shoulders":-30,"hips":40,"torso":0,"legs":-40,"arms":-40,"head":0},"reg":{"glutes":40}}}""",
            "bodybuilder" to """{"b":{"fem":0,"mass":100,"fat":6,"place":0,"fr":{"height":178,"shoulders":60,"hips":0,"torso":0,"legs":0,"arms":0,"head":0},"reg":{"chest":90,"arms":90,"back":80,"shoulders":80,"thighs":60}}}""",
            "heavy" to """{"b":{"fem":0,"mass":60,"fat":42,"place":40,"fr":{"height":175,"shoulders":0,"hips":20,"torso":0,"legs":0,"arms":0,"head":0},"reg":{}}}""",
        )
    }

    /** distance from [p] to a piece with rows [r] (axes scaled by sizes, then the centre), negative inside */
    private fun pieceDist(box: Boolean, r: DoubleArray, p: DoubleArray): Double {
        val M = arrayOf(doubleArrayOf(r[0], r[1], r[2]), doubleArrayOf(r[4], r[5], r[6]), doubleArrayOf(r[8], r[9], r[10]))
        val d = doubleArrayOf(p[0] - r[3], p[1] - r[7], p[2] - r[11])
        val det = M[0][0] * (M[1][1] * M[2][2] - M[1][2] * M[2][1]) - M[0][1] * (M[1][0] * M[2][2] - M[1][2] * M[2][0]) + M[0][2] * (M[1][0] * M[2][1] - M[1][1] * M[2][0])
        if (abs(det) < 1e-12) return 1e9
        fun col(c: Int) = Array(3) { i -> DoubleArray(3) { k -> if (k == c) d[i] else M[i][k] } }
        fun d3(m: Array<DoubleArray>) = m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])
        val l = DoubleArray(3) { d3(col(it)) / det }
        val axLen = DoubleArray(3) { k -> sqrt(M[0][k] * M[0][k] + M[1][k] * M[1][k] + M[2][k] * M[2][k]) }
        val inside = if (box) (0 until 3).all { abs(l[it]) <= .5 } else abs(l[1]) <= .5 && hypot(l[0], l[2]) <= 1
        if (inside) {
            // how deep: to the nearest face
            return if (box) -(0 until 3).minOf { (.5 - abs(l[it])) * axLen[it] }
            else -minOf((.5 - abs(l[1])) * axLen[1], (1 - hypot(l[0], l[2])) * minOf(axLen[0], axLen[2]))
        }
        val c = l.copyOf()
        if (box) for (k in 0 until 3) c[k] = c[k].coerceIn(-.5, .5)
        else { c[1] = c[1].coerceIn(-.5, .5); val q = hypot(c[0], c[2]); if (q > 1) { c[0] /= q; c[2] /= q } }
        val w = DoubleArray(3) { p[it] - (M[it][0] * c[0] + M[it][1] * c[1] + M[it][2] * c[2] + r[it * 4 + 3]) }
        return sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2])
    }

    class Fit(var ms: Double = 0.0, var floor: Double = 0.0, var reach: Double = 0.0, var reachAt: String = "", var into: Double = 0.0, var intoAt: String = "")

    /** play [name] on [body]; how badly it fits */
    fun fit(name: String, body: String, frames: Int = 16): Fit {
        val b = Baker.bake(Presets.all.getValue(name), emptyMap())
        val m = Mot.parse(AvatarMotion.json(b, name))
        sim.setMotion(null); sim.applySaved(BODIES.getValue(body)); sim.setMotion(m)
        val out = Fit()
        val PT = sim.ptList()
        for (k in 0 until frames) {
            val f = m.frames * k / frames
            val t0 = System.nanoTime()
            val moving = sim.motionPose(f / m.fps * m.speed)
            out.ms = max(out.ms, (System.nanoTime() - t0) / 1e6)
            sim.step(1 / 30.0, moving, true); sim.propUpdate()
            val rk = sim.roundK()
            out.floor = max(out.floor, -sim.lowestOf(15))
            // hands and feet where the planning body had them
            for ((end, _) in m.touch) {
                val (kind, w, p) = m.touchNow(end) ?: continue
                if (w < .99) continue
                val S = end.takeLast(1); val x = if (S == "L") 1.0 else -1.0
                val q = when {
                    end.startsWith("grip") -> sim.anch("grip$S")!!
                    end.startsWith("toe") -> sim.bp("ankle$S", doubleArrayOf(.13 * x, .02, .15))
                    else -> sim.bp("ankle$S", doubleArrayOf(.117 * x, .03, -.06))
                }
                val r = if (end.startsWith("toe")) .02 else if (end.startsWith("heel")) .03 else 0.0
                val e = if (kind == 1) abs(q[1] - r * rk - (p[1] - r)) else {
                    val i = kind - 2; val box = m.pieces[i].s == 1
                    val now = sim.fit.pieceRows(m, i); val was = now.copyOf(); sim.fit.off[i]?.let { d -> was[3] -= d[0]; was[7] -= d[1]; was[11] -= d[2] }
                    abs(MotionFit.pieceNear(box, now, q).first - r * rk - (MotionFit.pieceNear(box, was, p).first - r))
                }
                if (e > out.reach) { out.reach = e; out.reachAt = "$end@$f" }
            }
            // the body inside a piece that stays put
            val np = m.pieces.size
            for ((i, pc) in m.pieces.withIndex()) {
                if (pc.a.isNotEmpty()) continue
                val r = sim.fit.pieceRows(m, i)
                for ((bone, p0, rad) in PT) {
                    val bk = sim.sk.bones[bone].k
                    // a hand on its bar, the feet on their platform: that limb may touch it
                    val S = bk.takeLast(1)
                    val on = m.touch.keys.filter { (m.touchNow(it)?.first ?: 0) == 2 + i }.map { it.takeLast(1) to it.startsWith("grip") }
                    if ((S to true) in on && (bk.startsWith("wrist") || bk.startsWith("elbow")) || (S to false) in on && (bk.startsWith("ankle") || bk.startsWith("knee"))) continue
                    val d = MotionFit.pieceNear(pc.s == 1, r, sim.sk.ptB(bone, p0)).first - rad * rk + (m.clear.getOrNull(i) ?: 0.0)
                    if (-d > out.into) { out.into = -d; out.intoAt = "$bk#$i@$f" }
                }
            }
        }
        sim.setMotion(null)
        return out
    }

    /** what is lowest, frame by frame (to look into one movement): FIT_DEBUG="Child's pose/standard" */
    @Test fun debug() {
        val q = File("build/fit_debug").takeIf { it.exists() }?.readText()?.trim() ?: return
        val (name, body) = q.split("/")
        val b = Baker.bake(Presets.all.getValue(name), emptyMap())
        val m = Mot.parse(AvatarMotion.json(b, name))
        sim.setMotion(null); sim.applySaved(BODIES.getValue(body)); sim.setMotion(m)
        val sb = StringBuilder("anchor ${m.anchorY} ${m.anchorKinds} ${m.anchorXz} ${m.anchorXyz} support ${m.support} touch ${m.touch.keys} clear ${m.clear.toList()} rest ${m.rest} lift ${sim.fit.lift} off ${sim.fit.off.mapValues { it.value.toList() }}\n")
        for (k in 0 until 12) {
            val f = m.frames * k / 12
            val moving = sim.motionPose(f / m.fps * m.speed); sim.step(1 / 30.0, moving, true)
            val rk = sim.roundK()
            val low = sim.PT.minBy { sim.sk.ptB(it.b, it.p)[1] - it.r * rk }
            sb.append("f$f lowest ${sim.sk.bones[low.b].k} ${"%.3f".format(sim.sk.ptB(low.b, low.p)[1] - low.r * rk)}")
            for (e in m.touch.keys) m.touchNow(e)?.let { (kind, w, p) -> sb.append(" $e:$kind/${"%.2f".format(w)} app ${p.joinToString(",") { "%.2f".format(it) }}") }
            sb.append(" gripL ${sim.anch("gripL")!!.joinToString(",") { "%.2f".format(it) }} gripR ${sim.anch("gripR")!!.joinToString(",") { "%.2f".format(it) }}\n")
            for ((i, pc) in m.pieces.withIndex()) {
                if (pc.a.isNotEmpty()) continue
                val r = sim.fit.pieceRows(m, i)
                val worst = sim.PT.minBy { MotionFit.pieceNear(pc.s == 1, r, sim.sk.ptB(it.b, it.p)).first - it.r * rk }
                val d = MotionFit.pieceNear(pc.s == 1, r, sim.sk.ptB(worst.b, worst.p)).first - worst.r * rk
                if (d < 0) sb.append("   piece $i ${if (pc.s == 1) "box" else "cyl"} c=${"%.2f,%.2f,%.2f".format(r[3], r[7], r[11])} ${sim.sk.bones[worst.b].k} ${"%.3f".format(d)}\n")
            }
        }
        sim.setMotion(null)
        File("build/motion_debug.txt").writeText(sb.toString())
    }

    /**
     * Cases for the page's own fit (tools/fit_parity.js runs them in the page and compares): the movement, the body, and
     * what the native fit made of them: the equipment's offsets, the lift, the limbs' angles at a few frames.
     */
    @Test fun writeCases() {
        val dir = File("build/fit_cases").apply { mkdirs() }
        for ((name, body) in listOf("Dips" to "short", "Pull-up" to "tall", "Leg extension" to "heavy", "Bulgarian split squat" to "heavy",
            "Seated dumbbell press" to "heavy", "Incline dumbbell Y raise" to "short", "One-arm row" to "short", "Lat pulldown" to "short")) {
            val b = Baker.bake(Presets.all.getValue(name), emptyMap())
            val json = AvatarMotion.json(b, name)
            val m = Mot.parse(json)
            sim.setMotion(null); sim.applySaved(BODIES.getValue(body)); sim.setMotion(m)
            val frames = listOf(0, m.frames / 3, 2 * m.frames / 3)
            val bones = listOf("hipL", "kneeL", "ankleL", "hipR", "kneeR", "ankleR", "shoulderL", "elbowL", "shoulderR", "elbowR")
            val ang = frames.map { f ->
                sim.motionPose(f / m.fps)
                bones.flatMap { k -> sim.sk.bone(k).a.let { listOf(it.x, it.y, it.z) } }
            }
            val off = sim.fit.off.entries.joinToString(",") { (i, d) -> "\"$i\":[${d.joinToString(",")}]" }
            File(dir, "${name.replace(' ', '_')}-$body.json").writeText(
                """{"name":"$name","body":${BODIES.getValue(body)},"motion":$json,"frames":$frames,"bones":${bones.map { "\"$it\"" }},""" +
                    """"angles":$ang,"off":{$off},"lift":${sim.fit.lift}}""")
            sim.setMotion(null)
        }
    }

    private fun withProps() = Presets.all.filter { (_, m) -> m.props.any { it != "mat" && it != "dumbbells" && it != "dumbbell" && it != "kettlebell" } || m.support != "feet" }.keys

    private fun Fit.worst() = maxOf(floor, reach, into)

    /**
     * Every movement with equipment or a support on every body: fitted, nothing is more than 1 cm worse than the app's angles
     * as they are, and most fit within 2.5 cm. Writes the table to build/motion_fit.txt.
     */
    @Test fun fitsEveryBody() {
        val sb = StringBuilder(); var bad0 = 0; var bad1 = 0; val worse = ArrayList<String>()
        for (name in withProps()) for (body in BODIES.keys) {
            sim.fit.on = false; val a = fit(name, body)
            sim.fit.on = true; val f = fit(name, body)
            if (a.worst() > .025) bad0++
            if (f.worst() > .025) bad1++
            if (f.worst() > a.worst() + .01) worse.add("$name/$body ${"%.1f".format(a.worst() * 100)} → ${"%.1f".format(f.worst() * 100)}")
            sb.append(String.format("%-28s %-12s %5.1fms floor %5.1f  reach %5.1f %-12s into %5.1f %-16s (as planned: %5.1f)\n", name, body, f.ms, f.floor * 100, f.reach * 100, f.reachAt, f.into * 100, f.intoAt, a.worst() * 100))
        }
        sb.append("over 2.5 cm: $bad0 as planned, $bad1 fitted\n")
        File("build/motion_fit.txt").writeText(sb.toString())
        assertTrue("worse than the app's angles: $worse", worse.isEmpty())
        assertTrue("fitted: $bad1 over 2.5 cm (as planned: $bad0)", bad1 * 3 < bad0)
    }
}
