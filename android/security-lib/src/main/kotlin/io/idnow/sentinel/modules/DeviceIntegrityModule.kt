package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.bridge.AndroidBridge

internal class DeviceIntegrityModule(
    private val config: SecurityConfig
) : SecurityModule {

    override val moduleId = "device_integrity"

    override val isEnabled: Boolean
        get() = config.enableRootCheck || config.enableEmulatorCheck || config.enableTamperCheck

    override suspend fun check(): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()

        if (config.enableRootCheck) {
            val rootResult = AndroidBridge.checkRoot()
            if (rootResult != 0) flags.add(SecurityFlag.DEVICE_ROOTED)
        }

        // Emulator check (S-008), Frida (S-010), Xposed (S-011),
        // Debugger (S-013), Tamper (S-014) added in later stories

        return flags
    }
}
