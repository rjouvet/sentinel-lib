import Foundation
import os.log

internal final class SignalAggregator {
    private let modules: [any SecurityModule]
    private static let log = Logger(subsystem: "io.idnow.sentinel", category: "SignalAggregator")
    private static let moduleTimeoutSeconds: TimeInterval = 0.15

    init(modules: [any SecurityModule]) {
        self.modules = modules
    }

    func aggregate() async -> Set<SecurityFlag> {
        let enabledModules = modules.filter { $0.isEnabled }

        return await withTaskGroup(of: Set<SecurityFlag>.self) { group in
            for module in enabledModules {
                group.addTask {
                    await Self.runModule(module)
                }
            }
            var combined: Set<SecurityFlag> = []
            for await flags in group {
                combined.formUnion(flags)
            }
            return combined
        }
    }

    private static func runModule(_ module: any SecurityModule) async -> Set<SecurityFlag> {
        do {
            return try await withThrowingTaskGroup(of: Set<SecurityFlag>.self) { group in
                group.addTask {
                    await module.check()
                }
                group.addTask {
                    try await Task.sleep(nanoseconds: UInt64(moduleTimeoutSeconds * 1_000_000_000))
                    throw TimeoutError()
                }
                let result = try await group.next()!
                group.cancelAll()
                return result
            }
        } catch {
            #if DEBUG
            Self.log.error("Module \(module.moduleId) failed: \(error.localizedDescription)")
            #endif
            return []
        }
    }

    private struct TimeoutError: Error {}
}
