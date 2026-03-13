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

        val fridaResult = AndroidBridge.checkFrida()
        if (fridaResult != 0) flags.add(SecurityFlag.FRIDA_DETECTED)

        // Kotlin-layer Xposed check (ART classloader scan)
        val xposedKotlin = detectXposedKotlin()
        // Native /proc/maps scan
        val xposedNative = AndroidBridge.checkXposed() != 0
        if (xposedKotlin || xposedNative) flags.add(SecurityFlag.XPOSED_DETECTED)

        val debuggerResult = AndroidBridge.checkDebugger()
        if (debuggerResult != 0) flags.add(SecurityFlag.DEBUGGER_ATTACHED)

        // Tamper (S-014) added in later stories

        return flags
    }

    private fun detectXposedKotlin(): Boolean {
        // Check if XposedBridge class is loaded in the current classloader
        try {
            Class.forName("de.robv.android.xposed.XposedBridge")
            return true
        } catch (_: Throwable) { }

        // Check classpath for XposedBridge.jar (present on Xposed devices)
        val classPath = System.getProperty("java.class.path") ?: ""
        if (classPath.contains("XposedBridge")) return true

        return false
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
