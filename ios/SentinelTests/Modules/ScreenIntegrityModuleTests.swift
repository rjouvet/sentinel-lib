import XCTest
@testable import Sentinel

// MARK: - Test double

private struct MockScreenBridge: ScreenStateBridging {
    var isCaptured: Bool
}

// MARK: - Tests

final class ScreenIntegrityModuleTests: XCTestCase {

    func test_screenCaptured_returnsFlag() async {
        let bridge = MockScreenBridge(isCaptured: true)
        let module = ScreenIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.screenCaptured))
    }

    func test_notCaptured_returnsNoFlag() async {
        let bridge = MockScreenBridge(isCaptured: false)
        let module = ScreenIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.screenCaptured))
    }

    func test_isEnabled_whenScreenCheckTrue() {
        let config = SecurityConfig(enableScreenCheck: true)
        let module = ScreenIntegrityModule(config: config)
        XCTAssertTrue(module.isEnabled)
    }

    func test_isEnabled_false_whenScreenCheckFalse() {
        let config = SecurityConfig(enableScreenCheck: false)
        let module = ScreenIntegrityModule(config: config)
        XCTAssertFalse(module.isEnabled)
    }
}
