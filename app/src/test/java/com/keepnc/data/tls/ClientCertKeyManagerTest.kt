package com.keepnc.data.tls

import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.security.Principal
import javax.net.ssl.SSLEngine
import java.net.Socket

class ClientCertKeyManagerTest {

    private lateinit var keyChain: FakeKeyChainSource
    private var selectedAlias: String? = null
    private lateinit var manager: ClientCertKeyManager

    private val certA = HeldCertificate.Builder().commonName("client-a").build()
    private val certB = HeldCertificate.Builder().commonName("client-b").build()

    @Before
    fun setUp() {
        keyChain = FakeKeyChainSource().apply {
            put("alias-a", certA.keyPair.private, arrayOf(certA.certificate))
            put("alias-b", certB.keyPair.private, arrayOf(certB.certificate))
        }
        selectedAlias = null
        manager = ClientCertKeyManager(
            aliasProvider = { selectedAlias },
            keyChain = keyChain
        )
    }

    @Test
    fun `returns null when no alias is selected`() {
        assertNull(manager.chooseClientAlias(arrayOf("RSA"), null, null as Socket?))
        assertNull(manager.chooseEngineClientAlias(arrayOf("RSA"), null, null as SSLEngine?))
        assertNull(manager.getClientAliases("RSA", null))
        assertEquals(0, keyChain.keyLookupCount)
    }

    @Test
    fun `looks up alias lazily and ignores empty issuer list`() {
        selectedAlias = "alias-a"

        val chosen = manager.chooseClientAlias(arrayOf("EC"), emptyArray<Principal>(), null)
        assertEquals("alias-a", chosen)
        assertEquals("alias-a", manager.chooseEngineClientAlias(emptyArray(), emptyArray(), null))
        assertArrayEquals(arrayOf("alias-a"), manager.getClientAliases("RSA", emptyArray()))
        assertNotNull(manager.getPrivateKey("alias-a"))
        assertEquals(1, manager.getCertificateChain("alias-a")?.size)
    }

    @Test
    fun `caches key material until clearCache or alias change`() {
        selectedAlias = "alias-a"
        assertEquals("alias-a", manager.chooseClientAlias(null, null, null))
        assertEquals("alias-a", manager.chooseClientAlias(null, null, null))
        assertEquals(1, keyChain.keyLookupCount)
        assertEquals(1, keyChain.chainLookupCount)

        manager.clearCache()
        assertEquals("alias-a", manager.chooseClientAlias(null, null, null))
        assertEquals(2, keyChain.keyLookupCount)

        selectedAlias = "alias-b"
        assertEquals("alias-b", manager.chooseClientAlias(null, null, null))
        assertEquals(3, keyChain.keyLookupCount)
        assertNull(manager.getPrivateKey("alias-a"))
        assertNotNull(manager.getPrivateKey("alias-b"))
    }

    @Test
    fun `returns null when key or chain is missing`() {
        selectedAlias = "missing-alias"
        assertNull(manager.chooseClientAlias(null, null, null))
        assertNull(manager.getPrivateKey("missing-alias"))
        assertNull(manager.getCertificateChain("missing-alias"))

        keyChain.put("empty-chain", certA.keyPair.private, emptyArray())
        selectedAlias = "empty-chain"
        assertNull(manager.chooseClientAlias(null, null, null))
    }

    @Test
    fun `server methods always return null`() {
        selectedAlias = "alias-a"
        assertNull(manager.getServerAliases("RSA", null))
        assertNull(manager.chooseServerAlias("RSA", null, null))
        assertNull(manager.chooseEngineServerAlias("RSA", null, null))
    }
}
