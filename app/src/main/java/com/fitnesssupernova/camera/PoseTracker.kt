package com.fitnesssupernova.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker

/**
 * Finds one person and follows them from image to image with MediaPipe Pose Landmarker (the Full model in
 * assets/pose). MediaPipe searches the whole image once, then looks around the last position, and smooths the points
 * only when it tracks a single person. Every call must come from the same thread (the GPU context belongs to it).
 * Ported from the Pose Tracker app (github.com/MarcosER816/Pruebas: pose/PoseTracker.kt).
 */
class PoseTracker(private val context: Context) : AutoCloseable {
    private var landmarker: PoseLandmarker? = null
    private var lastMs = 0L
    var usesGpu = true
        private set

    /** the person's landmarks on the image and in metres, or null when nobody is in view */
    class Result(val points: List<PosePoint>, val world: List<WorldPoint>)

    /** @throws RuntimeException if the model works on neither the GPU nor the CPU */
    fun detect(upright: Bitmap): Result? = try {
        run(upright)
    } catch (e: RuntimeException) {
        if (!usesGpu) throw e
        Log.w(TAG, "GPU failed, switching to the CPU", e)
        close(); usesGpu = false
        run(upright)
    }

    private fun run(upright: Bitmap): Result? {
        val lm = landmarker ?: create().also { landmarker = it }
        // MediaPipe rejects a timestamp that is not later than the one before
        lastMs = maxOf(lastMs + 1, SystemClock.uptimeMillis())
        val r = lm.detectForVideo(BitmapImageBuilder(upright).build(), lastMs)
        val pts = r.landmarks().firstOrNull() ?: return null
        val world = r.worldLandmarks().firstOrNull() ?: return null
        return Result(
            // visibility alone stays high for points outside the picture; presence covers those
            pts.map { PosePoint(it.x(), it.y(), minOf(it.visibility().orElse(0f), it.presence().orElse(0f))) },
            world.map { WorldPoint(it.x(), it.y(), it.z()) },
        )
    }

    private fun create(): PoseLandmarker {
        val base = BaseOptions.builder().setModelAssetPath(MODEL).setDelegate(if (usesGpu) Delegate.GPU else Delegate.CPU).build()
        // VIDEO mode returns each result directly; CameraX already drops the images that arrive while the model is busy
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(base).setRunningMode(RunningMode.VIDEO).setNumPoses(1).build()
        return PoseLandmarker.createFromOptions(context, options)
    }

    override fun close() {
        landmarker?.close()
        landmarker = null
    }

    private companion object {
        const val TAG = "PoseTracker"
        const val MODEL = "pose/pose_landmarker_full.task"
    }
}
