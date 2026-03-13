package io.idnow.sentinel.modules

import android.content.Context
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag

/**
 * Passive liveness detection module.
 * Requires [SecurityConfig.enableLiveness] = true and a non-null [SecurityConfig.livenessModelPath].
 *
 * The host SDK provides frames via [SecurityEvaluator.evaluateLiveness].
 * When called from the generic [SecurityEvaluator.evaluate] path, this module
 * has no frame to process and returns an empty set.
 */
internal class LivenessModule(
    private val config: SecurityConfig,
    private val context: Context
) : SecurityModule {

    override val moduleId = "liveness"
    override val isEnabled: Boolean get() = config.enableLiveness

    override suspend fun check(): Set<SecurityFlag> {
        // No frame available via generic evaluate() path — skip
        // Actual liveness evaluation happens via SecurityEvaluator.evaluateLiveness(bitmap)
        return emptySet()
    }
}
