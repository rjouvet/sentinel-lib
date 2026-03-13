package io.idnow.sentinel.aggregation

import io.idnow.sentinel.SecurityPolicy
import io.idnow.sentinel.SecurityReport

internal object PolicyEvaluator {

    fun evaluate(
        rawFlags: Set<io.idnow.sentinel.SecurityFlag>,
        policy: SecurityPolicy,
        attestationToken: String? = null
    ): SecurityReport {
        // Remove ignored flags before scoring
        val activeFlags = rawFlags - policy.ignoredFlags

        val (score, level) = ScoreEngine.compute(activeFlags, policy)

        return SecurityReport(
            level = level,
            score = score,
            flags = activeFlags,
            attestationToken = attestationToken,
            timestampMs = System.currentTimeMillis()
        )
    }
}
