import Foundation
import UIKit

// MARK: - Screen state bridge

internal protocol ScreenStateBridging {
    var isCaptured: Bool { get }
}

internal struct LiveScreenBridge: ScreenStateBridging {
    var isCaptured: Bool { UIScreen.main.isCaptured }
}

// MARK: - Module

internal struct ScreenIntegrityModule: SecurityModule {
    let moduleId = "screen_integrity"
    let config: SecurityConfig
    private let bridge: ScreenStateBridging

    init(config: SecurityConfig, bridge: ScreenStateBridging = LiveScreenBridge()) {
        self.config = config
        self.bridge = bridge
    }

    var isEnabled: Bool { config.enableScreenCheck }

    func check() async -> Set<SecurityFlag> {
        var flags = Set<SecurityFlag>()
        if bridge.isCaptured {
            flags.insert(.screenCaptured)
        }
        return flags
    }
}
