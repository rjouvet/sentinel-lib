package io.idnow.sentinel.modules

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SensorIntegrityModuleTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockSensorManager = mockk<SensorManager>(relaxed = true)

    private fun setupSensorManager() {
        every { mockContext.getSystemService(Context.SENSOR_SERVICE) } returns mockSensorManager
    }

    // S-028 tests

    @Test
    fun `missing gyroscope returns SENSOR_HARDWARE_MISSING flag`() = runTest {
        setupSensorManager()
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns null
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) } returns mockk()
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.SENSOR_HARDWARE_MISSING in flags)
    }

    @Test
    fun `missing accelerometer returns SENSOR_HARDWARE_MISSING flag`() = runTest {
        setupSensorManager()
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns mockk()
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) } returns null
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.SENSOR_HARDWARE_MISSING in flags)
    }

    @Test
    fun `both sensors present returns no SENSOR_HARDWARE_MISSING flag`() = runTest {
        setupSensorManager()
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) } returns mockk()
        every { mockSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) } returns mockk()
        // No samples collected in unit test (no real sensor hardware) — just verify no crash and no false positive
        every { mockSensorManager.registerListener(any(), any<Sensor>(), any()) } returns false
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.SENSOR_HARDWARE_MISSING in flags)
    }

    @Test
    fun `module disabled when enableSensorCheck false`() {
        val config = SecurityConfig(enableSensorCheck = false)
        val module = SensorIntegrityModule(config, mockContext)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when enableSensorCheck true`() {
        val config = SecurityConfig(enableSensorCheck = true)
        val module = SensorIntegrityModule(config, mockContext)
        assertTrue(module.isEnabled)
    }

    // S-029 tests — test isStaticVariance() directly

    @Test
    fun `isStaticVariance returns true for identical values`() {
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        val identicalValues = List(20) { 0.0f }
        assertTrue(module.isStaticVariance(identicalValues))
    }

    @Test
    fun `isStaticVariance returns true for constant non-zero values`() {
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        val constantValues = List(20) { 0.05f }
        assertTrue(module.isStaticVariance(constantValues))
    }

    @Test
    fun `isStaticVariance returns false for naturally varying values`() {
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        val varyingValues = listOf(0.01f, -0.05f, 0.03f, -0.02f, 0.07f,
                                   -0.03f, 0.04f, -0.01f, 0.06f, -0.04f,
                                   0.02f, -0.06f, 0.05f, -0.03f, 0.01f,
                                   -0.07f, 0.08f, -0.02f, 0.03f, -0.05f)
        assertFalse(module.isStaticVariance(varyingValues))
    }

    @Test
    fun `isStaticVariance returns false for single value`() {
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        assertFalse(module.isStaticVariance(listOf(0.0f)))
    }

    @Test
    fun `isStaticVariance returns false for zero exposure values above threshold`() {
        val module = SensorIntegrityModule(SecurityConfig(), mockContext)
        // Values just above threshold — 1e-5 variance is definitely not static
        val values = listOf(0.0f, 0.01f, -0.01f, 0.02f, -0.02f,
                           0.0f, 0.01f, -0.01f, 0.02f, -0.02f,
                           0.0f, 0.01f, -0.01f, 0.02f, -0.02f,
                           0.0f, 0.01f, -0.01f, 0.02f, -0.02f)
        assertFalse(module.isStaticVariance(values))
    }
}
