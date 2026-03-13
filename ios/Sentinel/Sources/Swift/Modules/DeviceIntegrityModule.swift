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

        // Frida (S-010), Substrate (S-012), Debugger (S-013), Tamper (S-015)
        // added in later stories

        return flags
    }
}
