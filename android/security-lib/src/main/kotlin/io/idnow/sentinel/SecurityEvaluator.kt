package io.idnow.sentinel

import android.content.Context
import io.idnow.sentinel.aggregation.PolicyEvaluator
import io.idnow.sentinel.aggregation.SignalAggregator
import io.idnow.sentinel.modules.DeviceIntegrityModule
import io.idnow.sentinel.modules.SecurityModule

class SecurityEvaluator(
    context: Context,
    private val config: SecurityConfig = SecurityConfig(),
    private val policy: SecurityPolicy = SecurityPolicy()
) : SecurityEvaluatorContract {

    private val context: Context = context.applicationContext

    override suspend fun evaluate(): SecurityReport {
        val modules: List<SecurityModule> = buildModuleList()
        val aggregator = SignalAggregator(modules)
        val rawFlags = aggregator.aggregate()
        return PolicyEvaluator.evaluate(rawFlags, policy)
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

    /**
     * Builds the list of enabled security modules for this evaluation.
     * Each module implementation checks [SecurityConfig] via its [SecurityModule.isEnabled] property.
     * Modules are added story by story (S-006 onwards).
     */
    private fun buildModuleList(): List<SecurityModule> {
        return listOf(
            DeviceIntegrityModule(config, context)
            // Additional modules registered story by story
        )
    }
}
