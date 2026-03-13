import AVFoundation
import CoreMedia
import CoreML
import CoreMotion
import CoreVideo
import Foundation
import SentinelObjC
import Vision

public final class SecurityEvaluator: SecurityEvaluating {
    private let config: SecurityConfig
    private let policy: SecurityPolicy

    // MARK: - Capture window state (S-030)

    private enum CaptureState { case idle, capturing }
    private var captureState: CaptureState = .idle   // protected by sampleLock
    internal var captureSamples: [(x: Double, y: Double, z: Double)] = []  // protected by sampleLock (internal for tests)
    // S-031: face centroid buffer for video injection correlation (protected by sampleLock)
    internal var faceCentroids: [(cx: Double, cy: Double)] = []
    private var livenessEngine: LivenessInferenceEngine?
    private let sampleLock = NSLock()
    private lazy var captureMotionManager = CMMotionManager()  // single instance, reused
    private var autoStopWorkItem: DispatchWorkItem?   // protected by sampleLock

    public init(
        config: SecurityConfig = SecurityConfig(),
        policy: SecurityPolicy = SecurityPolicy()
    ) {
        self.config = config
        self.policy = policy
        // Prevent debugger attachment after evaluator is instantiated
        #if !DEBUG
        // PT_DENY_ATTACH prevents debugger attachment after this point.
        // Only active in release builds — development builds skip this to allow debugging.
        sec_deny_attach()
        #endif
    }

    public func evaluate() async -> SecurityReport {
        let attestModule: PlatformAttestationModule? = config.enableAttestation
            ? PlatformAttestationModule(config: config) : nil

        var modules: [any SecurityModule] = buildModuleList()
        if let attestModule = attestModule {
            modules.append(attestModule)
        }

        let aggregator = SignalAggregator(modules: modules)
        let rawFlags = await aggregator.aggregate()
        let token = attestModule?.lastToken
        return PolicyEvaluator.evaluate(rawFlags: rawFlags, policy: policy, attestationToken: token)
    }

    public func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag> {
        return CameraIntegrityModule(config: config).evaluateSingle(device)
    }

    // MARK: - Capture window (S-030)

    public func startCaptureWindow() {
        // Cancel any pending auto-stop
        sampleLock.lock()
        let prevWorkItem = autoStopWorkItem
        autoStopWorkItem = nil
        captureSamples.removeAll()
        faceCentroids.removeAll()
        captureState = .capturing
        sampleLock.unlock()
        prevWorkItem?.cancel()

        // Stop any in-flight gyro updates before starting fresh
        captureMotionManager.stopGyroUpdates()

        guard captureMotionManager.isGyroAvailable else { return }
        captureMotionManager.gyroUpdateInterval = 0.02
        let opQueue = OperationQueue()
        opQueue.maxConcurrentOperationCount = 1
        captureMotionManager.startGyroUpdates(to: opQueue) { [weak self] data, _ in
            guard let self = self, let data = data else { return }
            self.sampleLock.lock()
            if self.captureState == .capturing {
                self.captureSamples.append((x: data.rotationRate.x, y: data.rotationRate.y, z: data.rotationRate.z))
            }
            self.sampleLock.unlock()
        }

        let workItem = DispatchWorkItem { [weak self] in self?.internalStopCapture() }
        sampleLock.lock()
        autoStopWorkItem = workItem
        sampleLock.unlock()
        DispatchQueue.main.asyncAfter(deadline: .now() + 30, execute: workItem)
    }

    public func submitFrame(_ pixelBuffer: CVPixelBuffer) {
        // Check state under lock before doing any work
        sampleLock.lock()
        let isCapturing = captureState == .capturing
        sampleLock.unlock()
        guard isCapturing else { return }

        // Run face detection synchronously on the calling thread
        // (host SDK is expected to call this from a background camera thread)
        let request = VNDetectFaceRectanglesRequest()
        let handler = VNImageRequestHandler(cvPixelBuffer: pixelBuffer, options: [:])
        guard (try? handler.perform([request])) != nil,
              let observations = request.results,
              !observations.isEmpty else { return }

        // Use the first (largest confidence) face
        // VNFaceObservation.boundingBox is already normalized (0.0–1.0)
        let face = observations[0]
        let cx = Double(face.boundingBox.midX)
        let cy = Double(face.boundingBox.midY)

        sampleLock.lock()
        // Re-check state: if stopCaptureWindow() ran while Vision was executing,
        // the centroid is intentionally discarded — it belongs to a closed window.
        if captureState == .capturing {
            faceCentroids.append((cx: cx, cy: cy))
        }
        sampleLock.unlock()
    }

    public func stopCaptureWindow() -> Set<SecurityFlag> {
        #if DEBUG
        sampleLock.lock()
        let state = captureState
        sampleLock.unlock()
        precondition(state == .capturing, "stopCaptureWindow() called without prior startCaptureWindow()")
        #endif

        internalStopCapture()

        sampleLock.lock()
        let samples = captureSamples
        let centroids = faceCentroids
        sampleLock.unlock()

        return evaluateCaptureBuffer(gyroSamples: samples, faceCentroids: centroids)
    }

    /// Evaluates gyro samples and face centroids to detect stationary device and video injection.
    /// Exposed as internal for direct unit testing without sensor hardware or Vision framework.
    internal func evaluateCaptureBuffer(
        gyroSamples: [(x: Double, y: Double, z: Double)],
        faceCentroids: [(cx: Double, cy: Double)] = []
    ) -> Set<SecurityFlag> {
        var flags = Set<SecurityFlag>()

        // S-030: stationary device detection
        if gyroSamples.count >= 30 {
            let totalGyroVariance = variance(gyroSamples.map(\.x))
                + variance(gyroSamples.map(\.y))
                + variance(gyroSamples.map(\.z))
            if totalGyroVariance < 1e-8 {
                flags.insert(.deviceStationaryDuringCapture)
            }
        }

        // S-031: video injection correlation
        // Moving face (high centroid variance) on stationary device (near-zero gyro variance)
        if faceCentroids.count >= 10 && gyroSamples.count >= 30 {
            let faceVariance = variance(faceCentroids.map(\.cx)) + variance(faceCentroids.map(\.cy))
            let sensorVariance = variance(gyroSamples.map(\.x))
                + variance(gyroSamples.map(\.y))
                + variance(gyroSamples.map(\.z))
            if faceVariance > 1e-3 && sensorVariance < 1e-8 {
                flags.insert(.videoInjectionSuspected)
            }
        }

        return flags
    }

    private func internalStopCapture() {
        sampleLock.lock()
        guard captureState == .capturing else {
            sampleLock.unlock()
            return
        }
        captureState = .idle
        let workItem = autoStopWorkItem
        autoStopWorkItem = nil
        sampleLock.unlock()

        workItem?.cancel()
        captureMotionManager.stopGyroUpdates()
    }

    /// Computes the population variance of a sequence of values.
    /// Returns `Double.greatestFiniteMagnitude` when fewer than two values are provided.
    internal func variance(_ values: [Double]) -> Double {
        guard values.count >= 2 else { return .greatestFiniteMagnitude }
        let mean = values.reduce(0, +) / Double(values.count)
        return values.reduce(0.0) { $0 + ($1 - mean) * ($1 - mean) } / Double(values.count)
    }

    // MARK: - Module list

    /// Builds the list of enabled security modules for this evaluation.
    /// Each module implementation checks `SecurityConfig` via its `isEnabled` property.
    /// Modules are added story by story (S-007 onwards).
    private func buildModuleList() -> [any SecurityModule] {
        return [
            DeviceIntegrityModule(config: config),
            CameraIntegrityModule(config: config),
            ScreenIntegrityModule(config: config),
            NetworkIntegrityModule(config: config),
            SensorIntegrityModule(config: config),
            LivenessModule(config: config)
        ]
    }

    // MARK: - Liveness (S-042 / S-043)

    /// Run an active liveness challenge against an AsyncStream of camera frames.
    /// Returns .timeout immediately if enableLiveness is false.
    public func startLivenessChallenge(frameStream: AsyncStream<CMSampleBuffer>) async -> ChallengeResult {
        guard config.enableLiveness else { return .timeout }
        return await LivenessChallenge().execute(frameStream: frameStream)
    }

    /// Evaluate liveness for a single CVPixelBuffer frame.
    /// Returns .livenessCheckFailed if score < 0.5 or no face detected.
    /// Returns empty if enableLiveness is false or livenessModelPath is nil.
    public func evaluateLiveness(_ pixelBuffer: CVPixelBuffer) async -> Set<SecurityFlag> {
        guard config.enableLiveness, let modelPath = config.livenessModelPath else { return [] }
        let modelURL = URL(fileURLWithPath: modelPath)
        let preprocessor = FaceCropPreprocessor()
        guard let cropped = preprocessor.detectAndCrop(pixelBuffer) else {
            return [.livenessCheckFailed]
        }
        if livenessEngine == nil {
            livenessEngine = try? LivenessInferenceEngine(modelURL: modelURL)
        }
        guard let engine = livenessEngine else {
            return [.livenessCheckFailed]
        }
        let score = await engine.runInference(pixelBuffer: cropped)
        return score < 0.5 ? [.livenessCheckFailed] : []
    }
}
