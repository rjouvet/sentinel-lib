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

    /**
     * Submit a camera frame for face motion analysis during a capture window.
     * Must be called between [startCaptureWindow] and [stopCaptureWindow].
     * Frames submitted outside a capture window are silently ignored.
     *
     * @param bitmap The camera frame as a [android.graphics.Bitmap].
     */
    fun submitFrame(bitmap: android.graphics.Bitmap)

    /**
     * Release resources held by this evaluator (e.g. MLKit face detector).
     * Call this when the evaluator will no longer be used, typically in
     * Activity.onDestroy() or ViewModel.onCleared().
     */
    fun release()

    /**
     * Evaluate liveness for a single frame.
     * Crops the largest face, runs TFLite inference, and returns flags.
     * Returns [SecurityFlag.LIVENESS_CHECK_FAILED] if score < 0.5 or no face detected.
     * Returns empty set if [SecurityConfig.enableLiveness] is false or [SecurityConfig.livenessModelPath] is null.
     */
    suspend fun evaluateLiveness(bitmap: android.graphics.Bitmap): Set<SecurityFlag>

    /**
     * Run an active liveness challenge.
     * Phase 4 addition — requires enableLiveness = true.
     * @param frameProvider called repeatedly to get frames
     * @return ChallengeResult (Success/Failure/Timeout)
     */
    suspend fun startLivenessChallenge(
        frameProvider: suspend () -> android.graphics.Bitmap?
    ): io.idnow.sentinel.liveness.ChallengeResult
}
