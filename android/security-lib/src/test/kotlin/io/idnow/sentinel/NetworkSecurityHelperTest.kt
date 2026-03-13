package io.idnow.sentinel

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class NetworkSecurityHelperTest {

    @Test
    fun `empty pinnedCertificates returns basic OkHttpClient`() {
        val config = SecurityConfig(pinnedCertificates = emptyList())
        val helper = NetworkSecurityHelper(config)
        val client = helper.createPinnedOkHttpClient()
        assertNotNull(client)
        // No pinner configured — certificatePinner is the default (empty)
        assertEquals(CertificatePinner.DEFAULT, client.certificatePinner)
    }

    @Test
    fun `single pin hash configures CertificatePinner`() {
        // A valid-format SHA-256 base64 hash (not a real certificate hash)
        val fakeHash = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        val config = SecurityConfig(pinnedCertificates = listOf(fakeHash))
        val helper = NetworkSecurityHelper(config)
        val client = helper.createPinnedOkHttpClient()
        assertNotNull(client)
        // CertificatePinner is non-default when pins are configured
        assertNotEquals(CertificatePinner.DEFAULT, client.certificatePinner)
    }

    @Test
    fun `multiple pin hashes all added to pinner`() {
        val hash1 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        val hash2 = "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB="
        val config = SecurityConfig(pinnedCertificates = listOf(hash1, hash2))
        val helper = NetworkSecurityHelper(config)
        val client = helper.createPinnedOkHttpClient()
        assertNotNull(client)
        assertNotEquals(CertificatePinner.DEFAULT, client.certificatePinner)
    }
}
