package io.idnow.sentinel

import org.junit.Assert.*
import org.junit.Test

class SecurityPolicyTest {

    @Test
    fun `default SecurityPolicy has HIGH blockLevel`() {
        val policy = SecurityPolicy()
        assertEquals(RiskLevel.HIGH, policy.blockLevel)
    }

    @Test
    fun `default SecurityPolicy has empty ignoredFlags`() {
        val policy = SecurityPolicy()
        assertTrue(policy.ignoredFlags.isEmpty())
    }

    @Test
    fun `default SecurityPolicy has empty customWeights`() {
        val policy = SecurityPolicy()
        assertTrue(policy.customWeights.isEmpty())
    }

    @Test
    fun `SecurityPolicy is a data class with copy()`() {
        val policy = SecurityPolicy()
        val modified = policy.copy(blockLevel = RiskLevel.CRITICAL)
        assertEquals(RiskLevel.CRITICAL, modified.blockLevel)
        // Original unchanged
        assertEquals(RiskLevel.HIGH, policy.blockLevel)
    }

    @Test
    fun `isBlocked returns true when level meets blockLevel`() {
        val policy = SecurityPolicy(blockLevel = RiskLevel.HIGH)
        val report = SecurityReport(
            level = RiskLevel.HIGH, score = 30, flags = emptySet(),
            timestampMs = System.currentTimeMillis()
        )
        assertTrue(report.isBlocked(policy))
    }

    @Test
    fun `isBlocked returns true when level exceeds blockLevel`() {
        val policy = SecurityPolicy(blockLevel = RiskLevel.MEDIUM)
        val report = SecurityReport(
            level = RiskLevel.HIGH, score = 30, flags = emptySet(),
            timestampMs = System.currentTimeMillis()
        )
        assertTrue(report.isBlocked(policy))
    }

    @Test
    fun `isBlocked returns false when level below blockLevel`() {
        val policy = SecurityPolicy(blockLevel = RiskLevel.CRITICAL)
        val report = SecurityReport(
            level = RiskLevel.HIGH, score = 30, flags = emptySet(),
            timestampMs = System.currentTimeMillis()
        )
        assertFalse(report.isBlocked(policy))
    }

    @Test
    fun `isBlocked with default policy HIGH report returns true`() {
        val policy = SecurityPolicy() // default blockLevel = HIGH
        val report = SecurityReport(
            level = RiskLevel.HIGH, score = 30, flags = emptySet(),
            timestampMs = System.currentTimeMillis()
        )
        assertTrue(report.isBlocked(policy))
    }

    @Test
    fun `isBlocked with default policy LOW report returns false`() {
        val policy = SecurityPolicy()
        val report = SecurityReport(
            level = RiskLevel.LOW, score = 0, flags = emptySet(),
            timestampMs = System.currentTimeMillis()
        )
        assertFalse(report.isBlocked(policy))
    }
}
