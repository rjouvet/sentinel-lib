import Foundation
import UIKit

/// UI hardening utilities. Separated from SecurityEvaluating —
/// UI hardening has no relation to evaluation logic.
public final class UISecurityHelper {
    private var captureObserver: NSObjectProtocol?

    public init() {}

    /// Observe UIScreen capture state changes.
    /// Must be called on the main actor.
    /// - Parameter onChange: Called with `true` when capture starts, `false` when it ends.
    @MainActor
    public func startCaptureObserver(onChange: @escaping (Bool) -> Void) {
        captureObserver = NotificationCenter.default.addObserver(
            forName: UIScreen.capturedDidChangeNotification,
            object: nil,
            queue: .main
        ) { _ in
            onChange(UIScreen.main.isCaptured)
        }
    }

    /// Stop observing screen capture state changes. Must be called on the main actor.
    @MainActor
    public func stopCaptureObserver() {
        if let observer = captureObserver {
            NotificationCenter.default.removeObserver(observer)
            captureObserver = nil
        }
    }
}
