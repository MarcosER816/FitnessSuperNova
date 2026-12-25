package com.fitnesssupernova.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.rememberHaptic
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The camera counts the set's reps: it finds the person's joints (MediaPipe, on the phone; nothing is saved or sent),
 * follows the joint the exercise moves most ([RepCounter]) and says each rep out loud. Every rep goes to [onReps], so
 * the set's reps fill in by themselves. [key] changes with the set: the count starts again from zero.
 */
@Composable
fun CameraReps(movement: Movement?, target: Int?, key: Any, modifier: Modifier = Modifier, height: Dp = 360.dp,
               /** the Heavy model (surer joints, slower) or the Full one; [onPrecise] keeps the choice */
               precise: Boolean = true, onPrecise: (Boolean) -> Unit = {},
               onReps: (Int) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    if (!allowed) {
        Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Count reps with the camera", color = p.text, fontWeight = FontWeight.Bold)
            Dim("The camera finds your joints and counts each rep for you. The video stays on this phone: nothing is saved or sent.")
            if (refused) Dim("Camera access was refused. Allow it in the phone's settings for this app, or count yourself.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Allow camera", Modifier.weight(1f)) { ask.launch(Manifest.permission.CAMERA) }
                Chip("Not now", onClick = onClose)
            }
        }
        return
    }
    CameraCounter(movement, target, key, modifier, height, precise, onPrecise, onReps, onClose)
}

@Composable
private fun CameraCounter(movement: Movement?, target: Int?, key: Any, modifier: Modifier, height: Dp, precise: Boolean, onPrecise: (Boolean) -> Unit,
                          onReps: (Int) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = rememberHaptic()
    val report = rememberUpdatedState(onReps)
    var front by remember { mutableStateOf(true) }
    var voice by remember { mutableStateOf(true) }
    var frame by remember { mutableStateOf<PoseFrame?>(null) }
    var reps by remember(key) { mutableIntStateOf(0) }
    var position by remember { mutableFloatStateOf(-1f) }
    var watching by remember { mutableStateOf<String?>(null) }
    var seen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }
    val counter = remember(key, movement) { RepCounter.forMovement(movement) }
    val tts = rememberSpeech(ctx)
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; keepScreenOn = true } }
    // the model runs on one thread of its own (MediaPipe's GPU context belongs to the thread that made it)
    val worker = remember { Executors.newSingleThreadExecutor() }
    val tracker = remember { PoseTracker(ctx.applicationContext) }
    val gate = remember { JointGate() }
    // read on the model's thread for every image: a change takes effect with the next one
    val model = remember { java.util.concurrent.atomic.AtomicReference(PoseModel.PRECISE) }
    model.set(if (precise) PoseModel.PRECISE else PoseModel.FAST)
    var speed by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { worker.execute { tracker.close() }; worker.shutdown() } }
    // a new set: the counter starts again
    LaunchedEffect(key) { worker.execute { counter.reset() } }

    DisposableEffect(front, owner, key) {
        var provider: ProcessCameraProvider? = null
        val four3 = { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)) }
        val preview = Preview.Builder().setResolutionSelector(four3().build()).build().also { it.surfaceProvider = previewView.surfaceProvider }
        // the model shrinks the person to 256 × 256, so larger images would only cost time
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(four3().setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setOutputImageRotationEnabled(true)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val mirrored = front
        var ran = false
        var usedModel: PoseModel? = null
        var frames = 0; var since = SystemClock.uptimeMillis(); var spent = 0L
        analysis.setAnalyzer(worker) { image ->
            // closing the image only after the model is done means the next one is the newest, not one that waited
            image.use {
                val bmp = it.toBitmap()
                val m = model.get()
                if (m != usedModel) { usedModel = m; gate.reset(); ran = false }
                val t0 = SystemClock.uptimeMillis()
                val r = try { tracker.detect(bmp, m) } catch (e: Throwable) {
                    Log.e("CameraReps", "pose model failed", e)
                    main.post { error = "The pose model could not start on this phone." }
                    return@setAnalyzer
                }
                if (!ran) { ran = true; Log.i("CameraReps", "pose model running on the ${if (tracker.usesGpu) "GPU" else "CPU"}, image ${bmp.width}×${bmp.height}") }
                // images a second and the model's time for each, so a phone too slow for the precise model shows it
                frames++; spent += SystemClock.uptimeMillis() - t0
                val nowMs = SystemClock.uptimeMillis()
                if (nowMs - since >= 1000) {
                    val s = "${frames * 1000 / (nowMs - since)} fps · ${spent / frames} ms · ${if (tracker.usesGpu) "GPU" else "CPU"}"
                    frames = 0; spent = 0; since = nowMs
                    main.post { speed = s }
                }
                if (r == null) gate.reset()
                val f = r?.let { res -> PoseFrame(res.points, res.world, gate.update(res.points), bmp.width, bmp.height, mirrored) }
                val rep = counter.update(SystemClock.uptimeMillis() / 1000.0, f)
                val n = counter.reps; val pos = counter.position; val act = counter.active?.label
                main.post {
                    frame = f; seen = f != null; position = pos ?: -1f; watching = act
                    if (rep) {
                        reps = n; report.value(n)
                        val done = target != null && n == target
                        haptic(done)
                        if (voice) tts.value?.speak("$n", TextToSpeech.QUEUE_FLUSH, null, "rep$n")
                    }
                }
            }
        }
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            try {
                val pr = future.get().also { provider = it }
                val want = if (mirrored) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val other = if (mirrored) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                fun has(s: CameraSelector) = try { pr.hasCamera(s) } catch (e: Exception) { false }
                if (!has(want)) {
                    // a phone (or tablet) with only one of the two: use the one it has
                    if (has(other)) front = !mirrored else error = "No camera this app can use was found on this phone."
                    return@addListener
                }
                pr.unbindAll()
                pr.bindToLifecycle(owner, want, preview, analysis)
                error = null
            } catch (e: Exception) {
                Log.w("CameraReps", "camera failed", e)
                error = if (mirrored) "The front camera could not start. Try the rear one." else "The camera could not start. Close other camera apps and try again."
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { analysis.clearAnalyzer(); provider?.unbind(preview, analysis) }
    }

    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) { frame?.let { drawSkeleton(it) } }
        // the count, top left
        Column(Modifier.align(Alignment.TopStart).padding(12.dp)) {
            Text(if (target != null) "$reps / $target" else "$reps", color = if (target != null && reps >= target) p.ok else Color.White,
                fontSize = 44.sp, fontWeight = FontWeight.Black)
            Text("reps", color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
            speed?.let { Text(it, color = Color.White.copy(alpha = .6f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (voice) "🔊" else "🔇", selected = voice) { voice = !voice }
            Chip("Precise", selected = precise) { onPrecise(!precise) }
            Chip("⟲") { front = !front }
            Chip("✕", onClick = onClose)
        }
        // what it follows and where in the rep, bottom
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val msg = error ?: when {
                !seen -> "Step back until your whole body is in view"
                watching == null -> "Start your reps: the camera finds the moving joint"
                else -> "Counting your $watching"
            }
            Text(msg, color = Color.White, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = .55f)).padding(horizontal = 12.dp, vertical = 6.dp))
            if (position >= 0) LinearProgressIndicator(progress = { position }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(5.dp),
                color = p.accent2, trackColor = Color.White.copy(alpha = .25f), strokeCap = StrokeCap.Round)
        }
    }
}

/** the phone's text-to-speech in its own language (numbers are said the way the user says them); null until ready */
@Composable
private fun rememberSpeech(ctx: Context): androidx.compose.runtime.State<TextToSpeech?> {
    val state = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var t: TextToSpeech? = null
        t = TextToSpeech(ctx.applicationContext) { ok ->
            if (ok == TextToSpeech.SUCCESS) { t?.language = Locale.getDefault(); state.value = t }
        }
        onDispose { t.stop(); t.shutdown() }
    }
    return state
}

private val LEFT = Color(0xFF22D3EE)
private val RIGHT = Color(0xFFFBBF24)
private val CENTER = Color.White
private val OUTLINE = Color(0x99000000)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSkeleton(f: PoseFrame) {
    if (f.points.size < Skeleton.COUNT) return
    val fit = FitTransform(f.imageWidth, f.imageHeight, size.width, size.height, f.mirrored)
    fun at(i: Int) = Offset(fit.x(f.points[i].x), fit.y(f.points[i].y))
    val torso = ((at(11) + at(12)) / 2f - (at(23) + at(24)) / 2f).getDistance()
    val line = (torso * .035f).coerceIn(2.dp.toPx(), 6.dp.toPx())
    fun col(s: Side) = when (s) { Side.LEFT -> LEFT; Side.RIGHT -> RIGHT; Side.CENTER -> CENTER }
    val limbs = Skeleton.limbs.filter { f.shown[it.from] && f.shown[it.to] }
    for (l in limbs) drawLine(OUTLINE, at(l.from), at(l.to), line + 2.dp.toPx(), StrokeCap.Round)
    for (l in limbs) drawLine(col(l.side), at(l.from), at(l.to), line, StrokeCap.Round)
    for ((i, s) in Skeleton.joints) if (f.shown[i]) { drawCircle(OUTLINE, line * 1.3f + 1.dp.toPx(), at(i)); drawCircle(col(s), line * 1.3f, at(i)) }
}
