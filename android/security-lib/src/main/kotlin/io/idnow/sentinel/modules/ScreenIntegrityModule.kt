package io.idnow.sentinel.modules

import android.content.Context
import android.view.accessibility.AccessibilityManager
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag

internal class ScreenIntegrityModule(
    private val config: SecurityConfig,
    private val context: Context
) : SecurityModule {

    override val moduleId = "screen_integrity"

    override val isEnabled: Boolean
        get() = config.enableScreenCheck

    override suspend fun check(): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        if (am.isEnabled) {
            flags.add(SecurityFlag.ACCESSIBILITY_ACTIVE)
        }
        return flags
    }
}
