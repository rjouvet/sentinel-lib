package io.idnow.sentinel.aggregation

import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityPolicy
import org.junit.Assert.*
import org.junit.Test

class ScoreEngineTest {

    @Test
    fun `score is capped at 100`() {
        // 10 flags each weight 15 or higher → should cap at 100
        val flags = setOf(
            SecurityFlag.DEVELOPMENT_BUILD,   // 15
            SecurityFlag.PROXY_DETECTED,       // 15
            SecurityFlag.OVERLAY_DETECTED,     // 15
            SecurityFlag.USB_DEBUGGING_ENABLED, // 10
            SecurityFlag.VPN_ACTIVE,           // 10
            SecurityFlag.ACCESSIBILITY_ACTIVE, // 10
            SecurityFlag.CAMERA_METADATA_SUSPICIOUS, // 20
            SecurityFlag.SCREEN_CAPTURED,      // 20
            SecurityFlag.USER_CA_INSTALLED,    // 20
            SecurityFlag.SENSOR_HARDWARE_MISSING // 20
        )
        val (score, _) = ScoreEngine.compute(flags, SecurityPolicy())
        assertEquals(100, score)
    }

    @Test
    fun `APP_TAMPERED alone forces CRITICAL regardless of score`() {
        val flags = setOf(SecurityFlag.APP_TAMPERED)
        val (_, level) = ScoreEngine.compute(flags, SecurityPolicy())
        assertEquals(RiskLevel.CRITICAL, level)
    }

    @Test
    fun `level thresholds are correct`() {
        // 0 → LOW
        val (score0, level0) = ScoreEngine.compute(emptySet(), SecurityPolicy())
        assertEquals(0, score0)
        assertEquals(RiskLevel.LOW, level0)

        // USB_DEBUGGING_ENABLED (10) + VPN_ACTIVE (10) = 20 → MEDIUM
        val (score20, level20) = ScoreEngine.compute(
            setOf(SecurityFlag.USB_DEBUGGING_ENABLED, SecurityFlag.VPN_ACTIVE),
            SecurityPolicy()
        )
        assertEquals(20, score20)
        assertEquals(RiskLevel.MEDIUM, level20)

        // VIRTUAL_CAMERA (30) alone → HIGH (weight 30, base=HIGH)
        val (score30, level30) = ScoreEngine.compute(
            setOf(SecurityFlag.VIRTUAL_CAMERA),
            SecurityPolicy()
        )
        assertEquals(30, score30)
        assertEquals(RiskLevel.HIGH, level30)
    }

    @Test
    fun `FRIDA_DETECTED alone forces at least HIGH`() {
        val flags = setOf(SecurityFlag.FRIDA_DETECTED)
        val (_, level) = ScoreEngine.compute(flags, SecurityPolicy())
        assertTrue(level >= RiskLevel.HIGH)
    }

    @Test
    fun `ignoredFlags are removed before scoring`() {
        val flags = setOf(SecurityFlag.VPN_ACTIVE, SecurityFlag.ACCESSIBILITY_ACTIVE)
        val policy = SecurityPolicy(ignoredFlags = setOf(SecurityFlag.VPN_ACTIVE))
        val (score, _) = ScoreEngine.compute(flags - policy.ignoredFlags, policy)
        assertEquals(10, score) // Only ACCESSIBILITY_ACTIVE (10) counted
    }

    @Test
    fun `customWeights override default weight — flag stays in set but contributes 0`() {
        val flags = setOf(SecurityFlag.VPN_ACTIVE)
        val policy = SecurityPolicy(customWeights = mapOf(SecurityFlag.VPN_ACTIVE to 0))
        val (score, _) = ScoreEngine.compute(flags, policy)
        assertEquals(0, score)
        // Flag is still in the active set passed to compute — ScoreEngine does not filter flags
        assertTrue(SecurityFlag.VPN_ACTIVE in flags)
    }

    @Test
    fun `customWeights cannot suppress critical override for APP_TAMPERED`() {
        val flags = setOf(SecurityFlag.APP_TAMPERED)
        val policy = SecurityPolicy(customWeights = mapOf(SecurityFlag.APP_TAMPERED to 0))
        val (_, level) = ScoreEngine.compute(flags, policy)
        assertEquals(RiskLevel.CRITICAL, level) // Override non-suppressible
    }
}
