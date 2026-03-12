package io.idnow.sentinel

/**
 * Fully immutable runtime policy.
 * All properties are [val] — [SecurityPolicy] is immutable after construction.
 */
data class SecurityPolicy(
    val blockLevel: RiskLevel = RiskLevel.HIGH,
    val ignoredFlags: Set<SecurityFlag> = emptySet(),
    val customWeights: Map<SecurityFlag, Int> = emptyMap()
)
