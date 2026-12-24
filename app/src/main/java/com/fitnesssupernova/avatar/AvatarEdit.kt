package com.fitnesssupernova.avatar

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The avatar editor on the app's own engine: what the page's panel does (60_app.js: build, pose, movements, muscles, look;
 * 25_range.js: what the joints can do; 55_flex.js: flexing one muscle; 80_native.js: the commands and the state it reports).
 * The app's panel (ui/screens/AvatarScreen.kt) runs it with [cmd] and reads [state], the same JSON the page sends, so the panel
 * works the same on both. Used on the GL thread only.
 */
class AvatarEdit(private val sim: AvatarSim, st: JsonObject) {
    private val sk = sim.sk
    private val fb = sim.fb
    private val build get() = sim.build
    private val eff get() = sim.effort

    // ---------- the page's tables (assets/avatar/sim.json) ----------
    private class Ax(val a: String, val l: String, val lo: Double, val hi: Double)
    private val JT: Map<String, List<Ax>> = st["JT"]!!.jsonObject.mapValues { (_, v) -> v.jsonArray.map { q -> val a = q.jsonArray; Ax(a[0].jsonPrimitive.content, a[1].jsonPrimitive.content, a[2].jsonPrimitive.double, a[3].jsonPrimitive.double) } }
    private val JTD: Map<String, List<String>> = st["JTD"]!!.jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } }
    private val KEYS = st["KEYS"]!!.jsonArray.map { it.jsonPrimitive.content }
    private val GROUPS = st["GROUPS"]!!.jsonArray.map { it.jsonPrimitive.content }
    private val INFO: Map<String, List<String>> = st["INFO"]!!.jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } }
    private val BODIES: Map<String, JsonArray> = st["BODIES"]!!.jsonObject.mapValues { it.value.jsonArray }
    private val POSES: Map<String, JsonObject> = st["POSES"]!!.jsonObject.mapValues { it.value.jsonObject }
    private val BEST: Map<String, JsonObject> = st["BEST"]!!.jsonObject.mapValues { it.value.jsonObject }
    private val FRAMEL: Map<String, JsonArray> = st["FRAME"]!!.jsonObject.mapValues { it.value.jsonArray }
    private val REGN: Map<String, String> = st["REGN"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
    val VIEWS: Map<String, DoubleArray> = st["VIEWS"]!!.jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.double }.toDoubleArray() }
    private val boneJ = st["BONES"]!!.jsonArray.map { it.jsonObject }
    private val names = boneJ.map { (it["n"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    private val ends = boneJ.map { (it["end"] as? JsonArray)?.map { v -> v.jsonPrimitive.double }?.toDoubleArray() }
    private val ebs = boneJ.map { (it["eb"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    private val rowsOf: Map<String, List<SimRow>> = fb.rows.groupBy { it.id }
    private fun isTen(id: String) = rowsOf[id]!!.all { it.ten }
    private fun work(id: String) = rowsOf[id]!!.maxOf { fb.ACTV[it.i].toDouble() }

    // ---------- what the editor shows and does ----------
    var tab = "build"
    var layer = "muscle"
    var fib = true; var sh = true; var iso = false; var pose = false; var mir = true; var effOn = false; var line = false; var half = false; var breast = true
    var tone = .3
    var lightAz = -38.0; var lightEl = 40.0
    private var handKg = 0.0; private var kgMine = false; private var speed = 100.0
    val sel = LinkedHashSet<String>()
    val hidden = HashSet<String>()
    private var fside = "B"
    var joint = sk.bi["shoulderL"]!!
    private var why = ""; private var whyT = 0.0
    private var bodyK = ""
    private val past = ArrayList<Build>()
    private class Morph(val a: Build, val b: Build, val t0: Double)
    private var bt: Morph? = null
    private class Tween(val F: List<Ang>, val T: List<Ang>, val t0: Double, val ms: Double)
    private var tw: Tween? = null
    private class Anim(val k: String, var ph: Double = 0.0, var last: Double = 0.0)
    private var anim: Anim? = null
    /** the pose changed: solve it again */
    var simDirty = true
    /** jump to the new build, no lag or jiggle */
    var settle = true
    /** the saved avatar changed (keep it) */
    var keepNow = false
    /** where the camera should go: a muscle to look at, a side to look from */
    var flyGoal: DoubleArray? = null
    var viewGoal: DoubleArray? = null
    var refit = false
    /** the screen position of a point (dp in the editor's view), for dragging a joint */
    var scr: ((DoubleArray) -> DoubleArray)? = null

    /** a copy of a build (the page's copyB) */
    private fun copyB(b: Build) = mkBuild(b.fem, b.bust, b.mass, b.fat, b.place, b.reg.toMutableMap(), b.fr.toMutableMap())
    private fun mkBuild(fem: Double, bust: Double, mass: Double, fat: Double, place: Double, reg: MutableMap<String, Double>, fr: MutableMap<String, Double>): Build {
        val o = buildJsonObject {
            put("fem", fem); put("bust", bust); put("mass", mass); put("fat", fat); put("place", place)
            put("reg", JsonObject(reg.mapValues { JsonPrimitive(it.value) })); put("fr", JsonObject(fr.mapValues { JsonPrimitive(it.value) }))
        }
        return Build(o)
    }
    private fun assign(to: Build, b: Build) { to.fem = b.fem; to.bust = b.bust; to.mass = b.mass; to.fat = b.fat; to.place = b.place; to.reg.putAll(b.reg); to.fr.putAll(b.fr) }

    /** the saved avatar: sim's applySaved reads it back */
    fun savedNow(): String = buildJsonObject {
        val b = bt?.b ?: build
        put("b", buildJsonObject {
            put("fem", b.fem); put("bust", b.bust); put("mass", b.mass); put("fat", b.fat); put("place", b.place)
            put("fr", JsonObject(b.fr.mapValues { JsonPrimitive(it.value) })); put("reg", JsonObject(b.reg.mapValues { JsonPrimitive(it.value) }))
        })
        put("k", bodyK); put("layer", layer); put("tone", tone); put("bun", false); put("br", breast); put("hairC", .28); put("fib", fib); put("sh", sh)
    }.toString()

    /** the editor opens on the saved avatar */
    fun open(saved: String?) {
        runCatching { kotlinx.serialization.json.Json.parseToJsonElement(saved ?: "").jsonObject }.getOrNull()?.let { s ->
            bodyK = (s["k"] as? JsonPrimitive)?.content ?: ""
            (s["layer"] as? JsonPrimitive)?.content?.takeIf { it in listOf("muscle", "fat", "skin") }?.let { layer = it }
        }
        tone = sim.look.tone; breast = sim.look.breast; fib = sim.look.fib; sh = sim.look.sh
        handKg = 0.0; setKg(0.0)
        simDirty = true; settle = true
    }

    // ---------- build ----------
    private fun femFat(f: Double) = Math.round(f + 9 - f * .08).toDouble()
    private fun bodyOf(d: JsonArray, fem: Double = if (build.fem > .5) 1.0 else 0.0): Build {
        val mass = d[0].jsonPrimitive.double; val fat = d[1].jsonPrimitive.double
        val fr = d.getOrNull(2) as? JsonObject; val reg = d.getOrNull(3) as? JsonObject; val place = d.getOrNull(4)?.jsonPrimitive?.doubleOrNull ?: 0.0
        return mkBuild(fem, 45.0, mass, if (fem > 0) clamp(femFat(fat), 4.0, 45.0) else fat, place,
            build.reg.keys.associateWith { reg?.get(it)?.jsonPrimitive?.doubleOrNull ?: 0.0 }.toMutableMap(),
            FRAMEL.mapValues { (k, v) -> (fr?.get(k)?.jsonPrimitive?.doubleOrNull ?: v[3].jsonPrimitive.double) - (if (k == "height") 13 * fem else 0.0) }.toMutableMap())
    }
    private fun remember() { past.add(copyB(bt?.b ?: build)); if (past.size > 40) past.removeAt(0) }
    private fun applyBuild() { sim.fb.rebase(); sim.fb.restWidths(); settle = true; simDirty = true; keepNow = true }
    private fun morph(b: Build) { bt = Morph(copyB(build), b, now) }
    private fun stepBuild(): Boolean {
        val m = bt ?: return false
        val u = clamp((now - m.t0) / 520, 0.0, 1.0); val e = u * u * (3 - 2 * u); val a = m.a; val b = m.b
        build.mass = mix(a.mass, b.mass, e); build.fem = mix(a.fem, b.fem, e); build.bust = mix(a.bust, b.bust, e); build.fat = mix(a.fat, b.fat, e); build.place = mix(a.place, b.place, e)
        for (k in b.fr.keys) build.fr[k] = mix(a.fr[k]!!, b.fr[k]!!, e)
        for (k in b.reg.keys) build.reg[k] = mix(a.reg[k]!!, b.reg[k]!!, e)
        applyBuild(); refit = true
        if (u >= 1) { bt = null; keepNow = true }
        return true
    }
    private fun own(f: () -> Unit) { bt?.let { assign(build, it.b); bt = null }; f(); bodyK = "-"; applyBuild(); refit = true }
    private fun peel() { if (layer == "muscle") showLayer("fat") }
    private fun kgText(): String { val w = sim.weight(); val f = w * build.fat / 100; return "About ${Math.round(w)} kg. ${Math.round(f)} kg of that is fat, which takes up ${Math.round(f / .9)} liters." }

    // ---------- joints (25_range.js) ----------
    private fun ang(k: String) = sk.bone(k).a
    private fun bulkOf(vararg r: String) = clamp((build.mass - 60) / 40 + r.sumOf { build.reg[it] ?: 0.0 } / r.size / 130, 0.0, 1.0)
    private fun softFat() = clamp((build.fat - 28) / 17, 0.0, 1.0)
    private fun hipBend(S: String): Double { val w = ang("waist").x; return ang("hip$S").x + w * (if (w > 0) .4 else .2) }
    private fun turnIn(x: Double, z: Double): Double { val e = hypot(max(x, 0.0), max(z, 0.0)); val sd = clamp(z / (if (e == 0.0) 1.0 else e), 0.0, 1.0); return -80 + 10 * sst(40.0, 90.0, e) + mix(25.0, 50.0, sd) * sst(90.0, 160.0, e) }
    private fun kneeLo(S: String) = clamp((hipBend(S) - 85) * 2, 0.0, 90.0)
    private fun kneeHi(S: String) = Math.round(150 - .75 * clamp(20 - hipBend(S), 0.0, 40.0) - 14 * bulkOf("thighs", "calves") - 10 * softFat()).toDouble()
    private fun hipHi() = Math.round(125 - 22 * softFat() - 6 * bulkOf("thighs")).toDouble()
    private fun footUp(S: String) = -17 - 13 * clamp(ang("knee$S").x / 45, 0.0, 1.0)
    private fun legIn2() = -6 - 19 * sst(5.0, 30.0, abs(ang("hipL").x - ang("hipR").x))
    private val COMBO = mapOf("waist" to 1.3, "chest" to 1.3, "neck" to 1.35, "wrist" to 1.05)
    private fun get(a: Ang, k: String) = when (k) { "x" -> a.x; "y" -> a.y; "z" -> a.z; else -> a.g }
    private fun set(a: Ang, k: String, v: Double) { when (k) { "x" -> a.x = v; "y" -> a.y = v; "z" -> a.z = v; else -> a.g = v } }
    private fun combo(b: Bone, keep: String?): Boolean {
        val S = COMBO[b.t] ?: return false
        fun f(k: String): Double { val d = JT[b.t]!!.firstOrNull { it.a == k }; val v = get(b.a, k); return if (d != null && k != "g") v / (if (v < 0) -d.lo else d.hi) else 0.0 }
        val ks = listOf("x", "y", "z")
        val own = if (keep != null && keep != "g") f(keep).pow(2) else 0.0
        val rest = ks.filter { it != keep }.sumOf { f(it).pow(2) }
        if (own + rest <= S || rest == 0.0) return false
        val q = sqrt(max(S - own, 0.0) / rest)
        for (k in ks) if (k != keep && get(b.a, k) != 0.0) set(b.a, k, get(b.a, k) * q)
        return true
    }
    private fun settleJoint(i: Int, keep: String?): String {
        val b = sk.bones[i]; val A = b.a; val S = b.k.takeLast(1); var w = ""
        combo(b, keep); sk.romFix(b.t!!, A, keep)
        if (b.t == "shoulder") { val lo = turnIn(A.x, A.z); if (A.y < lo) { A.y = lo; w = "The arm turns outward along the way: it cannot go up while turned in." } }
        if (b.t == "hip") {
            val x = A.x; val z = A.z
            if (z > 45 && A.y < (z - 45) * 1.8) { A.y = (z - 45) * 1.8; w = "The leg turns outward along the way: this far out it cannot stay straight." }
            val lo = -45 + 15 * sst(70.0, 120.0, x); if (A.y < lo) A.y = lo
        }
        if (b.t == "wrist" && A.x > 80 - 25 * A.g / 100) A.x = 80 - 25 * A.g / 100
        if (b.t == "hip" || b.t == "waist" || b.t == "knee") for (s in if (b.t == "waist") listOf("L", "R") else listOf(S)) {
            val k = ang("knee$s"); val lo = kneeLo(s); val hi = kneeHi(s)
            if (k.x < lo) { k.x = lo; w = "The knee bends along: with a straight leg the back of the thigh is at full stretch." }
            else if (k.x > hi) { k.x = hi; w = "The knee opens a little: the front of the thigh is at full stretch." }
            val a = ang("ankle$s"); val f = footUp(s); if (a.x < f) a.x = f
        }
        return w
    }
    private fun moveJoint(i: Int, ax: String, v0: Double): String {
        val b = sk.bones[i]; val A = b.a; val S = b.k.takeLast(1); val d = JT[b.t]!!.first { it.a == ax }
        var lo = d.lo; var hi = d.hi; var w = ""
        val v = clamp(v0, lo, hi)
        fun cap(h: Double, m: String) { if (h < hi) { hi = h; if (v > h) w = m } }
        fun base(l: Double, m: String) { if (l > lo) { lo = l; if (v < l) w = m } }
        if (b.t == "elbow" && ax == "x") cap(sim.range.elbHi(), "Upper arm and forearm already press against each other.")
        if (b.t == "shoulder") {
            if (ax == "z") base(sk.armIn(A.x), "The body is in the way. Raise the arm forward first, then it can cross.")
            if (ax == "y") base(turnIn(A.x, A.z), "This high up the arm has to stay turned out. Lower it to turn it in.")
            if (ax == "x") base(-60 + 58 * clamp(A.z, 0.0, 180.0) / 180, "The higher the arm, the less it goes back.")
        }
        if (b.t == "hip") {
            if (ax == "x") cap(hipHi(), "Thigh and belly already press against each other.")
            if (ax == "z") { base(legIn2(), "The other leg is in the way. Move one leg forward or back first."); cap(45 + 15 * sst(15.0, 70.0, A.x), "Further out only works with the thigh raised.") }
            if (ax == "y") { base(-45 + 15 * sst(70.0, 120.0, A.x), "With the thigh this high it turns in less."); base(clamp((A.z - 45) * 1.8, -45.0, 45.0), "This far out the leg has to stay turned out.") }
        }
        if (b.t == "knee") {
            base(kneeLo(S), "The back of the thigh is at full stretch. Lower the leg to straighten the knee.")
            cap(kneeHi(S), if (hipBend(S) < 20) "The front of the thigh is at full stretch. Bring the leg forward to bend the knee more." else "Calf and thigh already press against each other.")
        }
        if (b.t == "ankle") base(footUp(S), "The calf is at full stretch. Bend the knee to lift the foot more.")
        if (b.t == "wrist" && ax == "x") cap(80 - 25 * A.g / 100, "With a closed hand the wrist bends less.")
        val c = COMBO[b.t]
        if (c != null && ax != "g") {
            val o = listOf("x", "y", "z").filter { it != ax }.sumOf { k -> val q = JT[b.t]!!.firstOrNull { it.a == k }; val x = get(A, k); if (q != null) (x / (if (x < 0) -q.lo else q.hi)).pow(2) else 0.0 }
            val r = sqrt(clamp(c - o, .02, 1.0))
            val m = when (b.t) { "wrist" -> "Bent this far one way, the wrist gives less the other way."; "neck" -> "Bent this far one way, the neck gives less the other way."; else -> "Bent this far one way, the back gives less the other way." }
            cap(d.hi * r, m); base(d.lo * r, m)
        }
        set(A, ax, clamp(v, lo, hi))
        return settleJoint(i, ax).ifEmpty { w }
    }
    private fun mirB(i: Int): Int { val k = sk.bones[i].k; return if (k.endsWith("L")) sk.bi[k.dropLast(1) + "R"] ?: -1 else if (k.endsWith("R")) sk.bi[k.dropLast(1) + "L"] ?: -1 else -1 }
    private fun setA(i: Int, a: String, v: Double) {
        val w = moveJoint(i, a, v); val m = mirB(i)
        if (mir && m >= 0) {
            sk.bones[m].a.set(sk.bones[i].a)
            val S = sk.bones[i].k.takeLast(1); val O = if (S == "L") "R" else "L"
            for (k in listOf("knee", "ankle")) ang(k + O).set(ang(k + S))
        }
        if (w.isNotEmpty() || now - whyT > 1600) { why = w; if (w.isNotEmpty()) whyT = now }
    }
    /** turn the joint so that the end of the limb follows the finger ([dx], [dy] in dp) */
    fun dragJoint(i: Int, dx: Double, dy: Double) {
        val f = scr ?: return
        val b = sk.bones[i]; val t = b.t ?: return; val ax = JTD[t] ?: return
        val eb = ebs[i]?.let { sk.bi[it] } ?: i; val end = ends[i] ?: return
        fun tip() = f(sk.ptB(eb, end))
        stopAnim()
        sk.solveFK(); val e0 = tip()
        val J = ax.map { a ->
            val o = get(b.a, a); val h = if (o < 60) 18.0 else -18.0
            set(b.a, a, o + h); sk.solveFK(); val e = tip(); set(b.a, a, o)
            doubleArrayOf((e[0] - e0[0]) / h, (e[1] - e0[1]) / h)
        }
        if (ax.size == 1) { val j = J[0]; setA(i, ax[0], get(b.a, ax[0]) + (j[0] * dx + j[1] * dy) / (j[0] * j[0] + j[1] * j[1] + .3)) }
        else {
            val a = J[0]; val c = J[1]; val l = .3
            val m = a[0] * a[0] + a[1] * a[1] + l; val n = a[0] * c[0] + a[1] * c[1]; val p = c[0] * c[0] + c[1] * c[1] + l
            val r = a[0] * dx + a[1] * dy; val s = c[0] * dx + c[1] * dy; val D = m * p - n * n
            val v0 = get(b.a, ax[0]) + (p * r - n * s) / D; val v1 = get(b.a, ax[1]) + (m * s - n * r) / D
            setA(i, ax[0], v0); setA(i, ax[1], v1)
        }
        joint = i
        simDirty = true
    }

    // ---------- poses and movements ----------
    private fun target(def: Map<String, Map<String, Double>>): List<Ang> {
        val T = sk.bones.map { Ang() }
        for ((k, q) in def) for (i in sk.bi[k]?.let { listOf(it) } ?: listOf(sk.bi[k + "L"]!!, sk.bi[k + "R"]!!)) for ((a, v) in q) set(T[i], a, v)
        return T
    }
    private fun defOf(o: JsonObject) = o.mapValues { (_, v) -> v.jsonObject.mapValues { it.value.jsonPrimitive.double } }
    private fun tweenTo(T: List<Ang>, ms: Double = 650.0) { why = ""; tw = Tween(sk.bones.map { it.a.copy() }, T, now, ms) }
    private fun stopAnim() { tw = null; eff.brace.clear(); if (eff.squeeze != 0.0) { eff.squeeze = 0.0; live = true }; anim = null }
    private fun setKg(v: Double) { handKg = v; sim.handKg = v; sk.kgL = v; sk.kgR = v; fb.gripScale(); settle = false; simDirty = true }
    private fun ease(t: Double) = .5 - .5 * cos(t * 2 * PI)
    private class Move(val per: Double, val kg: Double = 0.0, val hold: Boolean = false, val brace: Map<String, Double> = emptyMap(), val f: ((Double, Double) -> Map<String, Map<String, Double>>)? = null)
    private val MOVES: Map<String, Move> = linkedMapOf(
        "Flex and relax" to Move(2.4, hold = true),
        "Biceps curl" to Move(2.6, 9.0) { e, _ -> mapOf("elbow" to mapOf("x" to 8 + 124 * e), "shoulder" to mapOf("x" to 10 * e, "z" to -5.0), "wrist" to mapOf("x" to 12 * e)) },
        "Shoulder press" to Move(2.8, 12.0) { e, _ -> mapOf("shoulder" to mapOf("x" to 52 + 34 * e, "z" to 62 + 72 * e, "y" to 20 * (1 - e)), "elbow" to mapOf("x" to 112 * (1 - e) + 6)) },
        "Lateral raise" to Move(2.6, 5.0) { e, _ -> mapOf("shoulder" to mapOf("z" to 6 + 82 * e), "elbow" to mapOf("x" to 14.0, "y" to 80.0)) },
        "Triceps extension" to Move(2.6, 6.0) { e, _ -> mapOf("shoulder" to mapOf("x" to 168.0), "elbow" to mapOf("x" to 122 - 114 * e, "y" to 80.0)) },
        "Squat" to Move(3.2) { e, _ -> mapOf("hip" to mapOf("x" to 100 * e, "z" to 4 + 8 * e), "knee" to mapOf("x" to 115 * e), "ankle" to mapOf("x" to -22 * e), "waist" to mapOf("x" to 28 * e), "shoulder" to mapOf("x" to 85 * e)) },
        "Deadlift" to Move(3.4, 24.0) { e, _ -> mapOf("hip" to mapOf("x" to 42 * e), "knee" to mapOf("x" to 34 * e), "ankle" to mapOf("x" to -3 * e), "waist" to mapOf("x" to 52 * e), "chest" to mapOf("x" to 14 * e),
            "shoulder" to mapOf("x" to 74 * e, "z" to -6.0), "elbow" to mapOf("x" to 3.0, "y" to 80.0), "neck" to mapOf("x" to -18 * e)) },
        "Calf raise" to Move(2.2) { e, _ -> mapOf("ankle" to mapOf("x" to 42 * e)) },
        "Standing crunch" to Move(2.6, brace = mapOf("rect" to .85, "eobl" to .55, "iobl" to .5)) { e, _ -> mapOf("waist" to mapOf("x" to 45 * e), "chest" to mapOf("x" to 30 * e), "neck" to mapOf("x" to 25 * e)) },
        "Walk" to Move(1.25) { _, ph ->
            val s = sin(ph * 2 * PI); val c = cos(ph * 2 * PI)
            fun k(v: Double) = max(0.0, v)
            fun stp(s: Double, c: Double) = mapOf("x" to 20 * s + 7 + 10 * k(c))
            mapOf("hipL" to stp(s, c), "hipR" to stp(-s, -c), "kneeL" to mapOf("x" to 8 + 52 * k(c).pow(1.4)), "kneeR" to mapOf("x" to 8 + 52 * k(-c).pow(1.4)),
                "ankleL" to mapOf("x" to 4 - 6 * c + 16 * k(-s) * k(c + .4)), "ankleR" to mapOf("x" to 4 + 6 * c + 16 * k(s) * k(-c + .4)),
                "shoulderL" to mapOf("x" to -24 * s), "shoulderR" to mapOf("x" to 24 * s), "elbow" to mapOf("x" to 24.0), "wrist" to mapOf("g" to 40.0),
                "waist" to mapOf("y" to -6 * s, "x" to 3.0), "chest" to mapOf("y" to 9 * s))
        },
    )
    /** the simulation should keep running (flexing, a movement) */
    var live = false
    /** one frame: build and pose move on; true while they change */
    fun tick(t: Double): Boolean {
        now = t
        val b = stepBuild()
        return stepPose() or b
    }
    private var now = 0.0
    private fun stepPose(): Boolean {
        tw?.let { w ->
            val u = clamp((now - w.t0) / w.ms, 0.0, 1.0); val e = u * u * (3 - 2 * u)
            for ((i, b) in sk.bones.withIndex()) for (a in if (b.t == "wrist") listOf("x", "y", "z", "g") else listOf("x", "y", "z")) set(b.a, a, mix(get(w.F[i], a), get(w.T[i], a), e))
            simDirty = true
            if (u >= 1) tw = null
            return true
        }
        val an = anim ?: return false
        val M = MOVES[an.k]!!
        an.ph = (an.ph + (if (an.last > 0) min(now - an.last, 60.0) else 0.0) / 1000 / M.per * speed / 100) % 1
        an.last = now
        if (M.hold) { val p = an.ph; eff.squeeze = if (p < .08) p / .08 else if (p < .5) 1.0 else if (p < .58) (.58 - p) / .08 else 0.0; live = true; return true }
        eff.brace.clear(); eff.brace.putAll(M.brace); eff.braceBy = ease(an.ph)
        val T = target(M.f!!(eff.braceBy, an.ph))
        for ((i, b) in sk.bones.withIndex()) b.a = T[i]
        simDirty = true
        return true
    }

    // ---------- muscles (55_flex.js) ----------
    private fun flexable() = sel.filter { !isTen(it) }
    private fun ownRows() = flexable().flatMap { k -> rowsOf[k]!!.filter { r -> !r.ten && (fside == "B" || r.S == fside || rowsOf[k]!!.size == 1) } }
    private fun ownNow() = max(0.0, ownRows().maxOfOrNull { eff.HOLD[it.i].toDouble() } ?: 0.0)
    private fun setOwn(v: Double) { for (r in ownRows()) eff.HOLD[r.i] = v.toFloat(); live = true }
    private fun relaxOwn() { eff.HOLD.fill(0f); live = true }
    private fun heldNow() = KEYS.filter { k -> rowsOf[k]!!.any { eff.HOLD[it.i] > 0 } }
    private fun roomNow(): Double { val q = ownRows(); return q.sumOf { fb.roomOf(it) } / max(1, q.size) }
    private fun bestPose(id: String, side: String): List<Ang>? {
        val b = BEST[id] ?: return null
        val T = sk.bones.map { it.a.copy() }.toMutableList()
        val one = if (side != "B") b["one"] as? JsonObject else null
        val f = if (side == "R") -1.0 else 1.0
        val P = one ?: b["p"]!!.jsonObject
        for ((k, qe) in P) {
            val q = qe.jsonObject; fun n(a: String) = q[a]?.jsonPrimitive?.double ?: 0.0
            val mid = sk.bi[k] != null
            for (i in if (mid) listOf(sk.bi[k]!!) else if (side == "B") listOf(sk.bi[k + "L"]!!, sk.bi[k + "R"]!!) else listOf(sk.bi[k + side]!!)) {
                T[i] = if (mid) Ang(n("x"), n("y") * (if (one != null) f else 1.0), n("z") * (if (one != null) f else 1.0), T[i].g)
                else Ang(n("x"), n("y"), n("z"), q["g"]?.jsonPrimitive?.double ?: T[i].g)
            }
        }
        return T
    }
    private fun select(id: String?, group: String? = null, fly: Boolean = false) {
        sel.clear()
        if (group != null) { for (k in KEYS) if (INFO[k]!![1] == group) sel.add(k) } else if (id != null && id in rowsOf) sel.add(id)
        if (fly && sel.isNotEmpty()) { val k = sel.toList(); fly(k[k.size shr 1]) }
        if (sel.isNotEmpty()) hidden.removeAll(sel)
    }
    /** look at a muscle from the side it can be seen from (fly in 60_app.js): [eye] is where the camera is */
    var eye: () -> DoubleArray = { doubleArrayOf(0.0, 1.0, 3.0) }
    private fun fly(id: String) {
        val E = eye(); var best: DoubleArray? = null; var bd = 0.0
        for (r in fb.rows) if (r.id == id) {
            val f = fb.fib[r.f0 + (if (r.sheet) 2 else 0)]; val c = DoubleArray(3); val n = DoubleArray(3)
            for (j in 0 until fb.NU) for (k in 0 until 3) { c[k] += fb.X[(f.n0 + j) * 3 + k] / fb.NU.toDouble(); n[k] += fb.XN[(f.n0 + j) * 3 + k] }
            val d = vlen(DoubleArray(3) { c[it] - E[it] }) - (if (r.sx > 0) .02 else 0.0)
            if (best == null || d < bd) { val nn = nrm(n); best = doubleArrayOf(c[0], c[1], c[2], nn[0], nn[1], nn[2], f.L); bd = d }
        }
        val b = best ?: return
        flyGoal = doubleArrayOf(atan2(b[3], b[5]), clamp(asin(clamp(b[4], -1.0, 1.0)) * .6, -.35, .55), clamp(b[6] * 4.6, .95, 2.6), b[0] * .85, b[1], b[2] * .6)
    }
    fun showLayer(l: String) { layer = l; keepNow = true }
    /** a muscle is selected and shows through the skin (seeIn in 50_scene.js) */
    fun seeIn() = sel.isNotEmpty() && fb.rows.none { it.id in sel && eff.HOLD[it.i] > 0 }

    /** the live values of the muscles for the GPU, with the editor's selection and hidden muscles (pushRows) */
    fun dyn(f: AvatarFrame): FloatArray {
        val a = f.DYN.copyOf()
        val see = seeIn()
        for (r in fb.rows) {
            val o = r.i * 8
            a[o + 2] = if (r.id in hidden || r.sx < 0 && half && layer != "muscle" && !see) 9f else if (r.id in sel) 2f else 0f
            for (k in 4 until 8) a[o + k] = 0f
        }
        return a
    }

    // ---------- commands (FSN.ed) ----------
    fun cmd(c: String, a: Any? = null) {
        when (c) {
            "tab" -> tab = a as? String ?: tab
            "sex" -> {
                val f = if (a == "f") 1.0 else 0.0; val cur = bt?.b ?: build
                if ((cur.fem > .5) == (f > 0)) return
                remember()
                val b = BODIES[bodyK]?.let { bodyOf(it, f) } ?: copyB(cur).also { b ->
                    b.fem = f; b.fat = clamp(if (f > 0) femFat(b.fat) else Math.round((b.fat - 9) / .92).toDouble(), 4.0, 45.0)
                    b.fr["height"] = clamp(b.fr["height"]!! + (if (f > 0) -13 else 13), 150.0, 210.0)
                }
                morph(b)
            }
            "body" -> { val k = a as? String ?: return; val d = BODIES[k] ?: return; remember(); bodyK = k; morph(bodyOf(d)) }
            "rand" -> {
                remember()
                val r = java.util.Random()
                fun g(s: Double) = clamp(Math.round((r.nextDouble() + r.nextDouble() + r.nextDouble() - 1.5) / 1.5 * s * 1.7).toDouble(), -100.0, 100.0)
                val b = bodyOf(JsonArray(listOf(JsonPrimitive(0), JsonPrimitive(0)))); val w = b.fem
                b.bust = if (w > 0) Math.round(15 + r.nextDouble() * 60).toDouble() else 45.0
                b.mass = Math.round(18 + r.nextDouble() * 78).toDouble()
                b.fat = Math.round(5 + w * 8 + r.nextDouble().pow(1.6) * (36 - w * 6)).toDouble()
                b.place = g(80.0)
                for (k in b.fr.keys.toList()) b.fr[k] = if (k == "height") Math.round(156 - w * 4 + r.nextDouble() * (48 - w * 14)).toDouble() else g(60.0)
                for (k in b.reg.keys.toList()) b.reg[k] = g(40.0)
                bodyK = "-"; morph(b)
            }
            "undo" -> { val b = past.removeLastOrNull() ?: return; bodyK = "-"; morph(b) }
            "sl" -> {
                val m = a as? Map<*, *> ?: return
                val id = m["id"] as? String ?: return; val v = (m["v"] as? Number)?.toDouble() ?: return
                if (m["first"] == true && Regex("^(mass|fat|place|bust|f-|r-)").containsMatchIn(id)) remember()
                slider(id, v)
            }
            "pose" -> { val d = POSES[a as? String] ?: return; stopAnim(); tweenTo(target(defOf(d))) }
            "rest" -> { stopAnim(); tweenTo(target(emptyMap())) }
            "move" -> {
                val k = a as? String ?: return; val M = MOVES[k] ?: return
                val was = anim?.k == k
                stopAnim()
                if (M.hold) { if (!was) anim = Anim(k); return }
                if (was) { tweenTo(target(emptyMap())); return }
                if (!kgMine) setKg(M.kg)
                tweenTo(target(M.f!!(ease(0.0), 0.0)), 380.0); anim = Anim(k)
            }
            "tog" -> when (a) {
                "tMir" -> mir = !mir
                "tPose" -> pose = !pose
                "tEff" -> { effOn = !effOn; if (effOn && layer != "muscle") showLayer("muscle") }
                "tFib" -> { fib = !fib; keepNow = true }
                "tLine" -> { line = !line; if (line && layer != "muscle") showLayer("muscle") }
                "tHalf" -> { half = !half; if (half && layer == "muscle") showLayer("skin") }
                "tSh" -> { sh = !sh; keepNow = true }
                "tIso" -> iso = !iso
                "tBr" -> { if (build.fem > .5) { breast = !breast; keepNow = true; if (breast && layer != "muscle" && !half) showLayer("muscle") } }
            }
            "joint" -> { val i = (a as? Number)?.toInt() ?: return; if (sk.bones.getOrNull(i)?.t != null) { joint = i; why = "" } }
            "select" -> select(a as? String, fly = true)
            "group" -> select(null, group = a as? String, fly = true)
            "pick" -> select(a as? String)
            "clear" -> select(null)
            "side" -> fside = (a as? String)?.takeIf { it in listOf("L", "B", "R") } ?: fside
            "best" -> { val k = sel.singleOrNull() ?: return; val T = bestPose(k, fside) ?: return; stopAnim(); tweenTo(T); if (ownNow() == 0.0) setOwn(1.0) }
            "relax" -> relaxOwn()
            "drag" -> { val m = a as? Map<*, *> ?: return; dragJoint((m["i"] as Number).toInt(), (m["dx"] as Number).toDouble(), (m["dy"] as Number).toDouble()) }
            "hide" -> { hidden.addAll(sel); sel.clear() }
            "showAll" -> hidden.clear()
            "layer" -> (a as? String)?.takeIf { it in listOf("muscle", "fat", "skin") }?.let { showLayer(it) }
            "view" -> VIEWS[a as? String]?.let { viewGoal = it }
        }
    }

    private fun slider(id: String, v: Double) {
        when {
            id == "mass" -> own { build.mass = v }
            id == "fat" -> own { build.fat = v; peel() }
            id == "place" -> own { build.place = v; peel() }
            id == "bust" -> own { build.bust = v; peel() }
            id.startsWith("f-") -> own { build.fr[id.substring(2)] = v }
            id.startsWith("r-") -> own { build.reg[id.substring(2)] = v }
            id == "kg" -> { kgMine = true; setKg(v) }
            id == "spd" -> speed = v
            id == "tense" -> { eff.tense = v / 100; live = true }
            id == "own" -> setOwn(v / 100)
            id == "laz" -> lightAz = v
            id == "lel" -> lightEl = v
            id == "tone" -> { tone = v / 100; if (layer != "skin") showLayer("skin"); keepNow = true }
            id.startsWith("j-") -> { stopAnim(); setA(joint, id.substring(2), v); simDirty = true }
        }
    }

    // ---------- what the panel shows (edState) ----------
    private fun sign(v: Int) = if (v > 0) "+$v" else if (v < 0) "−${-v}" else "0"
    fun state(): String = buildJsonObject {
        val b = bt?.b ?: build
        val sl = LinkedHashMap<String, JsonObject>()
        fun s(id: String, l: String, lo: Double, hi: Double, v: Double, fmt: (Int) -> String = { it.toString() }, h: Boolean = false) {
            val r = clamp(Math.round(v).toDouble(), lo, hi)
            sl[id] = buildJsonObject { put("l", l); put("min", lo); put("max", hi); put("v", r); put("t", fmt(Math.round(v).toInt())); put("h", h) }
        }
        s("mass", "Muscle", 0.0, 100.0, build.mass)
        s("fat", "Body fat", 4.0, 45.0, build.fat, { "$it%" })
        s("place", "Fat gathers on", -100.0, 100.0, build.place, { if (it < -20) "Belly" else if (it > 20) "Hips" else "Evenly" })
        s("bust", "Bust", 0.0, 100.0, build.bust, h = b.fem <= .5)
        for ((k, d) in FRAMEL) { val u = d.getOrNull(4)?.jsonPrimitive?.content; s("f-$k", d[0].jsonPrimitive.content, d[1].jsonPrimitive.double, d[2].jsonPrimitive.double, build.fr[k]!!, if (u != null) { v -> "$v $u" } else ::sign) }
        for ((k, n) in REGN) s("r-$k", n, -100.0, 100.0, build.reg[k] ?: 0.0, ::sign)
        val jb = sk.bones[joint]; val axes = JT[jb.t]!!
        for (x in axes) s("j-${x.a}", x.l, x.lo, x.hi, get(jb.a, x.a), { v -> v.toString() + if (x.a == "g") "%" else "°" })
        s("kg", "In each hand", 0.0, 60.0, handKg, { if (it != 0) "$it kg" else "Empty" })
        s("spd", "Speed", 20.0, 200.0, speed, { "$it%" })
        s("tense", "Flex everything", 0.0, 100.0, eff.tense * 100, { "$it%" })
        val own = flexable().isNotEmpty()
        if (own) s("own", "Flex", 0.0, 100.0, ownNow() * 100, { "$it%" })
        s("laz", "Light from", -180.0, 180.0, lightAz, { "$it°" })
        s("lel", "Light height", -10.0, 85.0, lightEl, { "$it°" })
        s("tone", "Skin tone", 0.0, 100.0, tone * 100)
        put("type", "ed"); put("tab", tab); put("fem", b.fem > .5); put("body", if (bodyK in BODIES) JsonPrimitive(bodyK) else JsonNull)
        putJsonArray("bodies") { BODIES.keys.forEach { add(JsonPrimitive(it)) } }
        put("undo", past.isNotEmpty()); put("kg", kgText())
        putJsonArray("frame") { FRAMEL.keys.forEach { add(JsonPrimitive("f-$it")) } }
        putJsonArray("reg") { REGN.keys.forEach { add(JsonPrimitive("r-$it")) } }
        put("sl", JsonObject(sl))
        put("tog", buildJsonObject {
            for ((id, on) in listOf("tMir" to mir, "tPose" to pose, "tEff" to effOn, "tFib" to fib, "tLine" to line, "tHalf" to half, "tSh" to sh, "tIso" to iso, "tBr" to breast))
                put(id, buildJsonArray { add(JsonPrimitive(on)); add(JsonPrimitive(id != "tBr" || b.fem > .5)) })
        })
        putJsonArray("poses") { POSES.keys.forEach { add(JsonPrimitive(it)) } }
        putJsonArray("moves") { MOVES.keys.forEach { add(JsonPrimitive(it)) } }
        put("move", anim?.k?.let { JsonPrimitive(it) } ?: JsonNull)
        put("joint", joint)
        putJsonArray("axes") { axes.forEach { add(JsonPrimitive("j-${it.a}")) } }
        put("why", why)
        val ranked = KEYS.filter { !isTen(it) }.map { it to work(it) }.sortedByDescending { it.second }
        putJsonArray("top") { if (tab == "pose" || effOn) ranked.take(5).forEach { (k, w) -> add(buildJsonArray { add(JsonPrimitive(k)); add(JsonPrimitive(INFO[k]!![0])); add(JsonPrimitive((w * 1000).roundToInt() / 1000.0)) }) } }
        val k = sel.firstOrNull(); val n = sel.size
        put("sel", when {
            k == null -> JsonNull
            n > 1 -> buildJsonObject {
                putJsonArray("ids") { sel.forEach { add(JsonPrimitive(it)) } }
                put("name", INFO[k]!![1]); put("group", "$n muscles"); put("list", sel.joinToString(", ") { INFO[it]!![0] }); put("own", own)
                if (own) { put("room", roomNow()); put("side", fside); put("flex", ownNow()) }
            }
            else -> buildJsonObject {
                val i = INFO[k]!!
                putJsonArray("ids") { add(JsonPrimitive(k)) }
                put("name", i[0]); put("group", i[1]); put("action", i[2]); put("attach", i[3]); put("train", i[4]); put("ten", isTen(k)); put("own", own)
                put("work", if (isTen(k)) 0.0 else work(k))
                put("len", if (isTen(k)) 1.0 else rowsOf[k]!!.reduce { x, y -> if (fb.ACTV[y.i] > fb.ACTV[x.i] + .01) y else x }.let { fb.STR[it.i].toDouble() })
                put("best", BEST[k]?.get("t") ?: JsonNull)
                if (own) { put("room", roomNow()); put("side", fside); put("flex", ownNow()) }
            }
        })
        putJsonArray("held") { heldNow().forEach { add(JsonPrimitive(INFO[it]!![0])) } }
        put("hidden", hidden.size)
        put("work", if (tab == "mus") JsonObject(KEYS.filter { !isTen(it) }.associateWith { JsonPrimitive((work(it) * 100).roundToInt() / 100.0) }) else JsonNull)
        put("layer", layer)
    }.toString()

    /** the muscle groups and joints, once (edcat) */
    fun catalog(): String = buildJsonObject {
        put("type", "edcat")
        putJsonArray("groups") {
            for (g in GROUPS) {
                val m = KEYS.filter { INFO[it]!![1] == g }
                if (m.isEmpty()) continue
                add(buildJsonObject { put("g", g); putJsonArray("m") { m.forEach { k -> add(buildJsonArray { add(JsonPrimitive(k)); add(JsonPrimitive(INFO[k]!![0])); add(JsonPrimitive(isTen(k))) }) } } })
            }
        }
        putJsonArray("joints") { sk.bones.forEachIndexed { i, b -> if (b.t != null) add(buildJsonArray { add(JsonPrimitive(i)); add(JsonPrimitive(names[i] ?: b.k)) }) } }
    }.toString()

    /** the joints that can be dragged, for the dots over the figure */
    val jointBones: List<Int> = sk.bones.indices.filter { sk.bones[it].t != null }
}
