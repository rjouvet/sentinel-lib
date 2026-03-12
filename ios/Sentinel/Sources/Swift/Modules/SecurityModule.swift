import Foundation

internal protocol SecurityModule {
    var moduleId: String { get }
    var isEnabled: Bool { get }
    func check() async -> Set<SecurityFlag>
}
