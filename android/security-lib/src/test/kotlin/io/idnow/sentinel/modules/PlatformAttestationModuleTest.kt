package io.idnow.sentinel.modules

import android.content.Context
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for S-035: Play Integrity Attestation.
 *
 * The [PlatformAttestationModule.check] path that actually calls Play Integrity cannot be tested
 * in JVM unit tests (Play Integrity SDK requires Play Services at runtime). Tests instead verify:
 *  - Module-level guarding (disabled, null nonce)
 *  - [PlatformAttestationModule.decodeAndEvaluateToken] logic with crafted JWT strings
 *  - Graceful degradation when an exception is thrown
 */
class PlatformAttestationModuleTest {

    private val mockContext = mockk<Context>(relaxed = true)

    // --- Helper: build a minimal JWT string with a given payload JSON ---

    private fun buildJwt(payloadJson: String): String {
        val header = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"ES256"}""".toByteArray())
        val payload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payloadJson.toByteArray())
        return "$header.$payload.fakesig"
    }

    // --- isEnabled ---

    @Test
    fun `module disabled when enableAttestation is false`() {
        val config = SecurityConfig(enableAttestation = false)
        val module = PlatformAttestationModule(config, mockContext)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when enableAttestation is true`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        assertTrue(module.isEnabled)
    }

    // --- check() guard: attestationNonce null ---

    @Test
    fun `check returns empty when attestationNonce is null`() = runTest {
        val config = SecurityConfig(enableAttestation = true, attestationNonce = null)
        val module = PlatformAttestationModule(config, mockContext)
        val result = module.check()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `check returns empty when enableAttestation is false even with nonce`() = runTest {
        // isEnabled = false means SignalAggregator skips this module, but we also verify
        // that check() itself is safe to call. With the isEnabled guard, it returns early
        // with emptySet() before attempting any Play Integrity call.
        val config = SecurityConfig(enableAttestation = false, attestationNonce = "test-nonce")
        val module = PlatformAttestationModule(config, mockContext)
        val result = module.check()
        assertTrue(result.isEmpty())
    }

    // --- decodeAndEvaluateToken() logic ---

    @Test
    fun `decodeAndEvaluateToken returns DEVICE_INTEGRITY_FAILED when MEETS_DEVICE_INTEGRITY absent`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        val payload = """{"requestDetails":{},"deviceIntegrity":{"deviceRecognitionVerdict":[]}}"""
        val jwt = buildJwt(payload)
        val result = module.decodeAndEvaluateToken(jwt)
        assertTrue(SecurityFlag.DEVICE_INTEGRITY_FAILED in result)
    }

    @Test
    fun `decodeAndEvaluateToken returns empty when MEETS_DEVICE_INTEGRITY is present`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        val payload = """{"deviceIntegrity":{"deviceRecognitionVerdict":["MEETS_DEVICE_INTEGRITY"]}}"""
        val jwt = buildJwt(payload)
        val result = module.decodeAndEvaluateToken(jwt)
        assertFalse(SecurityFlag.DEVICE_INTEGRITY_FAILED in result)
    }

    @Test
    fun `decodeAndEvaluateToken returns empty when MEETS_STRONG_INTEGRITY also present`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        val payload = """{"deviceIntegrity":{"deviceRecognitionVerdict":["MEETS_DEVICE_INTEGRITY","MEETS_STRONG_INTEGRITY"]}}"""
        val jwt = buildJwt(payload)
        val result = module.decodeAndEvaluateToken(jwt)
        assertFalse(SecurityFlag.DEVICE_INTEGRITY_FAILED in result)
    }

    @Test
    fun `decodeAndEvaluateToken returns empty for malformed JWT (too few parts)`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        val result = module.decodeAndEvaluateToken("not.a.valid.jwt.extra")
        // 5 parts → != 3 → emptySet
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeAndEvaluateToken returns empty for single-part string`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        val result = module.decodeAndEvaluateToken("onlyonepart")
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeAndEvaluateToken returns empty for invalid base64 in payload`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        // Middle segment is not valid base64url
        val result = module.decodeAndEvaluateToken("header.!!!invalid!!!.signature")
        // Exception caught → emptySet
        assertTrue(result.isEmpty())
    }

    @Test
    fun `decodeAndEvaluateToken DEVICE_INTEGRITY_FAILED when verdict is empty array`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        val payload = """{"deviceIntegrity":{"deviceRecognitionVerdict":["MEETS_BASIC_INTEGRITY"]}}"""
        val jwt = buildJwt(payload)
        val result = module.decodeAndEvaluateToken(jwt)
        // MEETS_BASIC_INTEGRITY only, not MEETS_DEVICE_INTEGRITY → flag raised
        assertTrue(SecurityFlag.DEVICE_INTEGRITY_FAILED in result)
    }

    @Test
    fun `decodeAndEvaluateToken returns DEVICE_INTEGRITY_FAILED when MEETS_DEVICE_INTEGRITY only appears in nonce`() {
        val config = SecurityConfig(enableAttestation = true)
        val module = PlatformAttestationModule(config, mockContext)
        // Attacker-injected string in nonce — string match would falsely pass, JSON parse correctly fails
        val payload = """{"requestDetails":{"nonce":"MEETS_DEVICE_INTEGRITY_bypass"},"deviceIntegrity":{"deviceRecognitionVerdict":[]}}"""
        val jwt = buildJwt(payload)
        val result = module.decodeAndEvaluateToken(jwt)
        assertTrue(SecurityFlag.DEVICE_INTEGRITY_FAILED in result)
    }

    // --- lastToken side-effect ---

    @Test
    fun `lastToken is null before any check call`() {
        val config = SecurityConfig(enableAttestation = true, attestationNonce = "nonce")
        val module = PlatformAttestationModule(config, mockContext)
        assertNull(module.lastToken)
    }

    @Test
    fun `check with null nonce leaves lastToken null`() = runTest {
        val config = SecurityConfig(enableAttestation = true, attestationNonce = null)
        val module = PlatformAttestationModule(config, mockContext)
        module.check()
        assertNull(module.lastToken)
    }
}
