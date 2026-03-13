import Foundation

/// Immutable result of one SecurityEvaluating.evaluate() call.
///
/// `timestamp` is injected by PolicyEvaluator — not defaulted in the initialiser.
/// This keeps SecurityReport deterministic under test.
public struct SecurityReport {
    public let level: RiskLevel
    public let score: Int
    public let flags: Set<SecurityFlag>
    public let attestationToken: Data?
    /// Injected by PolicyEvaluator; use Date() at call site.
    public let timestamp: Date

    public init(
        level: RiskLevel,
        score: Int,
        flags: Set<SecurityFlag>,
        attestationToken: Data? = nil,
        timestamp: Date
    ) {
        self.level = level
        self.score = score
        self.flags = flags
        self.attestationToken = attestationToken
        self.timestamp = timestamp
    }

    /// Returns true if this report's risk level meets or exceeds policy.blockLevel.
    public func isBlocked(by policy: SecurityPolicy) -> Bool {
        return level >= policy.blockLevel
    }
}
