package io.idnow.sentinel.modules

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag

internal class NetworkIntegrityModule(
    private val config: SecurityConfig,
    private val context: Context
) : SecurityModule {

    override val moduleId = "network_integrity"

    override val isEnabled: Boolean
        get() = config.enableNetworkCheck

    override suspend fun check(): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()
        if (isProxyConfigured()) {
            flags.add(SecurityFlag.PROXY_DETECTED)
        }
        if (isVpnActive()) {
            flags.add(SecurityFlag.VPN_ACTIVE)
        }
        if (isUserCaInstalled()) {
            flags.add(SecurityFlag.USER_CA_INSTALLED)
        }
        return flags
    }

    internal fun isProxyConfigured(): Boolean {
        val proxyHost = System.getProperty("http.proxyHost")
        return !proxyHost.isNullOrBlank()
    }

    internal fun isVpnActive(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                return true
            }
        }
        return false
    }

    internal fun isUserCaInstalled(): Boolean {
        return try {
            val tmf = javax.net.ssl.TrustManagerFactory.getInstance(
                javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()
            )
            tmf.init(null as java.security.KeyStore?)
            val trustManager = tmf.trustManagers
                .filterIsInstance<javax.net.ssl.X509TrustManager>()
                .firstOrNull() ?: return false

            val knownProxyPatterns = listOf("mitmproxy", "burp suite", "charles proxy", "zap")
            trustManager.acceptedIssuers.any { cert ->
                val dn = cert.subjectDN.name.lowercase()
                knownProxyPatterns.any { pattern -> dn.contains(pattern) }
            }
        } catch (e: Exception) {
            false
        }
    }
}
