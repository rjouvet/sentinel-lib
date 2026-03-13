package io.idnow.sentinel.modules

import android.content.Context
import android.graphics.SizeF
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
            val chars = cameraManager.getCameraCharacteristics(id)
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) {
                flags.add(SecurityFlag.VIRTUAL_CAMERA)
            }
            if (checkMetadataAnomalies(chars)) {
                flags.add(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
            }
        }
        return flags
    }

    /** Evaluate a specific camera ID — used by SecurityEvaluator.evaluateCamera(). */
    fun evaluateSingle(cameraId: String): Set<SecurityFlag> {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val chars = cameraManager.getCameraCharacteristics(cameraId)
            val flags = mutableSetOf<SecurityFlag>()
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) {
                flags.add(SecurityFlag.VIRTUAL_CAMERA)
            }
            if (checkMetadataAnomalies(chars)) {
                flags.add(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
            }
            flags
        } catch (e: Exception) {
            emptySet()
        }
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

        // S-040: Timestamp anomaly detection — requires ≥ 10 results
        if (results.size >= 10) {
            val timestamps = results.mapNotNull {
                it.get(android.hardware.camera2.CaptureResult.SENSOR_TIMESTAMP)
            }
            if (timestamps.size >= 10) {
                // Non-monotonic OR equal timestamps: any timestamp is not strictly greater than its predecessor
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
                        if (cv < 0.01) {
                            return setOf(SecurityFlag.CAMERA_METADATA_SUSPICIOUS)
                        }
                    }
                }
            }
        }

        return emptySet()
    }

    private fun checkMetadataAnomalies(chars: CameraCharacteristics): Boolean {
        // Check 1: Physical sensor size — real sensors are 3–13mm; < 1.0mm on either axis is suspicious
        val physicalSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        if (physicalSize != null && (physicalSize.width < 1.0f || physicalSize.height < 1.0f)) {
            return true
        }

        // Check 2: Pixel array size — implausibly small (< 640×480) is suspicious
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        if (pixelArray != null && (pixelArray.width < 640 || pixelArray.height < 480)) {
            return true
        }

        // Check 3: LEGACY hardware level combined with implausible sensor size
        val hwLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        if (hwLevel == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY &&
            physicalSize != null && (physicalSize.width < 3.0f || physicalSize.height < 3.0f)) {
            return true
        }

        return false
    }
}
