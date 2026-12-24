package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How the figure looks besides its build (the page's opt): skin tone, breast tissue, fibers, shadows. */
class Look(var tone: Double = .3, var breast: Boolean = true, var fib: Boolean = true, var sh: Boolean = true)

/**
 * The app's own avatar engine on the CPU: skeleton, fibers and the skin's share of the work, giving what the GPU needs for a
 * build and pose ([frame]). The page's 30_sim.js and 45_skin.js (updateSkin, skinU) and the build parts of 70_embed.js.
 */
class AvatarSim(st: JsonObject, private val meta: AvatarMeta, private val skinO0: FloatArray, private val skinBJ: IntArray, private val skinBW: FloatArray, private val PA: FloatArray) {
    val sk = Skeleton(st)
    val fb = Fibers(st, sk)
    val build get() = fb.build
    val look = Look()
    private val NU = fb.NU; private val NV = fb.NV; private val GW = fb.GW; private val NR = fb.NR
    private val sg = IntArray(NR) { meta.rows[it].sg }
    private val OUT = FloatArray(GW * NR * 3)
    val DEL = FloatArray(GW * NR * 4); val FAT = FloatArray(GW * NR * 4); val ACD = FloatArray(GW * NR * 4)
    private val PROF = doubleArrayOf(0.0, .87, 1.0, .87, 0.0)
    val sagO = DoubleArray(3)
    var layer = "muscle"
    var half = false
    var line = false
    private var bend = 0.0

    val effort by lazy { Effort(this) }
    val fit by lazy { MotionFit(this) }
    val range by lazy { Range(this, st) }

    init {
        fb.rebase(); fb.restWidths()
        pose()
    }

    /** the saved avatar (Prefs.avatar: the page's savedNow JSON) put on the figure (applySaved in 70_embed.js) */
    fun applySaved(json: String?) {
        val s = json?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return
        val b = s["b"]?.jsonObject ?: return
        fun num(o: JsonObject?, k: String, a: Double, c: Double, d: Double) = o?.get(k)?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() }?.coerceIn(a, c) ?: d
        build.fem = if ((b["fem"]?.jsonPrimitive?.doubleOrNull ?: 0.0) > .5) 1.0 else 0.0
        build.bust = num(b, "bust", 0.0, 100.0, 45.0); build.mass = num(b, "mass", 0.0, 100.0, 50.0); build.fat = num(b, "fat", 4.0, 45.0, 13.0)
        build.place = num(b, "place", -100.0, 100.0, 0.0)
        val fr = b["fr"] as? JsonObject; val reg = b["reg"] as? JsonObject
        for ((k, lim) in FRAME) build.fr[k] = num(fr, k, lim[0], lim[1], lim[2])
        for (k in build.reg.keys.toList()) build.reg[k] = num(reg, k, -100.0, 100.0, 0.0)
        look.tone = num(s, "tone", 0.0, 1.0, .3)
        look.breast = s["br"]?.jsonPrimitive?.booleanOrNull != false
        look.fib = s["fib"]?.jsonPrimitive?.booleanOrNull != false
        look.sh = s["sh"]?.jsonPrimitive?.booleanOrNull != false
        fb.rebase(); fb.restWidths()
    }

    /** the current angles solved: bones, then fibers (no collisions or effort yet) */
    fun pose() {
        sk.solveFK(); sk.plantToes(); fb.solveFibers()
    }

    /**
     * One step of the simulation (simulate in 60_app.js): the pose solved, who works to hold it, and the time behind it.
     * [moving]: the pose changes every frame (fewer effort sweeps); [settle]: jump to rest, no lag or jiggle.
     */
    fun step(dt: Double, moving: Boolean, settle: Boolean): Boolean {
        fb.glideOn = !settle; fb.glideMore = false
        sk.solveFK()
        val undo = range.resolveLegs(); val undoA = range.resolveArms()
        sk.plantToes(); fb.solveFibers()
        for (r in fb.rows) r.g = fb.growth(r)
        effort.solveEffort(if (moving) 10 else 30)
        undoA?.invoke(); undo?.invoke()
        return effort.liveStep(dt, settle) || fb.glideMore
    }

    /** standing still, everything settled: the frame for views without a movement */
    fun restFrame(): AvatarFrame {
        effort.brace.clear(); effort.braceBy = 0.0
        step(.016, false, true)
        return frame()
    }


    // ---------- movements (75_motion.js) ----------
    var mot: Mot? = null
        private set
    /** points of the body (as in the app): bone, rest position, radius, kind (1 trunk, 2 seat, 4 foot, 8 limb) */
    internal class Pt(val b: Int, val p: DoubleArray, val r: Double, val kind: Int)
    internal val PT: List<Pt> = ArrayList<Pt>().also { L ->
        fun a(k: String, p: DoubleArray, r: Double, kind: Int) = L.add(Pt(sk.bi[k]!!, p, r, kind))
        a("pelvis", doubleArrayOf(0.0, .93, -.03), .12, 1); a("l3", doubleArrayOf(0.0, 1.12, -.03), .12, 1); a("t2", doubleArrayOf(0.0, 1.28, -.03), .13, 1)
        a("t3", doubleArrayOf(0.0, 1.38, -.04), .12, 1); a("neck", doubleArrayOf(0.0, 1.63, .02), .11, 1)
        for (S in listOf("L", "R")) {
            val x = if (S == "L") 1.0 else -1.0
            a("pelvis", doubleArrayOf(.09 * x, .80, -.03), .075, 2); a("girdle$S", doubleArrayOf(.17 * x, 1.42, -.03), .07, 1); a("hip$S", doubleArrayOf(.10 * x, .68, 0.0), .085, 10)
            a("hip$S", doubleArrayOf(.105 * x, .49, .01), .06, 8); a("knee$S", doubleArrayOf(.11 * x, .28, 0.0), .055, 8); a("knee$S", doubleArrayOf(.117 * x, .075, -.01), .075, 4)
            a("ankle$S", doubleArrayOf(.13 * x, .02, .15), .02, 4); a("ankle$S", doubleArrayOf(.117 * x, .03, -.06), .03, 4); a("shoulder$S", doubleArrayOf(.22 * x, 1.27, -.02), .05, 8)
            a("shoulder$S", doubleArrayOf(.255 * x, 1.13, -.03), .045, 8); a("elbow$S", doubleArrayOf(.285 * x, 1.0, -.015), .04, 8); a("elbow$S", doubleArrayOf(.315 * x, .88, 0.0), .035, 8)
            a("wrist$S", doubleArrayOf(.34 * x, .74, 0.0), .03, 8)
        }
    }
    /** the body points (bone, rest point, radius before [roundK]), for tests */
    internal fun ptList() = PT.map { Triple(it.b, it.p, it.r) }
    internal val SHIN = PT.filter { sk.bones[it.b].k.startsWith("knee") || sk.bones[it.b].k.startsWith("ankle") }
    internal fun roundK() = build.fr["height"]!! / 180 * (1 + .18 * (build.mass - 50) / 50) + fb.fatMax() * 4
    internal fun lowestOf(kinds: Int, list: List<Pt> = PT): Double {
        var y = 1e9; val k = roundK()
        for (p in list) if (p.kind and kinds != 0) y = minOf(y, sk.ptB(p.b, p.p)[1] - p.r * k)
        return y
    }
    private val SOLE = arrayOf(doubleArrayOf(.115, 0.0, -.06, 0.0), doubleArrayOf(.1, 0.0, .12, 0.0), doubleArrayOf(.16, 0.0, .1, 0.0), doubleArrayOf(.1, .002, .2, 1.0), doubleArrayOf(.15, .002, .16, 1.0))
    private fun soleY(): Double {
        var y = 1e9
        for (S in listOf("L", "R")) for (q in SOLE) y = minOf(y, sk.ptB(sk.bi[(if (q[3] > 0) "toes" else "ankle") + S]!!, doubleArrayOf(if (S == "L") q[0] else -q[0], q[1], q[2]))[1])
        return y
    }
    private fun mid(a: DoubleArray, b: DoubleArray) = DoubleArray(3) { (a[it] + b[it]) * .5 }
    internal fun bp(k: String, p: DoubleArray) = sk.ptB(sk.bi[k]!!, p)
    private fun jp(k: String) = sk.JP[sk.bi[k]!!].copyOf()
    /** named points the app and the figure share */
    fun anch(k: String): DoubleArray? = when (k) {
        "gripL" -> jp("gripL"); "gripR" -> jp("gripR"); "grips" -> mid(jp("gripL"), jp("gripR"))
        "feet" -> mid(bp("ankleL", doubleArrayOf(.125, .025, .09)), bp("ankleR", doubleArrayOf(-.125, .025, .09)))
        "shinL" -> bp("kneeL", doubleArrayOf(.117, .14, -.01)); "shinR" -> bp("kneeR", doubleArrayOf(-.117, .14, -.01))
        "shins" -> mid(bp("kneeL", doubleArrayOf(.117, .14, -.01)), bp("kneeR", doubleArrayOf(-.117, .14, -.01)))
        "hips" -> bp("pelvis", doubleArrayOf(0.0, .86, .15)); "footL" -> bp("ankleL", doubleArrayOf(.125, .025, .09)); "footR" -> bp("ankleR", doubleArrayOf(-.125, .025, .09))
        "back" -> bp("t3", doubleArrayOf(0.0, 1.46, -.12)); "ankles" -> mid(jp("ankleL"), jp("ankleR")); "knees" -> mid(jp("kneeL"), jp("kneeR"))
        else -> null
    }

    /** where the figure has to move so that it rests on the same thing as the app's body */
    private fun anchorShift(): DoubleArray {
        val m = mot ?: return DoubleArray(3)
        val rf = m.ref ?: return DoubleArray(3)
        if (m.anchorY == null && m.anchorKinds == 0 && m.anchorXz == null && m.anchorXyz == null) return DoubleArray(3)
        val ref = m.lerp3(rf); val d = DoubleArray(3)
        val at = m.anchorXyz ?: m.anchorXz
        if (at != null) anch(at)?.let { p -> d[0] = ref[0] - p[0]; d[2] = ref[2] - p[2]; if (m.anchorXyz != null) d[1] = ref[1] - p[1] }
        when {
            m.anchorY == "sole" -> d[1] = -soleY()
            m.anchorY == "shin" -> d[1] = ref[1] - lowestOf(15, SHIN)
            m.anchorKinds != 0 -> d[1] = ref[1] - lowestOf(m.anchorKinds)
        }
        d[1] += fit.lift
        return d
    }

    /** play [m] (null: stand); the same key again changes nothing */
    fun setMotion(m: Mot?) {
        if (m?.key == mot?.key && (m == null) == (mot == null)) return
        if (m == null) {
            mot = null; effort.brace.clear(); effort.braceBy = 0.0; sk.rootOn = false; sk.handsSet = false; sk.kgL = 0.0; sk.kgR = 0.0; fb.gripScale()
            for (b in sk.bones) b.a = Ang()
            props = null
            return
        }
        mot = m
        effort.braceBy = 1.0
        sk.handsSet = true; sk.kgL = m.holdL; sk.kgR = m.holdR; fb.gripScale()
        sk.rootOn = true; sk.anchorShift = { anchorShift() }
        buildProps(m)
        // the equipment that stays put, moved back where this avatar is bigger than the planning body
        // (as the figure is drawn: the arms and legs kept out of the body)
        fit.clearPieces(m) { f ->
            motionPose(f / m.fps)
            val uL = range.resolveLegs(); val uA = range.resolveArms()
            if (uL == null && uA == null) null else { { uA?.invoke(); uL?.invoke(); sk.solveFK() } }
        }
    }

    /** the pose at [t] seconds into the movement (its speed already counted); true while it moves */
    fun motionPose(t: Double): Boolean {
        val m = mot ?: return false
        val moving = m.at(t)
        val nj = m.bones.size
        for (j in 0 until nj) {
            val b = sk.bi[m.bones[j]]?.let { sk.bones[it] } ?: continue
            val a = Ang(m.lerpF(m.A, nj * 3, j * 3), m.lerpF(m.A, nj * 3, j * 3 + 1), m.lerpF(m.A, nj * 3, j * 3 + 2))
            if (b.t == "wrist") a.g = 100 * m.grip[if (b.sx > 0) 0 else 1]
            b.a = a
        }
        val r = DoubleArray(12) { m.lerpF(m.P, 12, it) }
        val x = nrm(doubleArrayOf(r[0], r[4], r[8]))
        var y = doubleArrayOf(r[1], r[5], r[9])
        val dxy = x[0] * y[0] + x[1] * y[1] + x[2] * y[2]
        y = nrm(doubleArrayOf(y[0] - x[0] * dxy, y[1] - x[1] * dxy, y[2] - x[2] * dxy))
        val z = doubleArrayOf(x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0])
        val R = sk.rootR
        R[0] = x[0]; R[1] = y[0]; R[2] = z[0]; R[3] = x[1]; R[4] = y[1]; R[5] = z[1]; R[6] = x[2]; R[7] = y[2]; R[8] = z[2]
        sk.rootJ[0] = r[1] * .93 + r[3]; sk.rootJ[1] = r[5] * .93 + r[7]; sk.rootJ[2] = r[9] * .93 + r[11]
        effort.brace.clear()
        for ((id, v) in m.work) effort.brace[id] = m.lerpF(v, 1)
        // the hands and feet to what the app's touched, with this avatar's proportions
        fit.fit(m)
        return moving
    }

    // ---------- the equipment: boxes and cylinders ----------
    /** the pieces' meshes: per vertex x, y, z, nx, ny, nz; colours linear */
    class Props(val base: List<Pair<Int, Array<DoubleArray>>>, val C: FloatArray, val nv: Int) { val D = FloatArray(nv * 12) }
    var props: Props? = null
        private set
    private fun buildProps(m: Mot) {
        props = null
        if (m.pieces.isEmpty()) return
        val base = ArrayList<Pair<Int, Array<DoubleArray>>>(); val C = ArrayList<Float>(); var nv = 0
        for (p in m.pieces) {
            val mesh = if (p.s == 1) UNIT_BOX else UNIT_CYL
            val c = listOf((p.c shr 16) and 255, (p.c shr 8) and 255, p.c and 255).map { Math.pow(it / 255.0, 2.2).toFloat() }
            base.add(nv to mesh)
            repeat(mesh.size) { C.add(c[0]); C.add(c[1]); C.add(c[2]); C.add(0f) }
            nv += mesh.size
        }
        props = Props(base, C.toFloatArray(), nv)
    }

    /** each piece where the app put it, moved with the part of the figure it is attached to; a cable is stretched to the hand */
    fun propUpdate() {
        val P = props ?: return
        val m = mot ?: return
        val np = m.pieces.size; val D = P.D
        val delta = HashMap<String, DoubleArray>()
        fun shift(k: String): DoubleArray = delta.getOrPut(k) { val o = m.pts[k]; val f = anch(k); if (o != null && f != null) { val q = m.lerp3(o); doubleArrayOf(f[0] - q[0], f[1] - q[1], f[2] - q[2]) } else DoubleArray(3) }
        for (i in 0 until np) {
            val p = m.pieces[i]
            var r = DoubleArray(12) { m.lerpF(m.R, np * 12, i * 12 + it) }
            val a = p.a
            if (a.startsWith("~")) {
                val d = shift(a.substring(1)); val ay = doubleArrayOf(r[1], r[5], r[9]); val c = doubleArrayOf(r[3], r[7], r[11])
                val A = DoubleArray(3) { c[it] - ay[it] * .5 }; val B = DoubleArray(3) { c[it] + ay[it] * .5 + d[it] }
                val n = DoubleArray(3) { B[it] - A[it] }; val l = vlen(n).takeIf { it != 0.0 } ?: 1e-4; val u = DoubleArray(3) { n[it] / l }
                val rad = Math.sqrt(r[0] * r[0] + r[4] * r[4] + r[8] * r[8])
                val w = if (Math.abs(u[1]) < .9) nrm(doubleArrayOf(-u[2], 0.0, u[0])) else nrm(doubleArrayOf(0.0, u[2], -u[1]))
                val v = doubleArrayOf(w[1] * u[2] - w[2] * u[1], w[2] * u[0] - w[0] * u[2], w[0] * u[1] - w[1] * u[0])
                val C = DoubleArray(3) { (A[it] + B[it]) * .5 }
                r = doubleArrayOf(w[0] * rad, n[0], v[0] * rad, C[0], w[1] * rad, n[1], v[1] * rad, C[1], w[2] * rad, n[2], v[2] * rad, C[2])
            } else if (a.isNotEmpty()) { val d = shift(a); r[3] += d[0]; r[7] += d[1]; r[11] += d[2] }
            else fit.off[i]?.let { d -> r[3] += d[0]; r[7] += d[1]; r[11] += d[2] }
            val c0 = doubleArrayOf(r[0], r[4], r[8]); val c1 = doubleArrayOf(r[1], r[5], r[9]); val c2 = doubleArrayOf(r[2], r[6], r[10])
            fun q(c: DoubleArray) = (c[0] * c[0] + c[1] * c[1] + c[2] * c[2]).takeIf { it != 0.0 } ?: 1.0
            val q0 = q(c0); val q1 = q(c1); val q2 = q(c2)
            val (o, mesh) = P.base[i]
            for (j in mesh.indices) {
                val vv = mesh[j]; val x = (o + j) * 12
                val Px = r[0] * vv[0] + r[1] * vv[1] + r[2] * vv[2] + r[3]; val Py = r[4] * vv[0] + r[5] * vv[1] + r[6] * vv[2] + r[7]; val Pz = r[8] * vv[0] + r[9] * vv[1] + r[10] * vv[2] + r[11]
                val N = nrm(DoubleArray(3) { c0[it] * vv[3] / q0 + c1[it] * vv[4] / q1 + c2[it] * vv[5] / q2 })
                val up = if (Math.abs(N[1]) < .9) doubleArrayOf(0.0, 1.0, 0.0) else doubleArrayOf(1.0, 0.0, 0.0)
                val T = nrm(doubleArrayOf(N[1] * up[2] - N[2] * up[1], N[2] * up[0] - N[0] * up[2], N[0] * up[1] - N[1] * up[0]))
                D[x] = Px.toFloat(); D[x + 1] = Py.toFloat(); D[x + 2] = Pz.toFloat(); D[x + 3] = -1f
                D[x + 4] = N[0].toFloat(); D[x + 5] = N[1].toFloat(); D[x + 6] = N[2].toFloat(); D[x + 7] = 0f
                D[x + 8] = T[0].toFloat(); D[x + 9] = T[1].toFloat(); D[x + 10] = T[2].toFloat(); D[x + 11] = 0f
            }
        }
    }

    // ---------- loads ----------
    /** body weight, kg (30_sim.js weight) */
    fun weight(): Double { val h = build.fr["height"]!! / 100; val m = build.mass; return h * h * mix(19.1 + .0457 * m + .00028 * m * m, 14.64 + .000625 * m * m, build.fem) / (1 - build.fat / 100) }
    class Force(val b: Int, val p: DoubleArray, val f: DoubleArray)
    class Loads(val list: List<Force>, val down: Double)
    private val hand = meta.GRIP.map { it.toDouble() }.toDoubleArray()
    /** weight held in each hand without a movement (the page's handKg) */
    var handKg = 0.0
    private val ANCH_BONE = mapOf("gripL" to "gripL", "gripR" to "gripR", "feet" to "ankleL", "shinL" to "kneeL", "shinR" to "kneeR", "hips" to "pelvis", "back" to "t3")
    /** what the weights in the hands (and on the back, hips, feet or shins) pull with, in newtons, and where */
    fun loadsNow(): Loads {
        val list = ArrayList<Force>(); var down = 0.0
        val m = mot
        if (m == null) {
            if (handKg != 0.0) for (S in listOf("L", "R")) {
                val b = sk.bi["wrist$S"]!!
                list.add(Force(b, sk.ptB(b, if (S == "L") hand else doubleArrayOf(-hand[0], hand[1], hand[2])), doubleArrayOf(0.0, -handKg * Effort.GR, 0.0))); down += handKg * Effort.GR
            }
            return Loads(list, down)
        }
        for (L in m.loads) {
            val split = when (L.at) { "grips" -> listOf("gripL", "gripR"); "feet" -> listOf("feetL", "feetR"); "shins" -> listOf("shinL", "shinR"); else -> listOf(L.at) }
            for (k in split) {
                val p = when (k) { "feetL" -> bp("ankleL", doubleArrayOf(.125, .025, .09)); "feetR" -> bp("ankleR", doubleArrayOf(-.125, .025, .09)); else -> anch(k) } ?: continue
                val b = sk.bi[when (k) { "feetL" -> "ankleL"; "feetR" -> "ankleR"; else -> ANCH_BONE[k] ?: "pelvis" }]!!
                val kg = L.kg / split.size
                var dir = L.pulley?.let { q -> DoubleArray(3) { q[it] - p[it] } } ?: L.dir?.let { d -> DoubleArray(3) { -d[it] } } ?: doubleArrayOf(0.0, -1.0, 0.0)
                val l = vlen(dir).takeIf { it != 0.0 } ?: 1.0
                dir = DoubleArray(3) { dir[it] * kg * Effort.GR / l }
                list.add(Force(b, p, dir)); down -= min(0.0, dir[1])
            }
        }
        return Loads(list, down)
    }
    class Contact(val b: Int, val p: DoubleArray, val f: Double)
    class Contacts(val feet: Double, val list: List<Contact>)
    /** what holds the body up besides the feet on the floor: the bar in the hands, a bench, a seat, the knees, the floor */
    fun contactsNow(tot: Double): Contacts {
        val s = mot?.support
        if (s == null || s == "feet") return Contacts(1.0, emptyList())
        if (s == "hang" || s == "dip") return Contacts(0.0, listOf("L", "R").map { S -> Contact(sk.bi["wrist$S"]!!, jp("grip$S"), tot / 2) })
        val kinds = mapOf("knees" to (4 or 8), "floor" to 15, "bench" to 3, "seat" to 2, "upper_back" to 1)[s] ?: 15
        val list0 = if (s == "knees") SHIN else PT
        val k = roundK(); val lo = lowestOf(kinds, list0)
        val on = list0.filter { it.kind and kinds != 0 && sk.ptB(it.b, it.p)[1] - it.r * k < lo + .04 }
        val feet = if (s == "seat") .25 else if (s == "upper_back") .5 else if (s == "bench" && soleY() < .03) .4 else 0.0
        val f = tot * (1 - feet) / max(1, on.size)
        return Contacts(feet, on.map { p -> val w = sk.ptB(p.b, p.p); Contact(p.b, doubleArrayOf(w[0], w[1] - p.r * k, w[2]), f) })
    }

    // ---------- fat ----------
    fun tissue() = look.breast && build.fem > .5 && !line && (layer == "muscle" || half)
    internal fun fatPlD(): DoubleArray { val p = build.place / 100; return if (p > 0) doubleArrayOf(1 - .68 * p, 1 + .55 * p) else doubleArrayOf(1 - .28 * p, 1 + .68 * p) }
    private fun fatPl(): FloatArray = fatPlD().let { floatArrayOf(it[0].toFloat(), it[1].toFloat()) }
    private fun tab(L: Array<DoubleArray>, x: Double): Double {
        var i = 0
        while (i < L.size - 2 && x > L[i + 1][0]) i++
        return mix(L[i][1], L[i + 1][1], (x - L[i][0]) / (L[i + 1][0] - L[i][0]))
    }
    internal fun femC(): DoubleArray {
        val p = build.place / 100
        return doubleArrayOf(
            tab(arrayOf(doubleArrayOf(4.0, .03), doubleArrayOf(12.0, .24), doubleArrayOf(18.0, .52), doubleArrayOf(28.0, 1.0), doubleArrayOf(36.0, 1.46), doubleArrayOf(45.0, 2.0)), build.fat) * (1 + (if (p > 0) .28 else .22) * p),
            tab(arrayOf(doubleArrayOf(4.0, .02), doubleArrayOf(12.0, .18), doubleArrayOf(18.0, .42), doubleArrayOf(28.0, 1.0), doubleArrayOf(36.0, 2.2), doubleArrayOf(45.0, 3.9)), build.fat) * (1 - (if (p > 0) .42 else .45) * p))
    }
    private fun femG(up: Double): Double { val f = build.fat; return if (f < 21) .06 + .94 * clamp((f - 4) / 17, 0.0, 1.0).pow(1.15) else 1 + up * (f - 21) / 12 }
    internal fun bustC(): DoubleArray {
        val T = arrayOf(doubleArrayOf(4.0, .42), doubleArrayOf(12.0, .68), doubleArrayOf(21.0, 1.0), doubleArrayOf(28.0, 1.22), doubleArrayOf(36.0, 1.46), doubleArrayOf(45.0, 1.72))
        val f = build.fat
        var i = 0
        while (i < 4 && f > T[i + 1][0]) i++
        val x = .083 * (.12 + .88 * build.bust / 100) * mix(T[i][1], T[i + 1][1], clamp((f - T[i][0]) / (T[i + 1][0] - T[i][0]), 0.0, 1.0))
        return doubleArrayOf(if (x > .075) .075 + .045 * (1 - exp((.075 - x) / .045)) else x, .02 + .10 * sst(18.0, 45.0, f))
    }
    private fun defGain() = mix(.8, 1.5, sst(8.0, 24.0, build.fat)) * mix(1.0, .25, sst(30.0, 48.0, build.fat)) * mix(1.0, .82, build.fem)

    /** what the skin passes are told for the current build and pose (skinU in 45_skin.js) */
    fun skinU(): SkinU {
        val df = if (layer == "muscle" || fb.rows.none { it.df > .01 }) 0.0 else defGain()
        val b = bustC()
        fun h(S: String) = sk.bone("hip$S").a.let { sst(30.0, 90.0, hypot(it.x, it.z)) }
        fun r(S: String): Double {
            val a = sk.bone("shoulder$S").a; val g = sk.bone("girdle$S").a
            return max(max(sst(4.0, 24.0, hypot(g.z, g.y)) * .5, sst(60.0, 130.0, hypot(a.x, a.z)) * .55), sst(25.0, 75.0, abs(a.y)))
        }
        val v = doubleArrayOf(h("L"), h("R"), r("L"), r("R"))
        bend = v.max()
        val steps = ArrayList<FloatArray>()
        val kx = .30 + .38 * max(build.fem * sst(6.0, 20.0, build.fat), sst(40.0, 10.0, build.mass))
        val n = if (build.fem > .5) 5 + Math.round(6 * sst(12.0, 24.0, build.fat)).toInt() else 5
        repeat(n) { steps.add(floatArrayOf(0f, kx.toFloat(), .85f)) }
        if (bend > .04) repeat(18) { steps.add(floatArrayOf(0f, 0f, 0f)) }
        steps.add(floatArrayOf(1f, 0f, 0f))
        repeat(4) { steps.add(floatArrayOf(0f, .16f, .85f)) }
        if (df != 0.0) steps.add(floatArrayOf(2f, 0f, 0f))
        val fc = femC()
        fun f(vararg d: Double) = FloatArray(d.size) { d[it].toFloat() }
        return SkinU(
            f(df, sst(9.0, 26.0, build.fat)), fb.fatMax().toFloat(), (.40 + .60 * sst(6.0, 21.0, build.fat)).toFloat(),
            if (tissue() && layer == "muscle") f(0.0, 0.0, 0.0) else f(fc[0], fc[1], femG(.45)), build.fem.toFloat(),
            (.005 + .034 * max(0.0, build.mass - 50) / 50 + .02 * max(0.0, max(build.reg["back"] ?: 0.0, build.reg["chest"] ?: 0.0)) / 100).toFloat(),
            f(build.fem * b[0], b[1]), fatPl(), f(*v),
            f(*listOf("elbowL" to (30.0 to 90.0), "elbowR" to (30.0 to 90.0), "kneeL" to (30.0 to 95.0), "kneeR" to (30.0 to 95.0)).map { (k, ab) -> sst(ab.first, ab.second, sk.bone(k).a.x) }.toDoubleArray()),
            steps, (if (layer == "muscle") (if (tissue()) .0004 else .012) else if (layer == "skin") .0016 else .0004).toFloat(),
            f(sagO[0] * 16, -.24 + sagO[1] * 16, sagO[2] * 16))
    }

    /** the outermost point of every muscle at each node of its grid */
    private fun outer(o: FloatArray) {
        val G = fb.GRID
        for (r in fb.rows) {
            val g0 = r.i * GW * 4; val s = sg[r.i]
            for (v in 0 until NV) for (j in 0 until NU) {
                val g = g0 + (v * NU + j) * 4; val a = g0 + (v * NU + max(j - 1, 0)) * 4; val b = g0 + (v * NU + minOf(j + 1, NU - 1)) * 4
                val c = g0 + (max(v - 1, 0) * NU + j) * 4; val d = g0 + (minOf(v + 1, NV - 1) * NU + j) * 4
                val tx = G[b] - G[a].toDouble(); val ty = G[b + 1] - G[a + 1].toDouble(); val tz = G[b + 2] - G[a + 2].toDouble()
                val sx = G[d] - G[c].toDouble(); val sy = G[d + 1] - G[c + 1].toDouble(); val sz = G[d + 2] - G[c + 2].toDouble()
                val nx = ty * sz - tz * sy; val ny = tz * sx - tx * sz; val nz = tx * sy - ty * sx
                val l = G[g + 3] * PROF[v] * s / (sqrt(nx * nx + ny * ny + nz * nz).takeIf { it != 0.0 } ?: 1.0)
                val k = (g shr 2) * 3
                o[k] = (G[g] + nx * l).toFloat(); o[k + 1] = (G[g + 1] + ny * l).toFloat(); o[k + 2] = (G[g + 2] + nz * l).toFloat()
            }
        }
    }

    /** the CPU half of carrying the skin to the pose and build (updateSkin in 45_skin.js) */
    fun skinCpu() {
        outer(OUT)
        val BM = sk.BM; val O0 = skinO0; val bJ = skinBJ; val bW = skinBW
        for (a in 0 until GW * NR) {
            val p = a * 3; val x = O0[p].toDouble(); val y = O0[p + 1].toDouble(); val z = O0[p + 2].toDouble()
            var u = 0.0; var v = 0.0; var w = 0.0
            for (k in a * 4 until a * 4 + 4) {
                val m = bW[k].toDouble(); if (m == 0.0) continue
                val q = bJ[k] * 12
                u += m * (BM[q] * x + BM[q + 1] * y + BM[q + 2] * z + BM[q + 3]); v += m * (BM[q + 4] * x + BM[q + 5] * y + BM[q + 6] * z + BM[q + 7]); w += m * (BM[q + 8] * x + BM[q + 9] * y + BM[q + 10] * z + BM[q + 11])
            }
            DEL[a * 4] = (OUT[p] - u).toFloat(); DEL[a * 4 + 1] = (OUT[p + 1] - v).toFloat(); DEL[a * 4 + 2] = (OUT[p + 2] - w).toFloat()
        }
        val G = fb.GRID
        for (r in fb.rows) {
            val g0 = r.i * GW; val s = r.fs; val f = if (r.ff.isNaN()) s else r.ff; val o = r.fo
            for (v in 0 until NV) for (j in 0 until NU) {
                val g = g0 + v * NU + j
                val sw = fb.SWL[g] * (.35 + .65 * PROF[v])
                val b = if (o != null) sin(PI * j / (NU - 1)) else 0.0
                if (s > 0) {
                    val q = fb.fib[r.f0 + (if (r.sheet) v else 0)].sl[j].toDouble()
                    if (q != 0.0) {
                        val a = (g - (if (j > 0) 1 else 0)) * 4; val bb = (g + (if (j < NU - 1) 1 else 0)) * 4
                        val x = G[bb] - G[a].toDouble(); val y = G[bb + 1] - G[a + 1].toDouble(); val z = G[bb + 2] - G[a + 2].toDouble()
                        val l = .87 * q / (sqrt(x * x + y * y + z * z).takeIf { it != 0.0 } ?: 1.0)
                        DEL[g * 4] = (DEL[g * 4] - x * l).toFloat(); DEL[g * 4 + 1] = (DEL[g * 4 + 1] - y * l).toFloat(); DEL[g * 4 + 2] = (DEL[g * 4 + 2] - z * l).toFloat()
                    }
                }
                ACD[g * 4] = r.df.toFloat(); DEL[g * 4 + 3] = (sw * s).toFloat(); FAT[g * 4 + 3] = (sw * f).toFloat()
                for (k in 0 until 3) FAT[g * 4 + k] = if (o != null) (o[k] * b).toFloat() else 0f
            }
        }
    }

    /** live values of the muscles for the GPU: activation, strain, state (the view fills it in), k%23 */
    private fun dyn(): FloatArray {
        val a = FloatArray(NR * 8)
        for (r in fb.rows) { val o = r.i * 8; a[o] = fb.ACTV[r.i]; a[o + 1] = fb.STR[r.i]; a[o + 3] = (r.k % 23).toFloat() }
        return a
    }

    /** grid, skin and live values for the current state, as the GPU takes them */
    fun frame(): AvatarFrame {
        fb.buildGrid()
        skinCpu()
        return AvatarFrame(sk.BM.copyOf(), fb.GRID.copyOf(), PA, dyn(), DEL.copyOf(), FAT.copyOf(), ACD.copyOf(), fb.X.copyOf(), fb.XN.copyOf(), skinU())
    }

    companion object {
        val UNIT_CYL: Array<DoubleArray> = ArrayList<DoubleArray>().also { v ->
            val n = 18
            for (i in 0 until n) {
                val a0 = 2 * PI * i / n; val a1 = 2 * PI * (i + 1) / n; val x0 = sin(a0); val z0 = Math.cos(a0); val x1 = sin(a1); val z1 = Math.cos(a1)
                for (q in listOf(doubleArrayOf(x0, -.5, z0, x0, 0.0, z0), doubleArrayOf(x1, -.5, z1, x1, 0.0, z1), doubleArrayOf(x1, .5, z1, x1, 0.0, z1), doubleArrayOf(x0, -.5, z0, x0, 0.0, z0),
                    doubleArrayOf(x1, .5, z1, x1, 0.0, z1), doubleArrayOf(x0, .5, z0, x0, 0.0, z0), doubleArrayOf(0.0, .5, 0.0, 0.0, 1.0, 0.0), doubleArrayOf(x0, .5, z0, 0.0, 1.0, 0.0),
                    doubleArrayOf(x1, .5, z1, 0.0, 1.0, 0.0), doubleArrayOf(0.0, -.5, 0.0, 0.0, -1.0, 0.0), doubleArrayOf(x1, -.5, z1, 0.0, -1.0, 0.0), doubleArrayOf(x0, -.5, z0, 0.0, -1.0, 0.0))) v.add(q)
            }
        }.toTypedArray()
        val UNIT_BOX: Array<DoubleArray> = ArrayList<DoubleArray>().also { v ->
            for (f in listOf(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0), doubleArrayOf(-1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 1.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 1.0, 0.0, 0.0),
                doubleArrayOf(0.0, -1.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0), doubleArrayOf(0.0, 0.0, 1.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, -1.0, 0.0, 1.0, 0.0, 1.0, 0.0, 0.0))) {
                fun c(a: Double, b: Double) = DoubleArray(3) { f[it] * .5 + f[3 + it] * a + f[6 + it] * b }
                val q = listOf(c(-.5, -.5), c(.5, -.5), c(.5, .5), c(-.5, .5))
                for (k in intArrayOf(0, 1, 2, 0, 2, 3)) v.add(doubleArrayOf(q[k][0], q[k][1], q[k][2], f[0], f[1], f[2]))
            }
        }.toTypedArray()

        /** the frame sliders: lowest, highest, default (30_sim.js FRAME) */
        val FRAME = mapOf("height" to doubleArrayOf(150.0, 210.0, 180.0), "shoulders" to doubleArrayOf(-100.0, 100.0, 0.0), "hips" to doubleArrayOf(-100.0, 100.0, 0.0),
            "torso" to doubleArrayOf(-100.0, 100.0, 0.0), "legs" to doubleArrayOf(-100.0, 100.0, 0.0), "arms" to doubleArrayOf(-100.0, 100.0, 0.0), "head" to doubleArrayOf(-100.0, 100.0, 0.0))
    }
}
