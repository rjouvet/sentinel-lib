package io.idnow.sentinel.sample.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.idnow.sentinel.RiskLevel

@Composable
fun SentinelSampleTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else      -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

/**
 * Maps a [RiskLevel] to a display color.
 * LOW = green, MEDIUM = amber, HIGH = red, CRITICAL = deep red.
 */
@Composable
fun riskLevelColor(level: RiskLevel): Color = when (level) {
    RiskLevel.LOW      -> MaterialTheme.colorScheme.primary
    RiskLevel.MEDIUM   -> MaterialTheme.colorScheme.tertiary
    RiskLevel.HIGH     -> MaterialTheme.colorScheme.error
    RiskLevel.CRITICAL -> MaterialTheme.colorScheme.error
}

/** One-line description for each SecurityFlag shown in the Report screen. */
fun flagDescription(flagName: String): String = when (flagName) {
    "DEVICE_ROOTED" -> "Root access detected via su/Magisk"
    "DEVICE_EMULATOR" -> "Running on an Android emulator"
    "DEVICE_JAILBROKEN" -> "Device jailbreak detected"
    "APP_TAMPERED" -> "APK signature mismatch — repackaged binary"
    "FRIDA_DETECTED" -> "Frida instrumentation framework active"
    "XPOSED_DETECTED" -> "Xposed/LSPosed framework installed"
    "SUBSTRATE_DETECTED" -> "Cydia Substrate / libhooker detected"
    "DEBUGGER_ATTACHED" -> "Debugger attached to process"
    "VIRTUAL_CAMERA" -> "Virtual/software camera detected"
    "CAMERA_METADATA_SUSPICIOUS" -> "Frame timestamp anomaly in camera feed"
    "PROXY_DETECTED" -> "HTTP proxy configured on device"
    "VPN_ACTIVE" -> "VPN connection active"
    "USER_CA_INSTALLED" -> "User-installed certificate authority present"
    "SCREEN_CAPTURED" -> "Screen recording or cast active"
    "OVERLAY_DETECTED" -> "Screen overlay (tapjacking risk) detected"
    "ACCESSIBILITY_ACTIVE" -> "Accessibility service with screen access enabled"
    "USB_DEBUGGING_ENABLED" -> "ADB / wireless ADB enabled"
    "DEVELOPMENT_BUILD" -> "Device running userdebug or eng build"
    "BOOTLOADER_UNLOCKED" -> "Bootloader is unlocked"
    "SENSOR_HARDWARE_MISSING" -> "Gyroscope or accelerometer absent"
    "SENSOR_STATIC_VALUES" -> "Sensor reports constant values (emulated)"
    "DEVICE_STATIONARY_DURING_CAPTURE" -> "Device did not move during face capture"
    "VIDEO_INJECTION_SUSPECTED" -> "Face movement with stationary device — injection suspected"
    "DEVICE_INTEGRITY_FAILED" -> "Play Integrity verdict: device integrity not met"
    "LIVENESS_CHECK_FAILED" -> "Passive liveness score below threshold"
    else -> flagName.lowercase().replace('_', ' ')
}
