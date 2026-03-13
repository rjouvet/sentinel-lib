package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityFlag

internal interface SecurityModule {
    val moduleId: String
    val isEnabled: Boolean
    /** Maximum time in milliseconds to wait for this module to complete. Default: 150ms. */
    val timeoutMs: Long get() = 150L
    suspend fun check(): Set<SecurityFlag>
}
