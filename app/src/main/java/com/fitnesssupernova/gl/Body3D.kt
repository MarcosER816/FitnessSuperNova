package com.fitnesssupernova.gl

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fitnesssupernova.anim.AvatarMotion
import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.data.AppColors
import com.fitnesssupernova.data.Muscle
import com.fitnesssupernova.data.MuscleCatalog
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.WeakHashMap
import java.util.zip.GZIPInputStream

object Body3DConfig {
    /** false in JVM tests, where there is no WebView or WebGL */
    @Volatile var enabled = true
}

/**
 * The avatar (tools/muscle_generator, built into assets/avatar/index.html): a WebGL2 page with muscles, fat and skin that
 * move with their fibers, in one WebView that the whole app shares. Every [Body3D] on screen asks for it; the one shown
 * last has it, and gets it back when the one above it leaves. The app talks to the page with FSN.set({...}) and hears
 * taps, "ready" and errors back through FSNHost; the avatar the user shapes in the editor is kept in the app's data.
 */
object Avatar {
    /** the user chose the app's own renderer (avatar/AvatarEngine.kt) */
    var native: () -> Boolean = { false }
    const val ORIGIN = "https://appassets.androidplatform.net/assets/avatar/"

    /** the user's avatar as the page keeps it (JSON), and how to keep a new one */
    var load: () -> String? = { null }
    var save: (String) -> Unit = {}

    enum class Status { LOADING, READY, ERROR }
    var status by mutableStateOf(Status.LOADING)
        private set
    var error by mutableStateOf("")
        private set
    /** the avatar editor's state while the app draws its panel (80_native.js: edState), and its muscle and joint lists */
    var ed by mutableStateOf<JSONObject?>(null)
        private set
    var edCat by mutableStateOf<JSONObject?>(null)
        private set

    /** tests: shows the editor's panel with a state taken from the page (no WebView there) */
    /** the native editor's state (avatar/AvatarEdit.kt) */
    fun nativeState(state: String?) { ed = state?.let { JSONObject(it) } }
    fun nativeCatalog(catalog: String?) { edCat = catalog?.let { JSONObject(it) } }

    fun preview(state: String?, catalog: String?) {
        ed = state?.let { JSONObject(it) }
        edCat = catalog?.let { JSONObject(it) }
    }

    /** runs one of the editor's controls (FSN.ed): [arg] is a String, a number, a Map or null */
    fun ed(cmd: String, arg: Any? = null) {
        if (native()) { com.fitnesssupernova.avatar.AvatarEngine.ed(cmd, arg); return }
        if (!ready) return
        send("FSN.ed(${quote(cmd)},${jsonOf(arg)})", raw = true)
    }

    private fun jsonOf(v: Any?): String = when (v) {
        null -> "null"
        is String -> quote(v)
        is Boolean -> v.toString()
        is Number -> if (v.toDouble().isFinite()) v.toString() else "0"
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") { (k, x) -> quote(k.toString()) + ":" + jsonOf(x) }
        else -> quote(v.toString())
    }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var web: AvatarWebView? = null
    private var wrap: MutableContextWrapper? = null
    private var pageLoaded = false
    private var ready = false
    /** the avatar the page has now: only one changed elsewhere (data import) is sent to it */
    private var known: String? = null
    private val slots = mutableListOf<Slot>()
    private val owner: Slot? get() = slots.lastOrNull()

    /** one place in the app that shows the avatar */
    class Slot {
        var props = BodyProps()
        var initialYaw = 0f
        var editor = false
        /** the app's colours for the editor's controls (CSS variables), or null */
        var theme: String? = null
        var onTap: (String?) -> Unit = {}
        var pickFilter: (Muscle) -> Boolean = { true }
        var container: FrameLayout? = null
        /** what this slot last told the page, per field */
        val sent = HashMap<String, String>()
        var shown = false
        var clockListener: (() -> Unit)? = null
    }

    /** starts loading the page, so the avatar is ready by the time a screen shows it */
    fun warm(ctx: Context) {
        if (!Body3DConfig.enabled) return
        view(ctx)
    }

    fun attach(slot: Slot) {
        if (slot in slots) return
        slots.add(slot)
        takeOver()
    }

    fun detach(slot: Slot) {
        val was = owner == slot
        slots.remove(slot)
        slot.props.clock?.listener = null
        if (!was) return
        web?.let { w -> (w.parent as? ViewGroup)?.removeView(w) }
        if (owner != null) takeOver() else send("""{"paused":true}""")
    }

    /** the slot's container is on screen: put the view in it if the slot has it */
    fun placed(slot: Slot) { if (owner == slot) takeOver() }

    private fun takeOver() {
        val s = owner ?: return
        val c = s.container ?: return
        val w = view(c.context)
        if (w.parent != c) {
            (w.parent as? ViewGroup)?.removeView(w)
            c.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        w.setBackgroundColor(s.props.background)
        s.sent.clear(); s.shown = false
        update(s)
    }

    /** tells the page what changed in this slot's props (everything, when it has just got the view) */
    fun update(s: Slot) {
        if (owner != s) return
        val w = web ?: return
        val p = s.props
        if (pageLoaded) w.setBackgroundColor(p.background)
        if (!ready) { if (pageLoaded) send("""{"background":"${hex(p.background)}"}"""); return }
        val clock = p.clock
        if (!s.editor && clock != null && (clock.listener == null || s.clockListener !== clock.listener)) {
            val f = { main.post { if (owner == s && s.props.clock === clock) sendClock(clock) }; Unit }
            clock.listener = f; s.clockListener = f
        }
        payload(s)?.let { send(it) }
    }

    /** FSN.set({...}) with what changed since the slot last told the page (everything after [Slot.sent] is cleared); null: nothing */
    fun payload(s: Slot): String? {
        val p = s.props
        val o = StringBuilder()
        fun put(k: String, v: String) {
            if (s.sent[k] == v) return
            s.sent[k] = v
            if (o.isNotEmpty()) o.append(',')
            o.append('"').append(k).append("\":").append(v)
        }
        put("paused", "false")
        put("background", "\"${hex(p.background)}\"")
        put("pickable", "true")
        s.theme?.let { put("theme", it) }
        if (s.editor) {
            put("mode", "\"native\"")
            put("motion", "null")
        } else {
            put("mode", "\"embed\"")
            put("controls", """{"layers":false,"views":false}""")
            load()?.let { a -> if (a != known) { known = a; if (o.isNotEmpty()) o.append(','); o.append("\"avatar\":").append(quote(a)) } }
            put("layer", "\"${p.layer}\"")
            put("deep", p.deep.toString())
            put("effort", p.effort.toString())
            val c = colors(p)
            put("colors", c.first); put("defaultColor", c.second)
            put("blink", p.blink?.let { """{"id":"$it","color":${p.blinkColor},"base":${p.defaultColor}}""" } ?: "null")
            val m = p.motion
            put("motion", if (m == null) "null" else motionJson(m, p, snap = !s.shown))
            p.clock?.let { put("clock", clockJson(it)) }
            // the camera: to the focused group, or the whole body from the asked side on first show (a movement frames itself)
            // seen from the side of the blinking muscle, or of the selected one when the view opens
            val face = p.blink ?: p.selected?.takeIf { !s.shown }
            val focus = p.focusGroup?.let { "${it.name}/${p.blink}" } ?: if (m != null && p.frameMotion) "~motion" else ""
            if (s.sent["focus"] != focus) {
                val ids = p.focusGroup?.let { g -> MuscleCatalog.inGroup(g).joinToString(",") { "\"${it.id}\"" } } ?: ""
                if (focus != "~motion") put("focus", """{"ids":[$ids],${if (p.focusGroup == null && !s.shown) "\"yaw\":${s.initialYaw}," else ""}${if (face != null) "\"face\":\"$face\"," else ""}"snap":${!s.shown}}""")
                s.sent["focus"] = focus
            }
        }
        s.shown = true
        return if (o.isNotEmpty()) "{$o}" else null
    }

    private fun quote(t: String) = buildString {
        append('"')
        for (c in t) when (c) {
            '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            '\u2028' -> append("\\u2028"); '\u2029' -> append("\\u2029")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
        append('"')
    }

    private fun clockJson(c: MotionClock) = """{"t":${c.now()},"run":${c.running}}"""
    private fun sendClock(c: MotionClock) { if (ready) send("""{"clock":${clockJson(c)}}""") }

    private val motions = WeakHashMap<Baked, Pair<String, String>>()
    private fun motionJson(b: Baked, p: BodyProps, snap: Boolean): String {
        val key = "m${System.identityHashCode(b)}-${p.motionKg}-${p.frameMotion}"
        val j = motions[b]?.takeIf { it.first == key }?.second
            ?: AvatarMotion.json(b, key, kg = p.motionKg, frame = p.frameMotion, snap = true).also { motions[b] = key to it }
        return if (snap) j else j.replaceFirst("\"snap\":true", "\"snap\":false")
    }

    /** the muscles' colours as the app paints them: {id: ARGB} and the colour of the rest; nulls for the avatar's own */
    private fun colors(p: BodyProps): Pair<String, String> {
        if (p.effort) return "null" to "null"
        val sb = StringBuilder("{")
        MuscleCatalog.muscles.forEachIndexed { i, m ->
            if (i > 0) sb.append(',')
            sb.append('"').append(m.id).append("\":").append(BodyColors.muscleColor(p, m, 0f))
        }
        sb.append('}')
        return sb.toString() to BodyColors.lerpColor(p.defaultColor, 0xFF15171D.toInt(), if (p.focusGroup != null) .78f else 0f).toString()
    }

    private fun hex(c: Int) = "#%06x".format(c and 0xFFFFFF)

    private fun send(json: String, raw: Boolean = false) {
        val w = web ?: return
        if (!pageLoaded) return
        w.evaluateJavascript(if (raw) "window.FSN&&$json" else "window.FSN&&FSN.set($json)", null)
    }

    private fun message(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        when (o.optString("type")) {
            "ready" -> {
                ready = true; status = Status.READY
                known = load()
                owner?.let { it.sent.clear(); it.shown = false; update(it) } ?: send("""{"paused":true}""")
            }
            "ed" -> ed = o
            "edcat" -> edCat = o
            "tap" -> {
                val s = owner ?: return
                val id = o.optString("id").takeIf { it.isNotEmpty() && it != "null" }
                val m = id?.let { MuscleCatalog.get(it) }?.takeIf { s.pickFilter(it) }
                if (m != null) s.container?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                s.onTap(m?.id)
            }
            "error" -> {
                val msg = o.optString("message")
                if (msg == "graphics lost") reload() else { status = Status.ERROR; error = msg }
            }
        }
    }

    /** loads the page again (after the graphics were lost, or when the user asks) */
    fun reload() {
        ready = false; pageLoaded = false; status = Status.LOADING
        web?.loadUrl(ORIGIN + "index.html")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun view(ctx: Context): AvatarWebView {
        wrap?.let { if (it.baseContext !== ctx) it.baseContext = ctx }
        web?.let { return it }
        val app = ctx.applicationContext
        if (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)
        val cw = MutableContextWrapper(ctx).also { wrap = it }
        val w = AvatarWebView(cw)
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }
        w.isVerticalScrollBarEnabled = false
        w.isHorizontalScrollBarEnabled = false
        w.overScrollMode = WebView.OVER_SCROLL_NEVER
        w.setBackgroundColor(owner?.props?.background ?: 0xFF0D0F14.toInt())
        w.addJavascriptInterface(Bridge(), "FSNHost")
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse = serve(app, request.url.toString())
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onPageFinished(view: WebView, url: String) {
                pageLoaded = true
                owner?.let { update(it) }
            }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                // the page's process ended (low memory): start a new view; the screen that shows the avatar gets it
                if (web === view) {
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                    web = null; wrap = null; ready = false; pageLoaded = false; status = Status.LOADING
                    main.post { if (web == null) takeOver() }
                }
                return true
            }
        }
        web = w
        ready = false; pageLoaded = false; status = Status.LOADING
        w.loadUrl(ORIGIN + "index.html")
        return w
    }

    /** the page and its files, from the app's assets; nothing from the network */
    private fun serve(ctx: Context, url: String): WebResourceResponse {
        fun none() = WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        if (!url.startsWith(ORIGIN)) return none()
        val path = url.removePrefix(ORIGIN).substringBefore('?').substringBefore('#').ifEmpty { "index.html" }
        if (".." in path || path.startsWith("/")) return none()
        return try {
            val headers = mapOf("Cache-Control" to "no-cache")
            if (path == "body.bin") {
                // the built body (geometry of muscles, fat and skin): the build unzips body.bin.gz into the APK as body.bin
                val data = runCatching { ctx.assets.open("avatar/body.bin") }.getOrNull()
                    ?: GZIPInputStream(ctx.assets.open("avatar/body.bin.gz"), 1 shl 16)
                WebResourceResponse("application/octet-stream", null, 200, "OK", headers, data)
            } else {
                val type = when (path.substringAfterLast('.')) {
                    "html" -> "text/html"; "js" -> "text/javascript"; "css" -> "text/css"; "json" -> "application/json"
                    "png" -> "image/png"; "svg" -> "image/svg+xml"; else -> "application/octet-stream"
                }
                WebResourceResponse(type, if (type.startsWith("text") || type.endsWith("json")) "utf-8" else null, 200, "OK", headers, ctx.assets.open("avatar/$path"))
            }
        } catch (e: java.io.IOException) { none() }
    }

    private class Bridge {
        @JavascriptInterface fun post(json: String) { main.post { message(json) } }
        @JavascriptInterface fun avatar(): String = runCatching { Avatar.load.invoke() }.getOrNull() ?: ""
        @JavascriptInterface fun save(json: String) { main.post { known = json; Avatar.save.invoke(json) } }
    }
}

/** The page's view: drags turn the figure instead of scrolling the screen. */
@SuppressLint("ViewConstructor")
class AvatarWebView(ctx: Context) : WebView(ctx) {
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        return super.onTouchEvent(event)
    }
}

/**
 * The interactive 3D avatar. Drag to rotate, pinch to zoom, tap to pick a muscle.
 * When [props.focusGroup] changes the camera flies to that group.
 */
@Composable
fun Body3D(
    props: BodyProps,
    modifier: Modifier = Modifier,
    pickFilter: (Muscle) -> Boolean = { true },
    /** camera angle around the body on first show (0 = front, 0.6 ≈ three-quarter view) */
    initialYaw: Float = 0f,
    onTap: (String?) -> Unit = {},
) {
    if (!Body3DConfig.enabled) {
        // JVM tests have no WebView: show a stand-in
        Box(modifier.background(Color(0xFF1B1F2A)), contentAlignment = Alignment.Center) {
            Text("3D body" + (props.focusGroup?.let { " · ${it.label}" } ?: "") + (if (props.deep) " · deep" else "") +
                (if (props.layer != LAYER_MUSCLE) " · ${props.layer}" else "") + (if (props.effort) " · effort" else ""), color = Color.Gray)
        }
        return
    }
    if (Avatar.native()) {
        com.fitnesssupernova.avatar.NativeBody3D(props, modifier, pickFilter, initialYaw, onTap)
        return
    }
    AvatarSlot(modifier) { s ->
        s.props = props; s.initialYaw = initialYaw; s.onTap = onTap; s.pickFilter = pickFilter
    }
}

/** The avatar with the generator's whole editor around it (build, pose, muscles, look), to shape one's own body. */
@Composable
fun AvatarEditor(modifier: Modifier = Modifier, colors: AppColors = AppColors()) {
    if (!Body3DConfig.enabled) {
        Box(modifier.background(Color(0xFF1B1F2A)), contentAlignment = Alignment.Center) { Text("Avatar editor", color = Color.Gray) }
        return
    }
    if (Avatar.native()) { com.fitnesssupernova.avatar.NativeAvatarEditor(modifier, colors.background.toInt(), colors.blue.toInt()); return }
    AvatarSlot(modifier) { s -> s.editor = true; s.props = BodyProps(background = colors.background.toInt()); s.theme = editorTheme(colors) }
}

/** The editor's controls in the app's colours (as ui/Theme.kt's Palette makes them). */
fun editorTheme(c: AppColors): String {
    val bg = c.background.toInt()
    fun hex(v: Int) = "\"#%06x\"".format(v and 0xFFFFFF)
    val white = 0xFFFFFFFF.toInt()
    return "{\"bg\":${hex(bg)},\"card\":${hex(BodyColors.lerpColor(bg, white, .06f))},\"up\":${hex(BodyColors.lerpColor(bg, white, .11f))}," +
        "\"line\":\"#ffffff1f\",\"ink\":\"#f1f3f8\",\"mut\":\"#9aa3b2\",\"acc\":${hex(c.purple.toInt())},\"sel\":${hex(c.blue.toInt())}}"
}

@Composable
private fun AvatarSlot(modifier: Modifier, set: (Avatar.Slot) -> Unit) {
    val slot = remember { Avatar.Slot() }
    set(slot)
    DisposableEffect(slot) {
        Avatar.attach(slot)
        onDispose { Avatar.detach(slot) }
    }
    SideEffect { Avatar.update(slot) }
    Box(modifier) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { ctx -> FrameLayout(ctx).also { slot.container = it; Avatar.placed(slot) } },
        )
        if (Avatar.status == Avatar.Status.ERROR) Column(
            Modifier.align(Alignment.Center).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("The 3D body could not start", color = Color.White)
            Text(Avatar.error, color = Color.Gray)
            TextButton({ Avatar.reload() }) { Text("Try again") }
        }
    }
}
