package io.idnow.sentinel

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient

/**
 * Certificate pinning helper. Separated from [SecurityEvaluatorContract] —
 * HTTP client construction is infrastructure, not evaluation.
 */
class NetworkSecurityHelper(private val config: SecurityConfig) {

    /**
     * Build an [OkHttpClient] with certificate pinning using SHA-256 pin hashes
     * from [SecurityConfig.pinnedCertificates].
     *
     * Each entry in [SecurityConfig.pinnedCertificates] must be a SHA-256 base64
     * hash as returned by `openssl x509 -pubkey | openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | base64`.
     *
     * Pins are applied to [SecurityConfig.pinnedHostname] (default `*.idnow.io`).
     * Integrators should supply at least 2 pins (leaf + backup) to allow certificate rotation.
     */
    fun createPinnedOkHttpClient(): OkHttpClient {
        if (config.pinnedCertificates.isEmpty()) {
            return OkHttpClient()
        }

        val pinner = CertificatePinner.Builder().apply {
            config.pinnedCertificates.forEach { hash ->
                add(config.pinnedHostname, "sha256/$hash")
            }
        }.build()

        return OkHttpClient.Builder()
            .certificatePinner(pinner)
            .build()
    }
}
