import XCTest
import CoreMedia
@testable import Sentinel

final class LivenessChallengeTests: XCTestCase {

    func test_randomChallenges_returns_two_challenges() {
        let challenges = LivenessChallenge.randomChallenges()
        XCTAssertEqual(challenges.count, 2)
    }

    func test_randomChallenges_no_duplicates_in_one_session() {
        let challenges = LivenessChallenge.randomChallenges()
        XCTAssertEqual(Set(challenges).count, 2, "Challenges must be unique within a session")
    }

    func test_randomChallenges_varies_over_many_calls() {
        let results = (0..<50).map { _ in LivenessChallenge.randomChallenges() }
        let unique = Set(results.map { $0.map { "\($0)" }.joined(separator: ",") })
        XCTAssertGreaterThan(unique.count, 1, "Expected varied challenge sequences over 50 runs")
    }

    func test_execute_with_empty_challenge_list_returns_success() async {
        let challenge = LivenessChallenge()
        let stream = AsyncStream<CMSampleBuffer> { _ in }  // never emits
        let result = await challenge.execute(frameStream: stream, challengeTypes: [])
        // Empty challenge list — guard returns .success immediately
        if case .success = result { } else {
            XCTFail("Expected success for empty challenge list, got \(result)")
        }
    }

    func test_startLivenessChallenge_returns_timeout_when_disabled() async {
        let config = SecurityConfig(enableLiveness: false)
        let evaluator = SecurityEvaluator(config: config)
        let stream = AsyncStream<CMSampleBuffer> { _ in }
        let result = await evaluator.startLivenessChallenge(frameStream: stream)
        if case .timeout = result { } else {
            XCTFail("Expected timeout when liveness disabled")
        }
    }
}
