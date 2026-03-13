package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.bridge.AndroidBridge
import io.idnow.sentinel.bridge.NativeBridge

internal class DeviceIntegrityModule(
    private val config: SecurityConfig,
    private val context: android.content.Context,
    private val bridge: NativeBridge = AndroidBridge
) : SecurityModule {

    override val moduleId = "device_integrity"

    override val isEnabled: Boolean
        get() = config.enableRootCheck || config.enableEmulatorCheck || config.enableTamperCheck

    override suspend fun check(): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()

        if (config.enableRootCheck) {
            val rootResult = bridge.checkRoot()
            if (rootResult != 0) flags.add(SecurityFlag.DEVICE_ROOTED)
        }

        if (config.enableEmulatorCheck) {
            // Kotlin Build property checks (these are harder to hook than native JNI calls
            // for Build properties, but native QEMU file check provides the stronger signal)
            val buildEmulator = isBuildEmulator()
            val nativeEmulator = bridge.checkEmulator() != 0
            if (buildEmulator || nativeEmulator) flags.add(SecurityFlag.DEVICE_EMULATOR)
        }

        val fridaResult = bridge.checkFrida()
        if (fridaResult != 0) flags.add(SecurityFlag.FRIDA_DETECTED)

        // Kotlin-layer Xposed check (ART classloader scan)
        val xposedKotlin = detectXposedKotlin()
        // Native /proc/maps scan
        val xposedNative = bridge.checkXposed() != 0
        if (xposedKotlin || xposedNative) flags.add(SecurityFlag.XPOSED_DETECTED)

        val debuggerResult = bridge.checkDebugger()
        if (debuggerResult != 0) flags.add(SecurityFlag.DEBUGGER_ATTACHED)

        // USB / wireless ADB debugging (S-032)
        if (isUsbDebuggingEnabled()) {
            flags.add(SecurityFlag.USB_DEBUGGING_ENABLED)
        }

        // Development build detection (S-033)
        if (isDevelopmentBuild()) {
            flags.add(SecurityFlag.DEVELOPMENT_BUILD)
        }

        // Bootloader unlock detection (S-034)
        val bootState = bridge.checkBootloaderState()
        if (bootState != "green") {
            flags.add(SecurityFlag.BOOTLOADER_UNLOCKED)
        }

        if (config.enableTamperCheck && config.expectedSignatureSha256 != null) {
            if (!isSignatureValid(config.expectedSignatureSha256)) {
                flags.add(SecurityFlag.APP_TAMPERED)
            }
        }

        return flags
    }

    @Suppress("DEPRECATION")
    private fun isSignatureValid(expectedSha256: String): Boolean {
        return try {
            val pm = context.packageManager
            val packageName = context.packageName

            // API 28+: use GET_SIGNING_CERTIFICATES
            // API 26-27: fall back to deprecated GET_SIGNATURES
            val signatures = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pm.getPackageInfo(packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo
                    ?.apkContentsSigners
                    ?: emptyArray()
            } else {
                pm.getPackageInfo(packageName, android.content.pm.PackageManager.GET_SIGNATURES)
                    .signatures
                    ?: emptyArray()
            }

            val md = java.security.MessageDigest.getInstance("SHA-256")
            signatures.any { sig ->
                val hash = md.digest(sig.toByteArray())
                val encoded = java.util.Base64.getEncoder().encodeToString(hash)
                encoded == expectedSha256
            }
        } catch (e: Exception) {
            // On any error, assume invalid rather than silently passing
            false
        }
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

    private fun isUsbDebuggingEnabled(): Boolean {
        return android.provider.Settings.Global.getInt(
            context.contentResolver,
            android.provider.Settings.Global.ADB_ENABLED,
            0
        ) == 1 || android.provider.Settings.Global.getInt(
            context.contentResolver,
            "adb_wifi_enabled",
            0
        ) == 1
    }

    private fun isDevelopmentBuild(): Boolean {
        return android.os.Build.TYPE == "userdebug" || android.os.Build.TYPE == "eng"  // null-safe via Kotlin ==
    }

    private fun isBuildEmulator(): Boolean {
        val fingerprint = android.os.Build.FINGERPRINT?.lowercase() ?: ""
        val model = android.os.Build.MODEL?.lowercase() ?: ""
        val manufacturer = android.os.Build.MANUFACTURER?.lowercase() ?: ""
        val hardware = android.os.Build.HARDWARE?.lowercase() ?: ""
        val product = android.os.Build.PRODUCT?.lowercase() ?: ""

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
