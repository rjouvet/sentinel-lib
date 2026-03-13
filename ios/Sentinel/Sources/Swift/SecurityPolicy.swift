import Foundation

/// Fully immutable runtime policy.
/// All properties are `let` — SecurityPolicy is immutable after construction.
public struct SecurityPolicy {
    public let blockLevel: RiskLevel
    public let ignoredFlags: Set<SecurityFlag>
    public let customWeights: [SecurityFlag: Int]

    public init(
        blockLevel: RiskLevel = .high,
        ignoredFlags: Set<SecurityFlag> = [],
        customWeights: [SecurityFlag: Int] = [:]
    ) {
        self.blockLevel = blockLevel
        self.ignoredFlags = ignoredFlags
        self.customWeights = customWeights
    }
}
