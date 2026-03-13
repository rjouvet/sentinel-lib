package io.idnow.sentinel.sample.ui.policy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityPolicy
import io.idnow.sentinel.SecurityReport

class PolicyViewModel : ViewModel() {

    var blockLevel by mutableStateOf(RiskLevel.HIGH)
    val ignoredFlags = mutableStateMapOf<SecurityFlag, Boolean>()
    // Custom weights per flag. Null = use library default.
    val customWeights = mutableStateMapOf<SecurityFlag, Int>()

    var isBlocked by mutableStateOf<Boolean?>(null)
        private set

    // Hardcoded defaults matching ScoreEngine (ScoreEngine is internal — cannot import it)
    val defaultWeights: Map<SecurityFlag, Int> = mapOf(
        SecurityFlag.DEVICE_ROOTED to 40,
        SecurityFlag.DEVICE_JAILBROKEN to 40,
        SecurityFlag.APP_TAMPERED to 40,
        SecurityFlag.FRIDA_DETECTED to 35,
        SecurityFlag.LIVENESS_CHECK_FAILED to 35,
        SecurityFlag.XPOSED_DETECTED to 30,
        SecurityFlag.SUBSTRATE_DETECTED to 30,
        SecurityFlag.DEBUGGER_ATTACHED to 30,
        SecurityFlag.VIRTUAL_CAMERA to 30,
        SecurityFlag.VIDEO_INJECTION_SUSPECTED to 30,
        SecurityFlag.DEVICE_INTEGRITY_FAILED to 40,
        SecurityFlag.USER_CA_INSTALLED to 20,
        SecurityFlag.SENSOR_HARDWARE_MISSING to 20,
        SecurityFlag.CAMERA_METADATA_SUSPICIOUS to 20,
        SecurityFlag.SCREEN_CAPTURED to 20,
        SecurityFlag.DEVICE_EMULATOR to 25,
        SecurityFlag.BOOTLOADER_UNLOCKED to 25,
        SecurityFlag.SENSOR_STATIC_VALUES to 25,
        SecurityFlag.DEVELOPMENT_BUILD to 15,
        SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE to 15,
        SecurityFlag.PROXY_DETECTED to 15,
        SecurityFlag.OVERLAY_DETECTED to 15,
        SecurityFlag.USB_DEBUGGING_ENABLED to 10,
        SecurityFlag.VPN_ACTIVE to 10,
        SecurityFlag.ACCESSIBILITY_ACTIVE to 10
    )

    fun applyToReport(report: SecurityReport) {
        val policy = SecurityPolicy(
            blockLevel = blockLevel,
            ignoredFlags = ignoredFlags.filterValues { it }.keys.toSet(),
            customWeights = customWeights.toMap()
        )
        isBlocked = report.isBlocked(policy)
    }
}
