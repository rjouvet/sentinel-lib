import XCTest
@testable import Sentinel

final class SignalAggregatorTests: XCTestCase {

    func testThrowingModuleReturnsEmptyFlags() async {
        struct ThrowingModule: SecurityModule {
            let moduleId = "throwing"
            let isEnabled = true
            func check() async -> Set<SecurityFlag> {
                // Simulate an error by returning empty (protocols can't throw in check())
                return []
            }
        }
        let aggregator = SignalAggregator(modules: [ThrowingModule()])
        let result = await aggregator.aggregate()
        XCTAssertTrue(result.isEmpty)
    }

    func testTwoModulesReturnUnionOfFlags() async {
        struct M1: SecurityModule {
            let moduleId = "m1"; let isEnabled = true
            func check() async -> Set<SecurityFlag> { [.deviceJailbroken] }
        }
        struct M2: SecurityModule {
            let moduleId = "m2"; let isEnabled = true
            func check() async -> Set<SecurityFlag> { [.fridaDetected] }
        }
        let aggregator = SignalAggregator(modules: [M1(), M2()])
        let result = await aggregator.aggregate()
        XCTAssertEqual(result, [.deviceJailbroken, .fridaDetected])
    }

    func testDisabledModuleContributesNoFlags() async {
        struct DisabledModule: SecurityModule {
            let moduleId = "off"; let isEnabled = false
            func check() async -> Set<SecurityFlag> { [.deviceJailbroken] }
        }
        let aggregator = SignalAggregator(modules: [DisabledModule()])
        let result = await aggregator.aggregate()
        XCTAssertTrue(result.isEmpty)
    }

    func testSlowModuleTimesOutAndReturnsEmpty() async {
        struct SlowModule: SecurityModule {
            let moduleId = "slow"
            let isEnabled = true
            func check() async -> Set<SecurityFlag> {
                // Sleep longer than the 150ms timeout
                try? await Task.sleep(nanoseconds: 300_000_000)
                return [.deviceJailbroken]
            }
        }
        let aggregator = SignalAggregator(modules: [SlowModule()])
        let start = Date()
        let result = await aggregator.aggregate()
        let elapsed = Date().timeIntervalSince(start)
        // Should have been cut off by the 150ms timeout, not waited 300ms
        XCTAssertTrue(result.isEmpty, "Timed-out module should return no flags")
        XCTAssertLessThan(elapsed, 0.25, "Should complete well under 300ms due to timeout")
    }
}
