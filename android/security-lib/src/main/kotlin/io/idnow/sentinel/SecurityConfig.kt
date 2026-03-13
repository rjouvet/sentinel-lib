package io.idnow.sentinel

/**
 * Fully immutable configuration value object.
 * All properties are [val] — [SecurityConfig] is immutable after construction.
 */
data class SecurityConfig(
    val enableRootCheck: Boolean = true,
    val enableEmulatorCheck: Boolean = true,
    val enableTamperCheck: Boolean = true,
    val enableCameraCheck: Boolean = true,
    val enableNetworkCheck: Boolean = true,
    val enableScreenCheck: Boolean = true,
    val enableSensorCheck: Boolean = true,
    val enableAttestation: Boolean = false,
    val expectedSignatureSha256: String? = null,
    val pinnedCertificates: List<String> = emptyList(),
    val pinnedHostname: String = "*.idnow.io",
    val attestationNonce: String? = null,
    val enableLiveness: Boolean = false,
    val livenessModelPath: String? = null,
)
