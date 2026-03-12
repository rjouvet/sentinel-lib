package io.idnow.sentinel

/**
 * Public contract for the security evaluator.
 * Host SDK code types against this interface, not the concrete class,
 * enabling mock injection in tests.
 */
interface SecurityEvaluatorContract {
    /**
     * Run all enabled modules and return an aggregated [SecurityReport].
     * Suspends the caller; safe to call from any dispatcher.
     * Completes in < 300 ms (p95) for core checks.
     */
    suspend fun evaluate(): SecurityReport

    /** Evaluate a specific camera device before opening a capture session. */
    fun evaluateCamera(cameraId: String): Set<SecurityFlag>

    /**
     * Signal the start of a face capture window for sensor-motion analysis.
     * Must be called from the same thread as [stopCaptureWindow].
     * Calling this while a window is already open resets the sample buffer.
     */
    fun startCaptureWindow()

    /**
     * Signal the end of a capture window. Returns sensor-derived flags.
     * Must be called from the same thread as [startCaptureWindow].
     * @throws IllegalStateException in debug builds if called without a prior [startCaptureWindow].
     */
    fun stopCaptureWindow(): Set<SecurityFlag>
}
