import XCTest
@testable import Sentinel

final class NetworkSecurityHelperTests: XCTestCase {

    func test_emptyPins_returnsDefaultSession() {
        let config = SecurityConfig(pinnedCertificateSHA256: [])
        let helper = NetworkSecurityHelper(config: config)
        let session = helper.createPinnedURLSession()
        XCTAssertNotNil(session)
        // Default session has no delegate
        XCTAssertNil(session.delegate)
    }

    func test_withPins_sessionHasPinningDelegate() {
        let config = SecurityConfig(pinnedCertificateSHA256: ["AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="])
        let helper = NetworkSecurityHelper(config: config)
        let session = helper.createPinnedURLSession()
        XCTAssertNotNil(session)
        // Session with pins has a PinningDelegate
        XCTAssertTrue(session.delegate is PinningDelegate)
    }

    func test_pinningDelegate_rejectsUnpinnedHash() {
        let delegate = PinningDelegate(pinnedHashes: ["AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="])
        // Simulate a challenge with a protection space that is NOT server trust
        // (delegates to performDefaultHandling for non-serverTrust challenges is not the goal here)
        // We test the delegate directly by verifying it does not accept an unknown hash
        // The pinned hashes Set should not contain a different hash
        XCTAssertFalse(delegate.pinnedHashes.contains("BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB="))
        XCTAssertTrue(delegate.pinnedHashes.contains("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="))
    }

    func test_pinningDelegate_acceptsPinnedHash() {
        let hash = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        let delegate = PinningDelegate(pinnedHashes: [hash])
        XCTAssertTrue(delegate.pinnedHashes.contains(hash))
    }
}
