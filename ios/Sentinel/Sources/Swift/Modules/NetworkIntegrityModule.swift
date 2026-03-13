import Foundation
import Darwin

// MARK: - Proxy settings bridge

internal protocol ProxySettingsBridging {
    func isProxyConfigured() -> Bool
}

internal struct LiveProxyBridge: ProxySettingsBridging {
    func isProxyConfigured() -> Bool {
        guard let settings = CFNetworkCopySystemProxySettings()?.takeRetainedValue() as? [String: Any] else {
            return false
        }
        let httpEnabled = settings[kCFNetworkProxiesHTTPEnable as String] as? Int ?? 0
        // kCFNetworkProxiesHTTPSEnable is macOS-only; use the string key directly on iOS
        let httpsEnabled = settings["HTTPSEnable"] as? Int ?? 0
        return httpEnabled == 1 || httpsEnabled == 1
    }
}

// MARK: - VPN detection bridge

internal protocol VPNDetectionBridging {
    func isVpnActive() -> Bool
}

internal struct LiveVPNBridge: VPNDetectionBridging {
    func isVpnActive() -> Bool {
        // Check network interfaces for utun* (VPN tunnel interfaces)
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let firstAddr = ifaddr else { return false }
        defer { freeifaddrs(ifaddr) }

        var cursor = firstAddr
        while true {
            let name = String(cString: cursor.pointee.ifa_name)
            if name.hasPrefix("utun") {
                return true
            }
            guard let next = cursor.pointee.ifa_next else { break }
            cursor = next
        }
        return false
    }
}

// MARK: - Module

internal struct NetworkIntegrityModule: SecurityModule {
    let moduleId = "network_integrity"
    let config: SecurityConfig
    private let bridge: ProxySettingsBridging
    private let vpnBridge: VPNDetectionBridging

    init(config: SecurityConfig,
         bridge: ProxySettingsBridging = LiveProxyBridge(),
         vpnBridge: VPNDetectionBridging = LiveVPNBridge()) {
        self.config = config
        self.bridge = bridge
        self.vpnBridge = vpnBridge
    }

    var isEnabled: Bool { config.enableNetworkCheck }

    func check() async -> Set<SecurityFlag> {
        var flags = Set<SecurityFlag>()
        if bridge.isProxyConfigured() {
            flags.insert(.proxyDetected)
        }
        if vpnBridge.isVpnActive() {
            flags.insert(.vpnActive)
        }
        return flags
    }
}
