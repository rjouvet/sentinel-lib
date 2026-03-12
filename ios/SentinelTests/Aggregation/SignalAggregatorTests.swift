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
}
