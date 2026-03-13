package io.idnow.sentinel

import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests for S-031 video injection correlation logic.
 * Tests target [SecurityEvaluator.evaluateCaptureBuffer] directly (internal access),
 * bypassing sensor hardware and MLKit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SecurityEvaluatorCorrelationTest {

    private fun makeEvaluator() = SecurityEvaluator(
        context = androidx.test.core.app.ApplicationProvider.getApplicationContext()
    )

    // 30 static gyro samples (near-zero variance)
    private val stationarySamples = List(30) { Triple(0f, 0f, 0f) }
    // 30 varying gyro samples (high variance)
    private val movingSamples = (0 until 30).map { i -> Triple(i * 0.1f, i * 0.2f, i * 0.3f) }
    // 10 moving face centroids (high variance in normalized coords)
    private val movingFace = (0 until 10).map { i -> Pair(i * 0.05f, i * 0.04f) }
    // 10 static face centroids (zero variance)
    private val staticFace = List(10) { Pair(0.5f, 0.5f) }

    @Test
    fun `moving face on stationary device returns VIDEO_INJECTION_SUSPECTED`() {
        val evaluator = makeEvaluator()
        val flags = evaluator.evaluateCaptureBuffer(stationarySamples, movingFace)
        assertTrue(flags.contains(SecurityFlag.VIDEO_INJECTION_SUSPECTED))
    }

    @Test
    fun `moving face on moving device returns no injection flag`() {
        val evaluator = makeEvaluator()
        val flags = evaluator.evaluateCaptureBuffer(movingSamples, movingFace)
        assertFalse(flags.contains(SecurityFlag.VIDEO_INJECTION_SUSPECTED))
    }

    @Test
    fun `static face on stationary device returns no injection flag`() {
        val evaluator = makeEvaluator()
        val flags = evaluator.evaluateCaptureBuffer(stationarySamples, staticFace)
        assertFalse(flags.contains(SecurityFlag.VIDEO_INJECTION_SUSPECTED))
        // But DEVICE_STATIONARY_DURING_CAPTURE should still fire
        assertTrue(flags.contains(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE))
    }

    @Test
    fun `fewer than 10 face centroids returns no injection flag even with stationary device`() {
        val evaluator = makeEvaluator()
        val fewCentroids = (0 until 9).map { i -> Pair(i * 0.05f, i * 0.04f) }
        val flags = evaluator.evaluateCaptureBuffer(stationarySamples, fewCentroids)
        assertFalse(flags.contains(SecurityFlag.VIDEO_INJECTION_SUSPECTED))
    }

    @Test
    fun `no face centroids returns no injection flag`() {
        val evaluator = makeEvaluator()
        val flags = evaluator.evaluateCaptureBuffer(stationarySamples, emptyList())
        assertFalse(flags.contains(SecurityFlag.VIDEO_INJECTION_SUSPECTED))
    }

    @Test
    fun `both stationary flags fire when conditions overlap`() {
        val evaluator = makeEvaluator()
        val flags = evaluator.evaluateCaptureBuffer(stationarySamples, movingFace)
        // Stationary device + moving face = both flags
        assertTrue(flags.contains(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE))
        assertTrue(flags.contains(SecurityFlag.VIDEO_INJECTION_SUSPECTED))
    }
}
