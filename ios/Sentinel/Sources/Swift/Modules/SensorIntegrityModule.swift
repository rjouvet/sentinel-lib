import CoreMotion
import Foundation

// MARK: - Motion bridge (for testability)

internal protocol MotionBridging {
    var isGyroAvailable: Bool { get }
    var isAccelerometerAvailable: Bool { get }
    func collectGyroSamples(count: Int, intervalSeconds: Double) async -> [Double]
}

internal struct LiveMotionBridge: MotionBridging {
    var isGyroAvailable: Bool { CMMotionManager().isGyroAvailable }
    var isAccelerometerAvailable: Bool { CMMotionManager().isAccelerometerAvailable }

    func collectGyroSamples(count: Int, intervalSeconds: Double) async -> [Double] {
        let manager = CMMotionManager()
        guard manager.isGyroAvailable else { return [] }

        var samples: [Double] = []
        manager.gyroUpdateInterval = intervalSeconds

        return await withCheckedContinuation { continuation in
            let queue = OperationQueue()
            queue.maxConcurrentOperationCount = 1
            manager.startGyroUpdates(to: queue) { data, _ in
                guard let data = data else { return }
                samples.append(data.rotationRate.x)
                if samples.count >= count {
                    manager.stopGyroUpdates()
                    continuation.resume(returning: samples)
                }
            }
            // Timeout: if we don't collect enough samples within 2 seconds, return what we have
            DispatchQueue.global().asyncAfter(deadline: .now() + 2.0) {
                if samples.count < count {
                    manager.stopGyroUpdates()
                    continuation.resume(returning: samples)
                }
            }
        }
    }
}

// MARK: - Module

internal struct SensorIntegrityModule: SecurityModule {
    let moduleId = "sensor_integrity"
    let config: SecurityConfig
    private let bridge: MotionBridging

    init(config: SecurityConfig, bridge: MotionBridging = LiveMotionBridge()) {
        self.config = config
        self.bridge = bridge
    }

    var isEnabled: Bool { config.enableSensorCheck }

    func check() async -> Set<SecurityFlag> {
        var flags = Set<SecurityFlag>()

        // S-028: Hardware presence
        let hasGyro = bridge.isGyroAvailable
        let hasAccel = bridge.isAccelerometerAvailable
        if !hasGyro || !hasAccel {
            flags.insert(.sensorHardwareMissing)
        }

        // S-029: Static value detection — only if gyro present
        if hasGyro {
            let samples = await bridge.collectGyroSamples(count: 20, intervalSeconds: 0.05)
            if samples.count >= 20 && isStaticVariance(samples) {
                flags.insert(.sensorStaticValues)
            }
        }

        return flags
    }

    /// Returns true if variance of samples is below the static threshold (1e-9).
    internal func isStaticVariance(_ values: [Double]) -> Bool {
        guard values.count >= 2 else { return false }
        let mean = values.reduce(0, +) / Double(values.count)
        let variance = values.reduce(0.0) { $0 + ($1 - mean) * ($1 - mean) } / Double(values.count)
        return variance < 1e-9
    }
}
