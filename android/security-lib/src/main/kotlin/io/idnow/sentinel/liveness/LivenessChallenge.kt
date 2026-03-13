package io.idnow.sentinel.liveness

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Active liveness challenge controller.
 * Randomises 2 challenges per session using SecureRandom.
 * Each challenge has a 5-second timeout.
 *
 * The host SDK provides frames via the frameProvider lambda.
 * Detection uses MLKit FaceDetector (PERFORMANCE_MODE_ACCURATE).
 */
internal class LivenessChallenge {

    companion object {
        /** Pick 2 non-repeating challenges using SecureRandom. */
        internal fun randomChallenges(): List<ChallengeType> {
            val rng = SecureRandom()
            val all = ChallengeType.values().toMutableList()
            all.shuffle(rng)  // SecureRandom extends java.util.Random
            return all.take(2)
        }
    }

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        FaceDetection.getClient(options)
    }

    /**
     * Execute the challenge sequence.
     * @param frameProvider called repeatedly to get the next frame (returns null if no frame yet)
     * @param challengeTypes the challenge sequence (defaults to randomChallenges())
     * @param timeoutMs per-challenge timeout in ms (default 5000, injectable for testing)
     */
    suspend fun execute(
        frameProvider: suspend () -> Bitmap?,
        challengeTypes: List<ChallengeType> = randomChallenges(),
        timeoutMs: Long = 5_000L
    ): ChallengeResult {
        if (challengeTypes.isEmpty()) return ChallengeResult.Success(ChallengeType.BLINK)
        for (challenge in challengeTypes) {
            val result = runChallenge(challenge, frameProvider, timeoutMs)
            if (result !is ChallengeResult.Success) return result
        }
        return ChallengeResult.Success(challengeTypes.last())
    }

    private suspend fun runChallenge(
        type: ChallengeType,
        frameProvider: suspend () -> Bitmap?,
        timeoutMs: Long
    ): ChallengeResult {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val bitmap = frameProvider()
            if (bitmap == null) {
                kotlinx.coroutines.yield()
                continue
            }
            val face = detectFace(bitmap) ?: continue
            if (checkChallenge(type, face)) {
                return ChallengeResult.Success(type)
            }
        }
        return ChallengeResult.Timeout
    }

    /** Returns the detected Face object or null if no face found. */
    private suspend fun detectFace(bitmap: Bitmap): Face? {
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val faces = suspendCancellableCoroutine<List<Face>> { cont ->
                this.faceDetector.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            faces.maxByOrNull { face -> face.boundingBox.width() * face.boundingBox.height() }
        } catch (e: Throwable) {
            null
        }
    }

    private fun checkChallenge(type: ChallengeType, face: Face): Boolean {
        return when (type) {
            ChallengeType.BLINK -> {
                val left = face.leftEyeOpenProbability ?: return false
                val right = face.rightEyeOpenProbability ?: return false
                left < 0.2f && right < 0.2f
            }
            ChallengeType.TURN_LEFT -> {
                val yaw = face.headEulerAngleY
                yaw < -20f
            }
            ChallengeType.TURN_RIGHT -> {
                val yaw = face.headEulerAngleY
                yaw > 20f
            }
            ChallengeType.SMILE -> {
                val smile = face.smilingProbability ?: return false
                smile > 0.8f
            }
        }
    }
}
