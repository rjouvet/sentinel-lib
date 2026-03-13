package io.idnow.sentinel.modules

import android.content.Context
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal class PlatformAttestationModule(
    private val config: SecurityConfig,
    private val context: Context
) : SecurityModule {

    override val moduleId = "platform_attestation"

    override val isEnabled: Boolean
        get() = config.enableAttestation

    override val timeoutMs: Long get() = 5_000L

    /**
     * The raw JWT attestation token from Play Integrity, populated as a side effect of [check].
     * Null if attestation was not requested, not available, or failed.
     * Read by [SecurityEvaluator] after evaluation to propagate into [SecurityReport.attestationToken].
     */
    internal var lastToken: String? = null
        private set

    override suspend fun check(): Set<SecurityFlag> {
        if (!isEnabled || config.attestationNonce == null) return emptySet()
        return try {
            requestIntegrityToken(config.attestationNonce)
        } catch (_: Exception) {
            // Graceful degradation: no Play Services, missing dependency, or API error → no flag
            emptySet()
        }
    }

    private suspend fun requestIntegrityToken(nonce: String): Set<SecurityFlag> {
        val manager = IntegrityManagerFactory.create(context)
        val request = IntegrityTokenRequest.builder()
            .setNonce(nonce)
            .build()

        val tokenResponse = suspendCancellableCoroutine<com.google.android.play.core.integrity.IntegrityTokenResponse?> { cont ->
            manager.requestIntegrityToken(request)
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resume(null) }
        } ?: return emptySet()

        val jwtToken = tokenResponse.token()
        lastToken = jwtToken
        return decodeAndEvaluateToken(jwtToken)
    }

    /**
     * Decodes the JWT payload (base64url, middle segment) and checks for a MEETS_DEVICE_INTEGRITY
     * verdict. Exposed as internal for direct unit testing with crafted JWT strings.
     */
    internal fun decodeAndEvaluateToken(jwtToken: String): Set<SecurityFlag> {
        return try {
            val parts = jwtToken.split(".")
            if (parts.size != 3) return emptySet()
            // JWT uses base64url without padding — re-pad before decoding
            val padded = parts[1].replace('-', '+').replace('_', '/')
                .let { it + "=".repeat((4 - it.length % 4) % 4) }
            val payloadJson = String(java.util.Base64.getDecoder().decode(padded))

            val payload = org.json.JSONObject(payloadJson)
            val deviceIntegrity = payload.optJSONObject("deviceIntegrity")
            val verdicts = deviceIntegrity?.optJSONArray("deviceRecognitionVerdict")

            val meetsIntegrity = verdicts != null && (0 until verdicts.length())
                .any { verdicts.getString(it) == "MEETS_DEVICE_INTEGRITY" }

            if (!meetsIntegrity) setOf(SecurityFlag.DEVICE_INTEGRITY_FAILED) else emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    }
}
