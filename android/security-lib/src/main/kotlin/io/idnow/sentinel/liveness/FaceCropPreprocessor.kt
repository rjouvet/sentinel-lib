package io.idnow.sentinel.liveness

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Detects and crops the largest face from a Bitmap using MLKit FaceDetector.
 * Returns a 112×112 Bitmap, or null if no face is detected.
 * MLKit is a compileOnly dependency — if not available at runtime, returns null.
 */
internal class FaceCropPreprocessor {

    private val faceDetectorOptions by lazy {
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
    }

    suspend fun detectAndCrop(bitmap: Bitmap): Bitmap? {
        return try {
            val detector = FaceDetection.getClient(faceDetectorOptions)
            val image = InputImage.fromBitmap(bitmap, 0)

            val faces = suspendCancellableCoroutine { cont ->
                detector.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }

            val largestFace = faces.maxByOrNull { face ->
                face.boundingBox.width() * face.boundingBox.height()
            } ?: return null

            val boundingBox: Rect = largestFace.boundingBox
            val clamped = Rect(
                boundingBox.left.coerceAtLeast(0),
                boundingBox.top.coerceAtLeast(0),
                boundingBox.right.coerceAtMost(bitmap.width),
                boundingBox.bottom.coerceAtMost(bitmap.height)
            )
            if (clamped.isEmpty) return null

            val cropped = Bitmap.createBitmap(bitmap, clamped.left, clamped.top, clamped.width(), clamped.height())
            Bitmap.createScaledBitmap(cropped, 112, 112, true)
        } catch (e: Throwable) {
            null
        }
    }
}
