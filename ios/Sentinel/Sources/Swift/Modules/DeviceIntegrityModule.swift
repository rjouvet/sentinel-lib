import Foundation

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

        // Tamper (S-015) added in later stories

        return flags
    }
}
