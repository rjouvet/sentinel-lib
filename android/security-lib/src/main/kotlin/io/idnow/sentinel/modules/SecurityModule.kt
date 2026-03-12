package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityFlag

internal interface SecurityModule {
    val moduleId: String
    val isEnabled: Boolean
    suspend fun check(): Set<SecurityFlag>
}
