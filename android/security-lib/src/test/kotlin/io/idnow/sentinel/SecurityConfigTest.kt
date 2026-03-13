package io.idnow.sentinel

import org.junit.Assert.*
import org.junit.Test

class SecurityConfigTest {

    @Test
    fun `SecurityConfig default enables all core checks`() {
        val config = SecurityConfig()
        assertTrue(config.enableRootCheck)
        assertTrue(config.enableEmulatorCheck)
        assertTrue(config.enableTamperCheck)
        assertTrue(config.enableCameraCheck)
        assertTrue(config.enableNetworkCheck)
        assertTrue(config.enableScreenCheck)
        assertTrue(config.enableSensorCheck)
    }

    @Test
    fun `SecurityConfig default disables attestation`() {
        val config = SecurityConfig()
        assertFalse(config.enableAttestation)
        assertNull(config.attestationNonce)
        assertNull(config.expectedSignatureSha256)
        assertTrue(config.pinnedCertificates.isEmpty())
    }

    @Test
    fun `SecurityConfig is immutable — copy produces new instance`() {
        val config = SecurityConfig()
        val modified = config.copy(enableRootCheck = false)
        assertTrue(config.enableRootCheck)      // original unchanged
        assertFalse(modified.enableRootCheck)   // copy modified
    }

    @Test
    fun `SecurityPolicy default blockLevel is HIGH`() {
        val policy = SecurityPolicy()
        assertEquals(RiskLevel.HIGH, policy.blockLevel)
        assertTrue(policy.ignoredFlags.isEmpty())
        assertTrue(policy.customWeights.isEmpty())
    }
}
