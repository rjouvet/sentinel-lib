package io.idnow.sentinel.modules

import android.content.Context
import android.graphics.SizeF
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.util.Size
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraIntegrityModuleTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockCameraManager = mockk<CameraManager>(relaxed = true)

    private fun setupCameraManager() {
        every { mockContext.getSystemService(Context.CAMERA_SERVICE) } returns mockCameraManager
    }

    private fun mockCameraFacing(cameraId: String, facing: Int) {
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.cameraIdList } returns arrayOf(cameraId)
        every { mockCameraManager.getCameraCharacteristics(cameraId) } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns facing
    }

    @Test
    fun `external camera ID returns VIRTUAL_CAMERA flag`() = runTest {
        setupCameraManager()
        mockCameraFacing("0", CameraCharacteristics.LENS_FACING_EXTERNAL)
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    @Test
    fun `front camera returns no VIRTUAL_CAMERA flag`() = runTest {
        setupCameraManager()
        mockCameraFacing("0", CameraCharacteristics.LENS_FACING_FRONT)
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    @Test
    fun `rear camera returns no VIRTUAL_CAMERA flag`() = runTest {
        setupCameraManager()
        mockCameraFacing("0", CameraCharacteristics.LENS_FACING_BACK)
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    @Test
    fun `module disabled when enableCameraCheck false`() {
        val config = SecurityConfig(enableCameraCheck = false)
        val module = CameraIntegrityModule(config, mockContext)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when enableCameraCheck true`() {
        val config = SecurityConfig(enableCameraCheck = true)
        val module = CameraIntegrityModule(config, mockContext)
        assertTrue(module.isEnabled)
    }

    @Test
    fun `evaluateSingle external camera returns VIRTUAL_CAMERA`() {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_EXTERNAL

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.evaluateSingle("0")
        assertTrue(SecurityFlag.VIRTUAL_CAMERA in flags)
    }

    @Test
    fun `evaluateSingle built-in camera returns empty set`() {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_FRONT

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.evaluateSingle("0")
        assertTrue(flags.isEmpty())
    }

    // S-018: Camera Sensor Metadata Anomaly Detection tests

    @Test
    fun `tiny physical sensor size returns CAMERA_METADATA_SUSPICIOUS`() = runTest {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.cameraIdList } returns arrayOf("0")
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_BACK
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) } returns SizeF(0.5f, 0.5f)

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `normal physical sensor size returns no CAMERA_METADATA_SUSPICIOUS`() = runTest {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.cameraIdList } returns arrayOf("0")
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_BACK
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) } returns SizeF(5.0f, 4.0f)
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) } returns Size(4000, 3000)
        every { mockChars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) } returns CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `tiny pixel array returns CAMERA_METADATA_SUSPICIOUS`() = runTest {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.cameraIdList } returns arrayOf("0")
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_BACK
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) } returns SizeF(5.0f, 4.0f)
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) } returns Size(320, 240)

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `normal pixel array returns no CAMERA_METADATA_SUSPICIOUS`() = runTest {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.cameraIdList } returns arrayOf("0")
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_BACK
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) } returns SizeF(5.0f, 4.0f)
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) } returns Size(4000, 3000)
        every { mockChars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) } returns CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `LEGACY hardware level with small sensor returns CAMERA_METADATA_SUSPICIOUS`() = runTest {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.cameraIdList } returns arrayOf("0")
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_BACK
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) } returns SizeF(2.0f, 2.0f)
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) } returns Size(4000, 3000)
        every { mockChars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) } returns CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `evaluateSingle with metadata anomaly returns CAMERA_METADATA_SUSPICIOUS`() {
        setupCameraManager()
        val mockChars = mockk<CameraCharacteristics>(relaxed = true)
        every { mockCameraManager.getCameraCharacteristics("0") } returns mockChars
        every { mockChars.get(CameraCharacteristics.LENS_FACING) } returns CameraCharacteristics.LENS_FACING_BACK
        every { mockChars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) } returns SizeF(0.5f, 0.5f)

        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.evaluateSingle("0")
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    // S-019: Frame-Level Sensor Metadata Validation tests

    @Test
    fun `constant zero exposure time returns CAMERA_METADATA_SUSPICIOUS`() {
        val results = (1..5).map {
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns 0L
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `constant non-zero exposure returns CAMERA_METADATA_SUSPICIOUS`() {
        val results = (1..5).map {
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns 33333333L
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `varying exposure returns no CAMERA_METADATA_SUSPICIOUS from analyseCaptureResults`() {
        val exposureValues = listOf(30000000L, 33000000L, 31000000L, 32000000L, 29000000L)
        val results = exposureValues.map { exposure ->
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns exposure
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `constant sensitivity returns CAMERA_METADATA_SUSPICIOUS`() {
        val results = (1..5).map {
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns 100
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `varying sensitivity returns no flag`() {
        val sensitivityValues = listOf(100, 110, 95, 105, 100)
        val results = sensitivityValues.map { sensitivity ->
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns sensitivity
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `single frame input returns empty set`() {
        val result = mockk<CaptureResult>(relaxed = true)
        every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns 30000000L
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(listOf(result))
        assertTrue(flags.isEmpty())
    }

    // S-040: Frame Timestamp Anomaly Detection tests

    @Test
    fun `10 identical SENSOR_TIMESTAMP values returns CAMERA_METADATA_SUSPICIOUS`() {
        val results = (1..10).map {
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns null
                every { result.get(CaptureResult.SENSOR_TIMESTAMP) } returns 1000000000L
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `non-monotonic SENSOR_TIMESTAMP returns CAMERA_METADATA_SUSPICIOUS`() {
        val timestampValues = listOf(
            100L, 200L, 300L, 400L, 500L, 600L, 700L, 800L, 700L, 1000L
        )
        val results = timestampValues.map { ts ->
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns null
                every { result.get(CaptureResult.SENSOR_TIMESTAMP) } returns ts
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `10 timestamps with identical inter-frame intervals returns CAMERA_METADATA_SUSPICIOUS`() {
        val interval = 33333333L
        val timestampValues = (0 until 10).map { it * interval }
        val results = timestampValues.map { ts ->
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns null
                every { result.get(CaptureResult.SENSOR_TIMESTAMP) } returns ts
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertTrue(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `10 timestamps with natural variance in intervals returns no flag`() {
        // Jitter must be large enough that CV > 0.01 (threshold for suspicious uniformity).
        // With baseInterval ~33_333_333 ns, std dev must exceed ~333_333 ns.
        // Using jitter values of ±1_000_000–5_000_000 ns gives CV >> 0.01.
        val baseInterval = 33_333_333L
        val jitter = listOf(0L, 1_000_000L, -2_000_000L, 3_000_000L, -1_500_000L,
                            2_500_000L, -3_000_000L, 1_200_000L, -1_200_000L)
        var ts = 0L
        val timestampValues = mutableListOf(ts)
        jitter.forEach { j ->
            ts += baseInterval + j
            timestampValues.add(ts)
        }
        val results = timestampValues.map { t ->
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns null
                every { result.get(CaptureResult.SENSOR_TIMESTAMP) } returns t
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `fewer than 10 non-null timestamps skips timestamp checks`() {
        val results = (0 until 10).map { i ->
            mockk<CaptureResult>(relaxed = true).also { r ->
                // 3 out of 10 return null timestamp
                val ts = if (i < 3) null else (i * 33_333_333L)
                every { r.get(CaptureResult.SENSOR_TIMESTAMP) } returns ts
                every { r.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { r.get(CaptureResult.SENSOR_SENSITIVITY) } returns null
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }

    @Test
    fun `fewer than 10 results returns no flag from timestamp section`() {
        val timestampValues = listOf(100L, 200L, 300L, 400L, 500L)
        val results = timestampValues.map { ts ->
            mockk<CaptureResult>(relaxed = true).also { result ->
                every { result.get(CaptureResult.SENSOR_EXPOSURE_TIME) } returns null
                every { result.get(CaptureResult.SENSOR_SENSITIVITY) } returns null
                every { result.get(CaptureResult.SENSOR_TIMESTAMP) } returns ts
            }
        }
        val module = CameraIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.analyseCaptureResults(results)
        assertFalse(SecurityFlag.CAMERA_METADATA_SUSPICIOUS in flags)
    }
}
