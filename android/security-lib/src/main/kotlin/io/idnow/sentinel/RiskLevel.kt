package io.idnow.sentinel

/**
 * Risk levels in ascending severity order.
 *
 * **Ordinal stability contract**: LOW(0) < MEDIUM(1) < HIGH(2) < CRITICAL(3).
 * The [>=] comparison in [SecurityReport.isBlocked] relies on this ordering.
 * Reordering these values is a breaking change requiring a MAJOR version bump.
 */
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }
