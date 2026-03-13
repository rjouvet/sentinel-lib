import XCTest
import SentinelObjC
@testable import Sentinel

// MARK: - Test double protocol for C bridge

/// Protocol wrapper that abstracts the C bridge calls for testing.
internal protocol DeviceBridging {
    func checkJailbreak() -> Int32
    func checkSimulator() -> Int32
    func checkFrida() -> Int32
    func checkSubstrate() -> Int32
    func checkDebugger() -> Int32
    func checkCodeSignature() -> Bool
}

/// Production implementation calling through to real C functions.
internal struct RealDeviceBridge: DeviceBridging {
    func checkJailbreak() -> Int32 { Int32(sec_check_jailbreak()) }
    func checkSimulator() -> Int32 { Int32(sec_check_simulator()) }
    func checkFrida() -> Int32 { Int32(sec_check_frida()) }
    func checkSubstrate() -> Int32 { Int32(sec_check_substrate()) }
    func checkDebugger() -> Int32 { Int32(sec_check_debugger()) }
    // Real Security framework validation is performed directly in DeviceIntegrityModule.isCodeSignatureValid().
    // This stub exists only to satisfy the protocol for completeness.
    func checkCodeSignature() -> Bool { true }
}

/// Test double — returns configurable values without calling native code.
internal struct MockDeviceBridge: DeviceBridging {
    var jailbreakResult: Int32 = 0
    var simulatorResult: Int32 = 0
    var fridaResult: Int32 = 0
    var substrateResult: Int32 = 0
    var debuggerResult: Int32 = 0
    var codeSignatureValid: Bool = true
    func checkJailbreak() -> Int32 { jailbreakResult }
    func checkSimulator() -> Int32 { simulatorResult }
    func checkFrida() -> Int32 { fridaResult }
    func checkSubstrate() -> Int32 { substrateResult }
    func checkDebugger() -> Int32 { debuggerResult }
    func checkCodeSignature() -> Bool { codeSignatureValid }
}

// MARK: - Testable variant of DeviceIntegrityModule

/// Variant of DeviceIntegrityModule that accepts an injected bridge for testing.
internal final class TestableDeviceIntegrityModule: SecurityModule {
    let moduleId = "device_integrity"
    private let config: SecurityConfig
    private let bridge: DeviceBridging

    init(config: SecurityConfig, bridge: DeviceBridging) {
        self.config = config
        self.bridge = bridge
    }

    var isEnabled: Bool {
        config.enableJailbreakCheck || config.enableSimulatorCheck || config.enableTamperCheck
    }

    func check() async -> Set<SecurityFlag> {
        var flags: Set<SecurityFlag> = []
        if config.enableJailbreakCheck && bridge.checkJailbreak() != 0 {
            flags.insert(.deviceJailbroken)
        }
        if config.enableSimulatorCheck && bridge.checkSimulator() != 0 {
            flags.insert(.deviceSimulator)
        }
        // Frida detection has no separate config toggle — runs whenever the module is enabled
        if bridge.checkFrida() != 0 {
            flags.insert(.fridaDetected)
        }
        if bridge.checkSubstrate() != 0 { flags.insert(.substrateDetected) }
        if bridge.checkDebugger() != 0 { flags.insert(.debuggerAttached) }
        if !bridge.checkCodeSignature() { flags.insert(.appTampered) }
        return flags
    }
}

// MARK: - Tests

final class DeviceIntegrityModuleTests: XCTestCase {

    func testNonZeroJailbreakResultReturnsFlag() async {
        let bridge = MockDeviceBridge(jailbreakResult: 1)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.deviceJailbroken))
    }

    func testZeroJailbreakResultReturnsNoFlag() async {
        let bridge = MockDeviceBridge(jailbreakResult: 0)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.deviceJailbroken))
    }

    func testModuleDisabledWhenAllChecksOff() {
        let config = SecurityConfig(
            enableJailbreakCheck: false,
            enableSimulatorCheck: false,
            enableTamperCheck: false
        )
        let module = TestableDeviceIntegrityModule(config: config, bridge: MockDeviceBridge())
        XCTAssertFalse(module.isEnabled)
    }

    func testModuleEnabledWhenAnyCheckIsOn() {
        let config = SecurityConfig(enableJailbreakCheck: true)
        let module = TestableDeviceIntegrityModule(config: config, bridge: MockDeviceBridge())
        XCTAssertTrue(module.isEnabled)
    }

    func testSimulatorFlagReturnedWhenSimulatorResultNonZero() async {
        let bridge = MockDeviceBridge(simulatorResult: 1)
        let module = TestableDeviceIntegrityModule(
            config: SecurityConfig(enableJailbreakCheck: false, enableSimulatorCheck: true),
            bridge: bridge
        )
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.deviceSimulator))
    }

    func testDisabledJailbreakCheckSkipsNativeCall() async {
        // With enableJailbreakCheck=false, even a positive bridge result should not set the flag
        let bridge = MockDeviceBridge(jailbreakResult: 15) // all bits set
        let module = TestableDeviceIntegrityModule(
            config: SecurityConfig(enableJailbreakCheck: false),
            bridge: bridge
        )
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.deviceJailbroken))
    }

    func testFridaDetectedWhenBridgeReturnsNonZero() async {
        let bridge = MockDeviceBridge(fridaResult: 1)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.fridaDetected))
        XCTAssertFalse(flags.contains(.substrateDetected), "Substrate flag must not fire when only frida bridge returns non-zero")
    }

    func testFridaNotDetectedOnCleanDevice() async {
        let bridge = MockDeviceBridge(fridaResult: 0)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.fridaDetected))
    }

    func testSubstrateDetectedWhenBridgeReturnsNonZero() async {
        let bridge = MockDeviceBridge(substrateResult: 1)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.substrateDetected))
        XCTAssertFalse(flags.contains(.fridaDetected), "Frida flag must not fire when only substrate bridge returns non-zero")
    }

    func testSubstrateNotDetectedOnCleanDevice() async {
        let bridge = MockDeviceBridge(substrateResult: 0)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.substrateDetected))
    }

    func testDebuggerAttachedWhenBridgeReturnsNonZero() async {
        let bridge = MockDeviceBridge(debuggerResult: 1)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.debuggerAttached))
        XCTAssertFalse(flags.contains(.fridaDetected))
        XCTAssertFalse(flags.contains(.substrateDetected))
    }

    func testDebuggerNotDetectedOnCleanDevice() async {
        let bridge = MockDeviceBridge(debuggerResult: 0)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.debuggerAttached))
    }

    func testAppTamperedWhenCodeSignatureInvalid() async {
        let bridge = MockDeviceBridge(codeSignatureValid: false)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.appTampered))
        XCTAssertFalse(flags.contains(.fridaDetected))
        XCTAssertFalse(flags.contains(.debuggerAttached))
    }

    func testNoTamperFlagWhenCodeSignatureValid() async {
        let bridge = MockDeviceBridge(codeSignatureValid: true)
        let module = TestableDeviceIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.appTampered))
    }
}
