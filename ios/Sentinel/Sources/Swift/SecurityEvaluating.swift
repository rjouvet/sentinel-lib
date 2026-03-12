import AVFoundation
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
}
