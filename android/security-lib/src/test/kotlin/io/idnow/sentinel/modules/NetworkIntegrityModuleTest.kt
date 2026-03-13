package io.idnow.sentinel.modules

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetworkIntegrityModuleTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockConnectivityManager = mockk<ConnectivityManager>(relaxed = true)

    @Before
    fun setUp() {
        System.clearProperty("http.proxyHost")
        every { mockContext.getSystemService(Context.CONNECTIVITY_SERVICE) } returns mockConnectivityManager
    }

    @After
    fun tearDown() {
        System.clearProperty("http.proxyHost")
    }

    @Test
    fun `proxy host set returns PROXY_DETECTED flag`() = runTest {
        System.setProperty("http.proxyHost", "127.0.0.1")
        val module = NetworkIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.PROXY_DETECTED in flags)
    }

    @Test
    fun `no proxy host returns no PROXY_DETECTED flag`() = runTest {
        System.clearProperty("http.proxyHost")
        val module = NetworkIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.PROXY_DETECTED in flags)
    }

    @Test
    fun `module disabled when enableNetworkCheck false`() {
        val config = SecurityConfig(enableNetworkCheck = false)
        val module = NetworkIntegrityModule(config, mockContext)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when enableNetworkCheck true`() {
        val config = SecurityConfig(enableNetworkCheck = true)
        val module = NetworkIntegrityModule(config, mockContext)
        assertTrue(module.isEnabled)
    }

    // S-021: VPN Detection tests

    @Test
    fun `VPN transport detected returns VPN_ACTIVE flag`() = runTest {
        val mockNetwork = mockk<Network>()
        val mockCaps = mockk<NetworkCapabilities>(relaxed = true)
        every { mockConnectivityManager.allNetworks } returns arrayOf(mockNetwork)
        every { mockConnectivityManager.getNetworkCapabilities(mockNetwork) } returns mockCaps
        every { mockCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } returns true

        val module = NetworkIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.VPN_ACTIVE in flags)
    }

    @Test
    fun `no VPN transport returns no VPN_ACTIVE flag`() = runTest {
        val mockNetwork = mockk<Network>()
        val mockCaps = mockk<NetworkCapabilities>(relaxed = true)
        every { mockConnectivityManager.allNetworks } returns arrayOf(mockNetwork)
        every { mockConnectivityManager.getNetworkCapabilities(mockNetwork) } returns mockCaps
        every { mockCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } returns false

        val module = NetworkIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.VPN_ACTIVE in flags)
    }

    @Test
    fun `proxy and VPN both active returns both flags`() = runTest {
        System.setProperty("http.proxyHost", "127.0.0.1")
        val mockNetwork = mockk<Network>()
        val mockCaps = mockk<NetworkCapabilities>(relaxed = true)
        every { mockConnectivityManager.allNetworks } returns arrayOf(mockNetwork)
        every { mockConnectivityManager.getNetworkCapabilities(mockNetwork) } returns mockCaps
        every { mockCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } returns true

        val module = NetworkIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.PROXY_DETECTED in flags)
        assertTrue(SecurityFlag.VPN_ACTIVE in flags)
    }

    // S-022: User-Installed CA Detection test

    @Test
    fun `no proxy CA installed returns no USER_CA_INSTALLED flag`() = runTest {
        every { mockConnectivityManager.allNetworks } returns emptyArray()

        val module = NetworkIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.USER_CA_INSTALLED in flags)
    }
}
