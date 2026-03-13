import Foundation
import Sentinel

@MainActor
final class CaptureViewModel: ObservableObject {

    enum CaptureState { case idle, capturing }

    @Published var state: CaptureState = .idle
    @Published var elapsedSeconds = 0
    @Published var flags: Set<SecurityFlag>?

    private let evaluator = SecurityEvaluator(config: SecurityConfig(enableSensorCheck: true))
    private var timerTask: Task<Void, Never>?
    nonisolated(unsafe) private var captureActive = false

    func start() {
        flags = nil
        elapsedSeconds = 0
        state = .capturing
        captureActive = true
        evaluator.startCaptureWindow()
        timerTask = Task {
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                guard !Task.isCancelled else { break }
                elapsedSeconds += 1
            }
        }
    }

    func stop() {
        timerTask?.cancel()
        timerTask = nil
        flags = evaluator.stopCaptureWindow()
        captureActive = false
        state = .idle
    }

    deinit {
        if captureActive {
            timerTask?.cancel()
            evaluator.stopCaptureWindow()
        }
    }
}
