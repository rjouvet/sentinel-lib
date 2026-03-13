package io.idnow.sentinel

/**
 * Immutable result of one [SecurityEvaluatorContract.evaluate] call.
 *
 * @param timestampMs injected by [PolicyEvaluator]; use [System.currentTimeMillis].
 *   Required (not defaulted) to keep SecurityReport deterministic under test.
 */
data class SecurityReport(
    val level: RiskLevel,
    val score: Int,
    val flags: Set<SecurityFlag>,
    val attestationToken: String? = null,
    val timestampMs: Long
) {
    /** Returns true if this report's risk level meets or exceeds [policy.blockLevel]. */
    fun isBlocked(policy: SecurityPolicy): Boolean = level >= policy.blockLevel
}
