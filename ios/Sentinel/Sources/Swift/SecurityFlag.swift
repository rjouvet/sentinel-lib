/// Enum representing a single detected threat signal.
public enum SecurityFlag: String, CaseIterable, Hashable {
    case deviceJailbroken, deviceSimulator, appTampered
    case fridaDetected, substrateDetected, debuggerAttached
    case xposedDetected
    case virtualCamera, cameraMetadataSuspicious
    case proxyDetected, vpnActive, userCaInstalled
    case screenCaptured, overlayDetected, accessibilityActive
    case usbDebuggingEnabled, developmentBuild, bootloaderUnlocked
    case sensorHardwareMissing, sensorStaticValues, deviceStationaryDuringCapture
    case videoInjectionSuspected, deviceIntegrityFailed, livenessCheckFailed
}
