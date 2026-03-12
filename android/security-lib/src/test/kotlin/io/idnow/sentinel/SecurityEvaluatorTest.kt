package io.idnow.sentinel

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SecurityEvaluatorTest {

    @Test
    fun `SecurityReport timestampMs is passed through correctly`() {
        val ts = 1700000000000L
        val report = SecurityReport(
            level = RiskLevel.LOW,
            score = 0,
            flags = emptySet(),
            timestampMs = ts
        )
        assertEquals(ts, report.timestampMs)
    }

    @Test
    fun `RiskLevel ordinal ordering is correct`() {
        assertTrue(RiskLevel.LOW < RiskLevel.MEDIUM)
        assertTrue(RiskLevel.MEDIUM < RiskLevel.HIGH)
        assertTrue(RiskLevel.HIGH < RiskLevel.CRITICAL)
        assertEquals(0, RiskLevel.LOW.ordinal)
        assertEquals(1, RiskLevel.MEDIUM.ordinal)
        assertEquals(2, RiskLevel.HIGH.ordinal)
        assertEquals(3, RiskLevel.CRITICAL.ordinal)
    }

    @Test
    fun `SecurityReport isBlocked respects blockLevel`() {
        val highReport = SecurityReport(level = RiskLevel.HIGH, score = 30, flags = emptySet(), timestampMs = 0)
        val highPolicy = SecurityPolicy(blockLevel = RiskLevel.HIGH)
        val critPolicy = SecurityPolicy(blockLevel = RiskLevel.CRITICAL)
        assertTrue(highReport.isBlocked(highPolicy))
        assertFalse(highReport.isBlocked(critPolicy))
    }

    @Test
    fun `SecurityFlag has 25 values`() {
        assertEquals(25, SecurityFlag.values().size)
    }

    @Test
    fun `SecurityConfig default enables all core checks and disables attestation`() {
        val config = SecurityConfig()
        assertTrue(config.enableRootCheck)
        assertTrue(config.enableEmulatorCheck)
        assertTrue(config.enableTamperCheck)
        assertTrue(config.enableCameraCheck)
        assertTrue(config.enableNetworkCheck)
        assertTrue(config.enableScreenCheck)
        assertTrue(config.enableSensorCheck)
        assertFalse(config.enableAttestation)
    }
}
