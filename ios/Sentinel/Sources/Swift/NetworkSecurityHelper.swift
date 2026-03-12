import Foundation

/// Certificate pinning helper. Separated from SecurityEvaluating —
/// URLSession construction is infrastructure, not evaluation.
public final class NetworkSecurityHelper {
    private let config: SecurityConfig

    public init(config: SecurityConfig) {
        self.config = config
    }

    /// Build a URLSession with certificate pinning backed by native pin storage.
    /// Real pinning implemented in S-023.
    public func createPinnedURLSession() -> URLSession {
        // Stub — real pinning wired in S-023
        return URLSession(configuration: .default)
    }
}
