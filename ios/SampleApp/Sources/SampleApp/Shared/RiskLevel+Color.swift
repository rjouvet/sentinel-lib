import SwiftUI
import Sentinel

extension RiskLevel {
    /// Semantic display color for risk level badges.
    var color: Color {
        switch self {
        case .low:      return Color(.systemGreen)
        case .medium:   return Color(.systemOrange)
        case .high:     return Color(.systemRed)
        case .critical: return Color(red: 0.72, green: 0.0, blue: 0.0)
        }
    }
}

extension SecurityFlag {
    /// One-line plain-English description shown in the Report screen.
    var description: String {
        switch self {
        case .deviceJailbroken:              return "Device jailbreak detected"
        case .deviceSimulator:               return "Running in an iOS Simulator"
        case .appTampered:                   return "Code signature invalid — binary tampered"
        case .fridaDetected:                 return "Frida instrumentation framework active"
        case .substrateDetected:             return "Cydia Substrate / libhooker detected"
        case .debuggerAttached:              return "Debugger attached to process"
        case .virtualCamera:                 return "Virtual/software camera detected"
        case .cameraMetadataSuspicious:      return "Frame timestamp anomaly in camera feed"
        case .proxyDetected:                 return "HTTP proxy configured on device"
        case .vpnActive:                     return "VPN connection active"
        case .userCaInstalled:               return "User-installed certificate authority present"
        case .screenCaptured:                return "Screen recording or cast active"
        case .overlayDetected:               return "Screen overlay detected"
        case .accessibilityActive:           return "Accessibility service with screen access enabled"
        case .sensorHardwareMissing:         return "Gyroscope or accelerometer absent"
        case .sensorStaticValues:            return "Sensor reports constant values (emulated)"
        case .deviceStationaryDuringCapture: return "Device did not move during face capture"
        case .xposedDetected:                return "Xposed framework detected"
        case .videoInjectionSuspected:       return "Face movement with stationary device — injection suspected"
        case .deviceIntegrityFailed:         return "App Attest: device integrity not met"
        case .livenessCheckFailed:           return "Passive liveness score below threshold"
        case .usbDebuggingEnabled:           return "USB debugging is enabled"
        case .developmentBuild:              return "Running a development / debug build"
        case .bootloaderUnlocked:            return "Bootloader is unlocked"
        @unknown default:                    return rawValue.replacingOccurrences(of: "_", with: " ").lowercased()
        }
    }
}
