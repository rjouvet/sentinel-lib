package io.idnow.sentinel

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for S-030: Capture Window Stationary Detection.
 *
 * Robolectric is used so that [Handler]/[Looper] work correctly in the JVM test environment.
 * Tests focus on [SecurityEvaluator.evaluateCaptureBuffer] (internal) to avoid the need for real
 * sensor hardware, plus integration tests that call [startCaptureWindow] / [stopCaptureWindow]
 * with a mocked SensorManager (no gyroscope available, so no samples are collected).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SecurityEvaluatorCaptureWindowTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockSensorManager = mockk<SensorManager>(relaxed = true)

    @Before
    fun setUp() {
        every { mockContext.applicationContext } returns mockContext
        every { mockContext.getSystemService(Context.SENSOR_SERVICE) } returns mockSensorManager
    }

    // --- evaluateCaptureBuffer() tests (pure logic, no sensor hardware required) ---

    @Test
    fun `evaluateCaptureBuffer with empty samples returns empty set`() {
        val evaluator = SecurityEvaluator(mockContext)
        val result = evaluator.evaluateCaptureBuffer(emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun `evaluateCaptureBuffer with fewer than 30 samples returns empty set`() {
        val evaluator = SecurityEvaluator(mockContext)
        // 29 completely static samples — still should return empty due to minimum sample count
        val samples = List(29) { Triple(0.0f, 0.0f, 0.0f) }
        val result = evaluator.evaluateCaptureBuffer(samples)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `evaluateCaptureBuffer with 1 sample returns empty set`() {
        val evaluator = SecurityEvaluator(mockContext)
        val samples = List(1) { Triple(0.0f, 0.0f, 0.0f) }
        val result = evaluator.evaluateCaptureBuffer(samples)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `evaluateCaptureBuffer with 30 static samples returns DEVICE_STATIONARY_DURING_CAPTURE`() {
        val evaluator = SecurityEvaluator(mockContext)
        // 30 identical zero triples — total variance = 0.0 < 1e-8
        val samples = List(30) { Triple(0.0f, 0.0f, 0.0f) }
        val result = evaluator.evaluateCaptureBuffer(samples)
        assertTrue(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE in result)
    }

    @Test
    fun `evaluateCaptureBuffer with 30 static non-zero samples returns DEVICE_STATIONARY_DURING_CAPTURE`() {
        val evaluator = SecurityEvaluator(mockContext)
        // 30 identical non-zero constant triples — variance still 0
        val samples = List(30) { Triple(0.05f, 0.03f, -0.01f) }
        val result = evaluator.evaluateCaptureBuffer(samples)
        assertTrue(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE in result)
    }

    @Test
    fun `evaluateCaptureBuffer with 30 varying samples returns empty set`() {
        val evaluator = SecurityEvaluator(mockContext)
        // 30 naturally varying triples — total variance well above 1e-8
        val samples = (0 until 30).map { i ->
            Triple(
                (i * 0.01f) - 0.15f,
                (i * 0.02f) - 0.30f,
                (i * 0.015f) - 0.225f
            )
        }
        val result = evaluator.evaluateCaptureBuffer(samples)
        assertFalse(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE in result)
    }

    @Test
    fun `evaluateCaptureBuffer with 100 static samples returns DEVICE_STATIONARY_DURING_CAPTURE`() {
        val evaluator = SecurityEvaluator(mockContext)
        val samples = List(100) { Triple(0.0f, 0.0f, 0.0f) }
        val result = evaluator.evaluateCaptureBuffer(samples)
        assertTrue(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE in result)
    }

    // --- startCaptureWindow / stopCaptureWindow integration tests (no real sensor) ---

    @Test
    fun `stopCaptureWindow after startCaptureWindow with no gyroscope returns empty set`() {
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns null
        val evaluator = SecurityEvaluator(mockContext)
        evaluator.startCaptureWindow()
        val result = evaluator.stopCaptureWindow()
        // No samples collected (no gyroscope), so fewer than 30 → empty
        assertTrue(result.isEmpty())
    }

    @Test
    fun `calling startCaptureWindow twice resets sample buffer`() {
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns null
        val evaluator = SecurityEvaluator(mockContext)
        // Manually add samples to simulate first window having data
        evaluator.captureSamples.addAll(List(30) { Triple(0.0f, 0.0f, 0.0f) })
        assertEquals(30, evaluator.captureSamples.size)
        // Start a second window — should clear the buffer
        evaluator.startCaptureWindow()
        assertEquals(0, evaluator.captureSamples.size)
        evaluator.stopCaptureWindow()
    }

    @Test
    fun `stopCaptureWindow returns DEVICE_STATIONARY_DURING_CAPTURE when buffer has 30 static samples`() {
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns null
        val evaluator = SecurityEvaluator(mockContext)
        evaluator.startCaptureWindow()
        // Inject static samples directly into the internal buffer
        evaluator.captureSamples.addAll(List(30) { Triple(0.0f, 0.0f, 0.0f) })
        val result = evaluator.stopCaptureWindow()
        assertTrue(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE in result)
    }

    @Test
    fun `stopCaptureWindow returns empty when buffer has 30 varying samples`() {
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns null
        val evaluator = SecurityEvaluator(mockContext)
        evaluator.startCaptureWindow()
        val varying = (0 until 30).map { i ->
            Triple((i * 0.01f) - 0.15f, (i * 0.02f) - 0.30f, (i * 0.015f) - 0.225f)
        }
        evaluator.captureSamples.addAll(varying)
        val result = evaluator.stopCaptureWindow()
        assertFalse(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE in result)
    }
}
