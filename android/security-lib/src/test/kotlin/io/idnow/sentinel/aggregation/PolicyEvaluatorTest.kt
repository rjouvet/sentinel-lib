package io.idnow.sentinel.aggregation

import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityPolicy
import org.junit.Assert.*
import org.junit.Test

class PolicyEvaluatorTest {

    @Test
    fun `ignoredFlags are removed from flags set and score`() {
        val rawFlags = setOf(SecurityFlag.VPN_ACTIVE, SecurityFlag.ACCESSIBILITY_ACTIVE)
        val policy = SecurityPolicy(ignoredFlags = setOf(SecurityFlag.VPN_ACTIVE))
        val report = PolicyEvaluator.evaluate(rawFlags, policy)
        assertFalse(SecurityFlag.VPN_ACTIVE in report.flags)
        assertEquals(10, report.score) // Only ACCESSIBILITY_ACTIVE (10) counted
    }

    @Test
    fun `customWeights override lowers score but flag stays in report`() {
        val rawFlags = setOf(SecurityFlag.VPN_ACTIVE)
        val policy = SecurityPolicy(customWeights = mapOf(SecurityFlag.VPN_ACTIVE to 0))
        val report = PolicyEvaluator.evaluate(rawFlags, policy)
        assertTrue(SecurityFlag.VPN_ACTIVE in report.flags)
        assertEquals(0, report.score)
        assertEquals(RiskLevel.LOW, report.level)
    }

    @Test
    fun `customWeights cannot suppress APP_TAMPERED critical override`() {
        val rawFlags = setOf(SecurityFlag.APP_TAMPERED)
        val policy = SecurityPolicy(customWeights = mapOf(SecurityFlag.APP_TAMPERED to 0))
        val report = PolicyEvaluator.evaluate(rawFlags, policy)
        assertEquals(RiskLevel.CRITICAL, report.level)
    }

    @Test
    fun `timestampMs is set to a recent time`() {
        val before = System.currentTimeMillis()
        val report = PolicyEvaluator.evaluate(emptySet(), SecurityPolicy())
        val after = System.currentTimeMillis()
        assertTrue(report.timestampMs in before..after)
    }

    @Test
    fun `blockLevel HIGH — report at HIGH is blocked`() {
        val rawFlags = setOf(SecurityFlag.VIRTUAL_CAMERA, SecurityFlag.VPN_ACTIVE)
        val report = PolicyEvaluator.evaluate(rawFlags, SecurityPolicy())
        // VIRTUAL_CAMERA (30) + VPN_ACTIVE (10) = 40 → HIGH; plus VIRTUAL_CAMERA+other = HIGH override
        assertTrue(report.isBlocked(SecurityPolicy(blockLevel = RiskLevel.HIGH)))
        assertFalse(report.isBlocked(SecurityPolicy(blockLevel = RiskLevel.CRITICAL)))
    }
}
