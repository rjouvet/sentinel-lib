import Foundation

internal enum PolicyEvaluator {

    static func evaluate(
        rawFlags: Set<SecurityFlag>,
        policy: SecurityPolicy,
        attestationToken: Data? = nil
    ) -> SecurityReport {
        // Remove ignored flags before scoring
        let activeFlags = rawFlags.subtracting(policy.ignoredFlags)
        let (score, level) = ScoreEngine.compute(activeFlags: activeFlags, policy: policy)

        return SecurityReport(
            level: level,
            score: score,
            flags: activeFlags,
            attestationToken: attestationToken,
            timestamp: Date()
        )
    }
}
