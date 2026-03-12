package io.idnow.sentinel

import okhttp3.OkHttpClient

/**
 * Certificate pinning helper. Separated from [SecurityEvaluatorContract] —
 * HTTP client construction is infrastructure, not evaluation.
 */
class NetworkSecurityHelper(private val config: SecurityConfig) {

    /**
     * Build an [OkHttpClient] with certificate pinning backed by native pin storage.
     * Real pinning implemented in S-023.
     */
    fun createPinnedOkHttpClient(): OkHttpClient {
        // Stub — real pinning wired in S-023
        return OkHttpClient()
    }
}
