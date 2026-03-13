package io.idnow.sentinel.aggregation

import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityPolicy

internal object ScoreEngine {

    /**
     * Default flag weights per architecture §6.3.
     * This table is a temporary location — will move to native layer per ADR-007.
     * The Kotlin table is used by PolicyEvaluator for customWeights override only
     * after the native score is computed.
     */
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

    /** Critical override flags — these always force CRITICAL regardless of score. */
    private val criticalOverrideFlags = setOf(SecurityFlag.APP_TAMPERED)

    /** HIGH override flags — these alone force level >= HIGH. */
    private val highOverrideFlags = setOf(
        SecurityFlag.FRIDA_DETECTED,
        SecurityFlag.DEVICE_INTEGRITY_FAILED
    )

    fun compute(activeFlags: Set<SecurityFlag>, policy: SecurityPolicy): Pair<Int, RiskLevel> {
        val effectiveWeights = defaultWeights.toMutableMap()
        policy.customWeights.forEach { (flag, weight) -> effectiveWeights[flag] = weight }

        val score = minOf(activeFlags.sumOf { effectiveWeights[it] ?: 0 }, 100)
        val level = levelFromScore(score, activeFlags)
        return Pair(score, level)
    }

    private fun levelFromScore(score: Int, activeFlags: Set<SecurityFlag>): RiskLevel {
        // Critical override: APP_TAMPERED always → CRITICAL
        if (activeFlags.any { it in criticalOverrideFlags }) return RiskLevel.CRITICAL

        val baseLevel = when {
            score >= 55 -> RiskLevel.CRITICAL
            score >= 30 -> RiskLevel.HIGH
            score >= 15 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        // HIGH override: FRIDA_DETECTED or DEVICE_INTEGRITY_FAILED alone → at least HIGH
        if (baseLevel < RiskLevel.HIGH && activeFlags.any { it in highOverrideFlags }) {
            return RiskLevel.HIGH
        }

        // HIGH override: VIRTUAL_CAMERA combined with any other flag → at least HIGH
        if (baseLevel < RiskLevel.HIGH &&
            SecurityFlag.VIRTUAL_CAMERA in activeFlags &&
            activeFlags.size > 1) {
            return RiskLevel.HIGH
        }

        return baseLevel
    }
}
