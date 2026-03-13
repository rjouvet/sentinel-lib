import XCTest
@testable import Sentinel

// MARK: - Test double

private struct MockProxyBridge: ProxySettingsBridging {
    var proxyEnabled: Bool
    func isProxyConfigured() -> Bool { proxyEnabled }
}

private struct MockVPNBridge: VPNDetectionBridging {
    var vpnActive: Bool
    func isVpnActive() -> Bool { vpnActive }
}

// MARK: - Tests

final class NetworkIntegrityModuleTests: XCTestCase {

    func test_proxyEnabled_returnsFlag() async {
        let bridge = MockProxyBridge(proxyEnabled: true)
        let module = NetworkIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.proxyDetected))
    }

    func test_noProxy_returnsNoFlag() async {
        let bridge = MockProxyBridge(proxyEnabled: false)
        let module = NetworkIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.proxyDetected))
    }

    func test_isEnabled_whenNetworkCheckTrue() {
        let config = SecurityConfig(enableNetworkCheck: true)
        let module = NetworkIntegrityModule(config: config)
        XCTAssertTrue(module.isEnabled)
    }

    func test_isEnabled_false_whenNetworkCheckFalse() {
        let config = SecurityConfig(enableNetworkCheck: false)
        let module = NetworkIntegrityModule(config: config)
        XCTAssertFalse(module.isEnabled)
    }

    // MARK: - VPN tests (S-021)

    func test_vpnActive_returnsFlag() async {
        let mockVpn = MockVPNBridge(vpnActive: true)
        let module = NetworkIntegrityModule(config: SecurityConfig(), vpnBridge: mockVpn)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.vpnActive))
    }

    func test_noVpn_returnsNoFlag() async {
        let mockVpn = MockVPNBridge(vpnActive: false)
        let module = NetworkIntegrityModule(config: SecurityConfig(), vpnBridge: mockVpn)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.vpnActive))
    }

    func test_proxyAndVpnBothActive_returnsBothFlags() async {
        let mockProxy = MockProxyBridge(proxyEnabled: true)
        let mockVpn = MockVPNBridge(vpnActive: true)
        let module = NetworkIntegrityModule(config: SecurityConfig(), bridge: mockProxy, vpnBridge: mockVpn)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.proxyDetected))
        XCTAssertTrue(flags.contains(.vpnActive))
    }
}
