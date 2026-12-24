package com.keepnc.data.tls

import java.security.PrivateKey
import java.security.cert.X509Certificate

/** In-memory [KeyChainSource] for unit and TLS integration tests. */
class FakeKeyChainSource : KeyChainSource {
    private val keys = mutableMapOf<String, PrivateKey>()
    private val chains = mutableMapOf<String, Array<X509Certificate>>()

    var keyLookupCount = 0
        private set
    var chainLookupCount = 0
        private set

    fun put(alias: String, key: PrivateKey, chain: Array<X509Certificate>) {
        keys[alias] = key
        chains[alias] = chain
    }

    fun remove(alias: String) {
        keys.remove(alias)
        chains.remove(alias)
    }

    override fun getPrivateKey(alias: String): PrivateKey? {
        keyLookupCount++
        return keys[alias]
    }

    override fun getCertificateChain(alias: String): Array<X509Certificate>? {
        chainLookupCount++
        return chains[alias]
    }
}
