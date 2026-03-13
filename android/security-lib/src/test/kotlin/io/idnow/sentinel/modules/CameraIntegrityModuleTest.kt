package io.idnow.sentinel.modules

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Camera2 Key static fields and Android value-class methods (SizeF.getWidth etc.) are all stubs
 * that throw in the JVM unit-test environment. Tests therefore target the pure-value internal
 * methods that accept primitives and require no Android API calls:
 *
 *   - evaluateCharacteristics() — S-015 / S-018 logic
 *   - analyseRawSensorValues()  — S-019 logic
 *   - analyseTimestamps()       — S-040 logic
 *
 * The Camera2-dependent wrappers (check(), evaluateSingle(), analyseCaptureResults()) are thin
 * extraction layers; their integration is covered by instrumented tests on real devices.
 */
class CameraIntegrityModuleTest {

    private val mockContext = mockk<Context>(relaxed = true)

    // ----- Module enabled/disabled -----

    @Test
    fun `module disabled when enableCameraCheck false`() {
        val config = SecurityConfig(enableCameraCheck = false)
        assertFalse(CameraIntegrityModule(config, mockContext).isEnabled)
    }

    @Test
    fun `module enabled when enableCameraCheck true`() {
        val config = SecurityConfig(enableCameraCheck = true)
        assertTrue(CameraIntegrityModule(config, mockContext).isEnabled)
    }

    // ----- S-015: Virtual Camera Detection -----

    @Test
    fun `external camera facing returns VIRTUAL_CAMERA flag`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_EXTERNAL,
            physicalWidth = null, physicalHeight = null,
            pixelArrayWidth = null, pixelArrayHeight = null,
            hardwareLevel = null
        )
        assertTrue(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    @Test
    fun `front camera facing returns no VIRTUAL_CAMERA flag`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_FRONT,
            physicalWidth = null, physicalHeight = null,
            pixelArrayWidth = null, pixelArrayHeight = null,
            hardwareLevel = null
        )
        assertFalse(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    @Test
    fun `rear camera facing returns no VIRTUAL_CAMERA flag`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_BACK,
            physicalWidth = null, physicalHeight = null,
            pixelArrayWidth = null, pixelArrayHeight = null,
            hardwareLevel = null
        )
        assertFalse(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    // ----- S-018: Camera Sensor Metadata Anomaly Detection -----

    @Test
    fun `tiny physical sensor size returns CAMERA_METADATA_SUSPICIOUS`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_BACK,
            physicalWidth = 0.5f, physicalHeight = 0.5f,
            pixelArrayWidth = null, pixelArrayHeight = null,
            hardwareLevel = null
        )
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `normal physical sensor size returns no CAMERA_METADATA_SUSPICIOUS`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_BACK,
            physicalWidth = 5.0f, physicalHeight = 4.0f,
            pixelArrayWidth = 4000, pixelArrayHeight = 3000,
            hardwareLevel = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL
        )
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `tiny pixel array returns CAMERA_METADATA_SUSPICIOUS`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_BACK,
            physicalWidth = 5.0f, physicalHeight = 4.0f,
            pixelArrayWidth = 320, pixelArrayHeight = 240,
            hardwareLevel = null
        )
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `normal pixel array returns no CAMERA_METADATA_SUSPICIOUS`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_BACK,
            physicalWidth = 5.0f, physicalHeight = 4.0f,
            pixelArrayWidth = 4000, pixelArrayHeight = 3000,
            hardwareLevel = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL
        )
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `LEGACY hardware level with small sensor returns CAMERA_METADATA_SUSPICIOUS`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_BACK,
            physicalWidth = 2.0f, physicalHeight = 2.0f,
            pixelArrayWidth = 4000, pixelArrayHeight = 3000,
            hardwareLevel = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY
        )
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `external camera with metadata anomaly returns both VIRTUAL_CAMERA and CAMERA_METADATA_SUSPICIOUS`() {
        val flags = module().evaluateCharacteristics(
            facing = CameraCharacteristics.LENS_FACING_EXTERNAL,
            physicalWidth = 0.5f, physicalHeight = 0.5f,
            pixelArrayWidth = null, pixelArrayHeight = null,
            hardwareLevel = null
        )
        assertTrue(SecurityFlag.VIRTUAL_CAMERA in flags)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    // ----- S-019: Frame-Level Sensor Metadata Validation -----

    @Test
    fun `constant zero exposure time returns CAMERA_METADATA_SUSPICIOUS`() {
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in
                module().analyseRawSensorValues(exposures = List(5) { 0L }, sensitivities = emptyList()))
    }

    @Test
    fun `constant non-zero exposure returns CAMERA_METADATA_SUSPICIOUS`() {
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in
                module().analyseRawSensorValues(exposures = List(5) { 33333333L }, sensitivities = emptyList()))
    }

    @Test
    fun `varying exposure returns no CAMERA_METADATA_SUSPICIOUS`() {
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in
                module().analyseRawSensorValues(
                    exposures = listOf(30000000L, 33000000L, 31000000L, 32000000L, 29000000L),
                    sensitivities = emptyList()
                ))
    }

    @Test
    fun `constant sensitivity returns CAMERA_METADATA_SUSPICIOUS`() {
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in
                module().analyseRawSensorValues(exposures = emptyList(), sensitivities = List(5) { 100 }))
    }

    @Test
    fun `varying sensitivity returns no flag`() {
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in
                module().analyseRawSensorValues(
                    exposures = emptyList(),
                    sensitivities = listOf(100, 110, 95, 105, 100)
                ))
    }

    @Test
    fun `single frame input returns empty set`() {
        assertTrue(module().analyseRawSensorValues(
            exposures = listOf(30000000L),
            sensitivities = emptyList()
        ).isEmpty())
    }

    // ----- S-040: Frame Timestamp Anomaly Detection -----

    @Test
    fun `10 identical timestamps returns CAMERA_METADATA_SUSPICIOUS`() {
        val timestamps = List(10) { 1_000_000_000L }
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in module().analyseTimestamps(timestamps))
    }

    @Test
    fun `non-monotonic timestamps returns CAMERA_METADATA_SUSPICIOUS`() {
        val timestamps = listOf(100L, 200L, 300L, 400L, 500L, 600L, 700L, 800L, 700L, 1000L)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in module().analyseTimestamps(timestamps))
    }

    @Test
    fun `timestamps with zero inter-frame variance returns CAMERA_METADATA_SUSPICIOUS`() {
        val interval = 33_333_333L
        val timestamps = (0 until 10).map { it * interval }
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in module().analyseTimestamps(timestamps))
    }

    @Test
    fun `timestamps with natural variance returns no flag`() {
        val baseInterval = 33_333_333L
        val jitter = listOf(0L, 1_000_000L, -2_000_000L, 3_000_000L, -1_500_000L,
                            2_500_000L, -3_000_000L, 1_200_000L, -1_200_000L)
        var ts = 0L
        val timestamps = mutableListOf(ts)
        jitter.forEach { j -> ts += baseInterval + j; timestamps.add(ts) }
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in module().analyseTimestamps(timestamps))
    }

    @Test
    fun `fewer than 10 timestamps skips check`() {
        val timestamps = listOf(100L, 200L, 300L, 400L, 500L)
        assertTrue(module().analyseTimestamps(timestamps).isEmpty())
    }

    // ----- helpers -----

    private fun module() = CameraIntegrityModule(SecurityConfig(), mockContext)
}
