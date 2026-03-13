import Foundation
import Security
import CommonCrypto

/// Computes the SHA-256 hash of the DER-encoded SubjectPublicKeyInfo of a SecKey.
/// Returns nil if extraction fails.
private func sha256PublicKeyHash(for trust: SecTrust) -> String? {
    guard let certificate = SecTrustGetCertificateAtIndex(trust, 0) else { return nil }

    // Extract DER-encoded subject public key info
    var error: Unmanaged<CFError>?
    guard let publicKey = SecCertificateCopyKey(certificate),
          let publicKeyData = SecKeyCopyExternalRepresentation(publicKey, &error) as Data? else {
        return nil
    }

    // Compute SHA-256 of the raw public key bytes
    var digest = [UInt8](repeating: 0, count: Int(CC_SHA256_DIGEST_LENGTH))
    publicKeyData.withUnsafeBytes { ptr in
        _ = CC_SHA256(ptr.baseAddress, CC_LONG(publicKeyData.count), &digest)
    }

    return Data(digest).base64EncodedString()
}

/// URLSession delegate that enforces certificate pinning against SHA-256 public key hashes.
internal final class PinningDelegate: NSObject, URLSessionDelegate {
    internal let pinnedHashes: Set<String>

    init(pinnedHashes: [String]) {
        self.pinnedHashes = Set(pinnedHashes)
    }

    func urlSession(
        _ session: URLSession,
        didReceive challenge: URLAuthenticationChallenge,
        completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        guard challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
              let serverTrust = challenge.protectionSpace.serverTrust else {
            completionHandler(.cancelAuthenticationChallenge, nil)
            return
        }

        guard let hash = sha256PublicKeyHash(for: serverTrust),
              pinnedHashes.contains(hash) else {
            completionHandler(.cancelAuthenticationChallenge, nil)
            return
        }

        completionHandler(.useCredential, URLCredential(trust: serverTrust))
    }
}

/// Certificate pinning helper. Separated from SecurityEvaluating —
/// URLSession construction is infrastructure, not evaluation.
public final class NetworkSecurityHelper {
    private let config: SecurityConfig

    public init(config: SecurityConfig) {
        self.config = config
    }

    /// Build a URLSession with certificate pinning using SHA-256 public key hashes
    /// from SecurityConfig.pinnedCertificateSHA256.
    ///
    /// Each entry must be the SHA-256 base64 hash of the DER-encoded SubjectPublicKeyInfo.
    /// Supply at least 2 hashes (leaf + backup) to allow certificate rotation.
    public func createPinnedURLSession() -> URLSession {
        if config.pinnedCertificateSHA256.isEmpty {
            return URLSession(configuration: .default)
        }

        let delegate = PinningDelegate(pinnedHashes: config.pinnedCertificateSHA256)
        return URLSession(
            configuration: .default,
            delegate: delegate,
            delegateQueue: nil
        )
    }
}
