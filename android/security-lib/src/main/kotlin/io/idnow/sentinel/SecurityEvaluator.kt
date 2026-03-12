package io.idnow.sentinel

import android.content.Context

/**
 * Concrete implementation of [SecurityEvaluatorContract].
 * Always stores [applicationContext] to prevent Activity memory leaks.
 */
class SecurityEvaluator(
    context: Context,
    private val config: SecurityConfig = SecurityConfig()
) : SecurityEvaluatorContract {

    // Always hold applicationContext — never the Activity context.
    private val context: Context = context.applicationContext

    override suspend fun evaluate(): SecurityReport {
        // Stub — aggregation engine wired in S-003
        return SecurityReport(
            level = RiskLevel.LOW,
            score = 0,
            flags = emptySet(),
            timestampMs = System.currentTimeMillis()
        )
    }

    override fun evaluateCamera(cameraId: String): Set<SecurityFlag> {
        // Stub — CameraIntegrityModule wired in S-016
        return emptySet()
    }

    override fun startCaptureWindow() {
        // Stub — SensorIntegrityModule capture window wired in S-030
    }

    override fun stopCaptureWindow(): Set<SecurityFlag> {
        // Stub — SensorIntegrityModule capture window wired in S-030
        return emptySet()
    }
}
