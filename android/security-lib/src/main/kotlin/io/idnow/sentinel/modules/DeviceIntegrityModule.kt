package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.bridge.AndroidBridge

internal class DeviceIntegrityModule(
    private val config: SecurityConfig,
    private val context: android.content.Context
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
                val encoded = android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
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
