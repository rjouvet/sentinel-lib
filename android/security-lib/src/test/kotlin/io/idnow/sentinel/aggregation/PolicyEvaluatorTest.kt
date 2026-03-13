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

    @Test
    fun `customWeights override reduces score for flagged signal`() {
        val policy = SecurityPolicy(customWeights = mapOf(SecurityFlag.VPN_ACTIVE to 0))
        val flags = setOf(SecurityFlag.VPN_ACTIVE)
        val report = PolicyEvaluator.evaluate(flags, policy)
        assertEquals(0, report.score)
        assertEquals(RiskLevel.LOW, report.level)
        // Flag still present in report even with 0 weight
        assertTrue(SecurityFlag.VPN_ACTIVE in report.flags)
    }

    @Test
    fun `ignoredFlags removes flag from report and score`() {
        val policy = SecurityPolicy(ignoredFlags = setOf(SecurityFlag.ACCESSIBILITY_ACTIVE))
        val flags = setOf(SecurityFlag.ACCESSIBILITY_ACTIVE)
        val report = PolicyEvaluator.evaluate(flags, policy)
        assertEquals(0, report.score)
        assertFalse(SecurityFlag.ACCESSIBILITY_ACTIVE in report.flags)
    }

    @Test
    fun `ignoredFlags removes flag from score but leaves others`() {
        val policy = SecurityPolicy(ignoredFlags = setOf(SecurityFlag.ACCESSIBILITY_ACTIVE))
        val flags = setOf(SecurityFlag.ACCESSIBILITY_ACTIVE, SecurityFlag.VPN_ACTIVE)
        val report = PolicyEvaluator.evaluate(flags, policy)
        // ACCESSIBILITY_ACTIVE (10pts) removed; VPN_ACTIVE (10pts) remains
        assertEquals(10, report.score)
        assertFalse(SecurityFlag.ACCESSIBILITY_ACTIVE in report.flags)
        assertTrue(SecurityFlag.VPN_ACTIVE in report.flags)
    }

    @Test
    fun `customWeights APP_TAMPERED zero reduces score but level stays CRITICAL`() {
        // Critical override is non-suppressible — even with 0 weight it stays CRITICAL
        val policy = SecurityPolicy(customWeights = mapOf(SecurityFlag.APP_TAMPERED to 0))
        val flags = setOf(SecurityFlag.APP_TAMPERED)
        val report = PolicyEvaluator.evaluate(flags, policy)
        assertEquals(0, report.score)
        assertEquals(RiskLevel.CRITICAL, report.level)
    }

    @Test
    fun `FRIDA_DETECTED alone forces HIGH level regardless of score`() {
        val policy = SecurityPolicy()
        val flags = setOf(SecurityFlag.FRIDA_DETECTED)
        val report = PolicyEvaluator.evaluate(flags, policy)
        // 35pts → HIGH by score alone, HIGH override also applies
        assertTrue(report.level >= RiskLevel.HIGH)
    }

    @Test
    fun `empty flags returns LOW level with score zero`() {
        val report = PolicyEvaluator.evaluate(emptySet(), SecurityPolicy())
        assertEquals(0, report.score)
        assertEquals(RiskLevel.LOW, report.level)
    }

    @Test
    fun `multiple flags accumulate score capped at 100`() {
        val policy = SecurityPolicy()
        // DEVICE_ROOTED(40) + APP_TAMPERED(40) + FRIDA_DETECTED(35) = 115 → capped at 100
        val flags = setOf(SecurityFlag.DEVICE_ROOTED, SecurityFlag.APP_TAMPERED, SecurityFlag.FRIDA_DETECTED)
        val report = PolicyEvaluator.evaluate(flags, policy)
        assertEquals(100, report.score)
        assertEquals(RiskLevel.CRITICAL, report.level)
    }
}
