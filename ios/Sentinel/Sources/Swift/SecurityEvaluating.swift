import AVFoundation
import CoreMedia
import Foundation

/// Contract protocol for the security evaluator.
/// Host SDK code and tests type against this protocol, not the concrete class,
/// enabling mock injection in tests.
public protocol SecurityEvaluating {
    /// Run all enabled modules and return an aggregated SecurityReport.
    /// Safe to call from any actor. Completes in < 300 ms (p95) for core checks.
    func evaluate() async -> SecurityReport

    /// Evaluate a specific camera device before opening a capture session.
    func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag>

    /// Signal the start of a face capture window for sensor-motion analysis.
    /// Must be called from the same thread/actor as stopCaptureWindow().
    /// Calling while a window is already open resets the sample buffer.
    func startCaptureWindow()

    /// Signal the end of a capture window. Returns sensor-derived flags.
    /// Must be called from the same thread/actor as startCaptureWindow().
    func stopCaptureWindow() -> Set<SecurityFlag>

    /// Submit a camera frame for face motion analysis during a capture window.
    /// Must be called between startCaptureWindow() and stopCaptureWindow().
    /// Frames submitted outside a capture window are silently ignored.
    /// - Parameter pixelBuffer: The camera frame as a CVPixelBuffer from AVCaptureVideoDataOutput.
    func submitFrame(_ pixelBuffer: CVPixelBuffer)

    /// Evaluate liveness for a single CVPixelBuffer frame.
    /// Returns .livenessCheckFailed if score < 0.5 or no face detected.
    /// Returns empty if enableLiveness is false or livenessModelPath is nil.
    func evaluateLiveness(_ pixelBuffer: CVPixelBuffer) async -> Set<SecurityFlag>

    /// Run an active liveness challenge against an AsyncStream of camera frames.
    /// Returns .timeout immediately if enableLiveness is false.
    func startLivenessChallenge(frameStream: AsyncStream<CMSampleBuffer>) async -> ChallengeResult
}
