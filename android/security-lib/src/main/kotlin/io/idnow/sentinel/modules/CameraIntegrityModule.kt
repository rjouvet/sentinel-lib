package io.idnow.sentinel.modules

import android.content.Context
import android.util.SizeF
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Size
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag

internal class CameraIntegrityModule(
    private val config: SecurityConfig,
    private val context: Context
) : SecurityModule {

    override val moduleId = "camera_integrity"

    override val isEnabled: Boolean
        get() = config.enableCameraCheck

    override suspend fun check(): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cameraManager.cameraIdList) {
            flags += evaluateSingle(id)
        }
        return flags
    }

    /** Evaluate a specific camera ID — used by SecurityEvaluator.evaluateCamera(). */
    fun evaluateSingle(cameraId: String): Set<SecurityFlag> {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val chars = cameraManager.getCameraCharacteristics(cameraId)
            val physicalSize: SizeF? = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            val pixelArray: Size? = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            evaluateCharacteristics(
                facing = chars.get(CameraCharacteristics.LENS_FACING),
                physicalWidth = physicalSize?.width,
                physicalHeight = physicalSize?.height,
                pixelArrayWidth = pixelArray?.width,
                pixelArrayHeight = pixelArray?.height,
                hardwareLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            )
        } catch (e: Exception) {
            emptySet()
        }
    }

    /**
     * Pure-value logic layer for S-015/S-018.
     * Takes primitive dimensions rather than Android value objects (SizeF/Size) so that it can be
     * called directly in JVM unit tests without triggering Android stub "not mocked" errors.
     */
    internal fun evaluateCharacteristics(
        facing: Int?,
        physicalWidth: Float?,
        physicalHeight: Float?,
        pixelArrayWidth: Int?,
        pixelArrayHeight: Int?,
        hardwareLevel: Int?
    ): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()
        if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) {
            flags.add(SecurityFlag.VIRTUAL_CAMERA)
        }
        if (checkMetadataAnomalies(physicalWidth, physicalHeight, pixelArrayWidth, pixelArrayHeight, hardwareLevel)) {
            flags.add(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
        }
        return flags
    }

    /**
     * Analyse per-frame [CaptureResult] metadata for static/constant sensor values.
     * A real camera's auto-exposure varies these values frame by frame.
     * A virtual/injected camera HAL often reports constant zeros or fixed values.
     *
     * @param results List of CaptureResult collected during preview (ideally ≥ 10 frames)
     * @return Set containing [SecurityFlag.CAMERA_METADATA_SUSPICIOUS] if anomalies detected
     */
    fun analyseCaptureResults(
        results: List<android.hardware.camera2.CaptureResult>
    ): Set<SecurityFlag> {
        if (results.size < 2) return emptySet()

        val exposures = results.mapNotNull {
            it.get(android.hardware.camera2.CaptureResult.SENSOR_EXPOSURE_TIME)
        }
        val sensitivities = results.mapNotNull {
            it.get(android.hardware.camera2.CaptureResult.SENSOR_SENSITIVITY)
        }

        val sensorFlags = analyseRawSensorValues(exposures, sensitivities)
        if (sensorFlags.isNotEmpty()) return sensorFlags

        // S-040: Timestamp anomaly detection — requires ≥ 10 results
        if (results.size >= 10) {
            val timestamps = results.mapNotNull {
                it.get(android.hardware.camera2.CaptureResult.SENSOR_TIMESTAMP)
            }
            val timestampFlags = analyseTimestamps(timestamps)
            if (timestampFlags.isNotEmpty()) return timestampFlags
        }

        return emptySet()
    }

    /**
     * Pure-value logic layer for S-019.
     * Extracted for testability — CaptureResult Key static fields are null in Android stub JARs
     * used for JVM unit tests, so this method can be called directly without CaptureResult mocks.
     */
    internal fun analyseRawSensorValues(
        exposures: List<Long>,
        sensitivities: List<Int>
    ): Set<SecurityFlag> {
        // Zero exposure time: real cameras never report 0
        if (exposures.isNotEmpty() && exposures.all { it == 0L }) {
            return setOf(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
        }

        // Constant exposure across all frames (variance = 0): suspicious
        if (exposures.size >= 2 && exposures.toSet().size == 1) {
            return setOf(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
        }

        // Constant sensitivity across all frames (variance = 0): suspicious
        if (sensitivities.size >= 2 && sensitivities.toSet().size == 1) {
            return setOf(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
        }

        return emptySet()
    }

    /**
     * Analyse nanosecond sensor timestamps for injection anomalies.
     * Extracted for testability — mirrors iOS [CameraIntegrityModule.analyseTimestamps].
     *
     * @param timestamps SENSOR_TIMESTAMP values in nanoseconds (monotonic clock since boot).
     * @return [SecurityFlag.CAMERA_METADATA_SUSPICIOUS] if anomalies detected; empty otherwise.
     */
    internal fun analyseTimestamps(timestamps: List<Long>): Set<SecurityFlag> {
        if (timestamps.size < 10) return emptySet()

        // Non-monotonic OR equal timestamps: any timestamp not strictly greater than its predecessor
        val nonMonotonic = (1 until timestamps.size).any { i ->
            timestamps[i] <= timestamps[i - 1]
        }
        if (nonMonotonic) return setOf(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)

        // Low inter-frame variance: CV < 0.01 is suspiciously uniform (matches iOS threshold)
        val intervals = (1 until timestamps.size).map { i ->
            timestamps[i] - timestamps[i - 1]
        }
        if (intervals.size >= 2) {
            val mean = intervals.average()
            if (mean > 0) {
                val variance = intervals.map { (it - mean) * (it - mean) }.average()
                val cv = Math.sqrt(variance) / mean
                if (cv < 0.01) return setOf(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
            }
        }

        return emptySet()
    }

    private fun checkMetadataAnomalies(
        physicalWidth: Float?,
        physicalHeight: Float?,
        pixelArrayWidth: Int?,
        pixelArrayHeight: Int?,
        hardwareLevel: Int?
    ): Boolean {
        // Check 1: Physical sensor size — real sensors are 3–13mm; < 1.0mm on either axis is suspicious
        if (physicalWidth != null && physicalHeight != null &&
            (physicalWidth < 1.0f || physicalHeight < 1.0f)) {
            return true
        }

        // Check 2: Pixel array size — implausibly small (< 640×480) is suspicious
        if (pixelArrayWidth != null && pixelArrayHeight != null &&
            (pixelArrayWidth < 640 || pixelArrayHeight < 480)) {
            return true
        }

        // Check 3: LEGACY hardware level combined with implausible sensor size
        if (hardwareLevel == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY &&
            physicalWidth != null && physicalHeight != null &&
            (physicalWidth < 3.0f || physicalHeight < 3.0f)) {
            return true
        }

        return false
    }
}
