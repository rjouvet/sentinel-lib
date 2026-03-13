import Foundation
import Security
import SentinelObjC

/// Internal module that detects device integrity violations (jailbreak, simulator,
/// tamper, hooking frameworks, debugger).
internal final class DeviceIntegrityModule: SecurityModule {

    let moduleId = "device_integrity"
    private let config: SecurityConfig

    init(config: SecurityConfig) {
        self.config = config
    }

    var isEnabled: Bool {
        config.enableJailbreakCheck || config.enableSimulatorCheck || config.enableTamperCheck
    }

    func check() async -> Set<SecurityFlag> {
        var flags: Set<SecurityFlag> = []

        if config.enableJailbreakCheck {
            let result = sec_check_jailbreak()
            if result != 0 { flags.insert(.deviceJailbroken) }
        }

        if config.enableSimulatorCheck {
            let result = sec_check_simulator()
            if result != 0 { flags.insert(.deviceSimulator) }
        }

        // Frida detection has no separate config toggle — runs whenever the module is enabled
        let fridaResult = sec_check_frida()
        if fridaResult != 0 { flags.insert(.fridaDetected) }

        // Substrate/libhooker/TweakInject detection — separate dyld scan signal (S-012)
        let substrateResult = sec_check_substrate()
        if substrateResult != 0 { flags.insert(.substrateDetected) }

        let debuggerResult = sec_check_debugger()
        if debuggerResult != 0 { flags.insert(.debuggerAttached) }

        if !isCodeSignatureValid() { flags.insert(.appTampered) }

        return flags
    }

    private func isCodeSignatureValid() -> Bool {
        #if targetEnvironment(simulator)
        // Code signing validation is not meaningful in the simulator
        return true
        #else
        var staticCode: SecStaticCode?
        guard let bundleURL = Bundle.main.bundleURL as CFURL? else { return true }

        guard SecStaticCodeCreateWithPath(bundleURL, SecCSFlags(), &staticCode) == errSecSuccess,
              let code = staticCode else {
            return true // Cannot create code object — assume valid (non-jailbroken device enforces this)
        }

        let bundleId = Bundle.main.bundleIdentifier ?? ""
        let requirementString = "anchor apple generic and identifier \"\(bundleId)\"" as CFString
        var requirement: SecRequirement?
        guard SecRequirementCreateWithString(requirementString, SecCSFlags(), &requirement) == errSecSuccess,
              let req = requirement else {
            return true
        }

        let status = SecStaticCodeCheckValidity(code, SecCSFlags(), req)
        return status == errSecSuccess
        #endif
    }
}
