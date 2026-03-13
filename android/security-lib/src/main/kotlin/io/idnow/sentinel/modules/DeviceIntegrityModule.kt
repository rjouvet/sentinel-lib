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

        if (config.enableEmulatorCheck) {
            // Kotlin Build property checks (these are harder to hook than native JNI calls
            // for Build properties, but native QEMU file check provides the stronger signal)
            val buildEmulator = isBuildEmulator()
            val nativeEmulator = AndroidBridge.checkEmulator() != 0
            if (buildEmulator || nativeEmulator) flags.add(SecurityFlag.DEVICE_EMULATOR)
        }

        if (config.enableRootCheck) {
            // Frida is typically used alongside root access — group under the same config toggle
            val fridaResult = AndroidBridge.checkFrida()
            if (fridaResult != 0) flags.add(SecurityFlag.FRIDA_DETECTED)
        }

        // Xposed (S-011), Debugger (S-013), Tamper (S-014) added in later stories

        return flags
    }

    private fun isBuildEmulator(): Boolean {
        val fingerprint = android.os.Build.FINGERPRINT.lowercase()
        val model = android.os.Build.MODEL.lowercase()
        val manufacturer = android.os.Build.MANUFACTURER.lowercase()
        val hardware = android.os.Build.HARDWARE.lowercase()
        val product = android.os.Build.PRODUCT.lowercase()

        return fingerprint.contains("generic") ||
            fingerprint.contains("unknown") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            manufacturer.contains("genymotion") ||
            (manufacturer.contains("unknown") && model.contains("unknown"))
    }
}
