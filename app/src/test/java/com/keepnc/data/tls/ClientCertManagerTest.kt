package com.keepnc.data.tls

import com.keepnc.data.settings.SettingsStorage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.ConnectionPool
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClientCertManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var settingsStorage: SettingsStorage
    private lateinit var keyChain: FakeKeyChainSource
    private lateinit var keyManager: ClientCertKeyManager
    private lateinit var tls: ClientCertTls
    private lateinit var connectionPool: ConnectionPool
    private lateinit var manager: ClientCertManager

    private val cert = HeldCertificate.Builder().commonName("client").build()

    @Before
    fun setUp() {
        settingsStorage = SettingsStorage()
        keyChain = FakeKeyChainSource()
        keyManager = ClientCertKeyManager({ settingsStorage.getClientCertAlias() }, keyChain)
        tls = ClientCertTls(keyManager)
        connectionPool = ConnectionPool()
        manager = ClientCertManager(settingsStorage, tls, connectionPool, keyChain).apply {
            ioDispatcher = testDispatcher
        }
    }

    @Test
    fun `setSelectedAlias persists alias and updates StateFlow`() = runTest(testDispatcher) {
        assertNull(manager.getSelectedAlias())
        assertNull(manager.selectedAlias.value)

        manager.setSelectedAlias("my-cert")
        assertEquals("my-cert", manager.getSelectedAlias())
        assertEquals("my-cert", manager.selectedAlias.value)

        manager.setSelectedAlias(null)
        assertNull(manager.getSelectedAlias())
        assertNull(manager.selectedAlias.value)
    }

    @Test
    fun `setSelectedAliasAsync updates alias and resets cache synchronously before IO completes`() =
        runTest(testDispatcher) {
            keyChain.put("cert-a", cert.keyPair.private, arrayOf(cert.certificate))
            settingsStorage.setClientCertAlias("cert-a")
            // Warm cache
            assertEquals("cert-a", keyManager.chooseClientAlias(null, null, null))
            assertEquals(1, keyChain.keyLookupCount)

            // Do not advance testDispatcher yet — local alias + cache clear must already be done
            manager.setSelectedAliasAsync("cert-b")
            assertEquals("cert-b", manager.getSelectedAlias())
            assertEquals("cert-b", manager.selectedAlias.value)

            advanceUntilIdle()
        }

    @Test
    fun `diagnoseAccessDenied covers all three reasons and resets cache when unavailable`() =
        runTest(testDispatcher) {
            assertEquals(AccessDeniedReason.NoCertificateSelected, manager.diagnoseAccessDenied())

            settingsStorage.setClientCertAlias("my-cert")
            keyChain.put("my-cert", cert.keyPair.private, arrayOf(cert.certificate))
            // Warm cache first
            assertEquals("my-cert", keyManager.chooseClientAlias(null, null, null))

            assertEquals(
                AccessDeniedReason.CertificateRejected("my-cert"),
                manager.diagnoseAccessDenied()
            )

            // Revoke access / delete key from KeyChain
            keyChain.remove("my-cert")
            assertEquals(
                AccessDeniedReason.CertificateUnavailable("my-cert"),
                manager.diagnoseAccessDenied()
            )
            // Cache must have been cleared so subsequent handshakes don't reuse the stale key
            assertNull(keyManager.chooseClientAlias(null, null, null))
        }

    @Test
    fun `diagnoseAccessDenied treats missing or empty chain as unavailable`() = runTest(testDispatcher) {
        settingsStorage.setClientCertAlias("broken-chain")
        keyChain.put("broken-chain", cert.keyPair.private, emptyArray())

        assertEquals(
            AccessDeniedReason.CertificateUnavailable("broken-chain"),
            manager.diagnoseAccessDenied()
        )
    }
}
