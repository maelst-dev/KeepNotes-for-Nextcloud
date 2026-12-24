package com.keepnc.data.tls

import com.keepnc.data.settings.SettingsStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single entry point for selecting or removing the TLS client certificate.
 *
 * Changing the selection updates the stored alias and resets the TLS session/key cache
 * synchronously, then evicts pooled connections on [ioDispatcher] so the next request
 * performs a fresh handshake without risking a race on immediate login taps.
 */
@Singleton
class ClientCertManager @Inject constructor(
    private val settingsStorage: SettingsStorage,
    private val tls: ClientCertTls,
    private val connectionPool: ConnectionPool,
    private val keyChain: KeyChainSource
) : ClientCertDiagnostics {
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    /** App-wide scope: connection eviction completes even if the calling screen is gone. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val selectedAlias: StateFlow<String?> get() = settingsStorage.clientCertAlias

    fun getSelectedAlias(): String? = settingsStorage.getClientCertAlias()

    private fun applyAliasLocally(alias: String?) {
        settingsStorage.setClientCertAlias(alias)
        tls.reset()
    }

    /**
     * Selects [alias] (from KeyChain.choosePrivateKeyAlias), or removes the selection with null.
     * Evicts pooled connections on [ioDispatcher] because closing sockets touches the network.
     */
    suspend fun setSelectedAlias(alias: String?) {
        applyAliasLocally(alias)
        withContext(ioDispatcher) {
            connectionPool.evictAll()
        }
    }

    /**
     * Fire-and-forget variant of [setSelectedAlias], safe to call from any thread
     * (e.g. the binder thread of the KeyChain callback). The alias and TLS context update
     * immediately; pool eviction completes asynchronously on [ioDispatcher].
     */
    fun setSelectedAliasAsync(alias: String?) {
        applyAliasLocally(alias)
        scope.launch(ioDispatcher) {
            connectionPool.evictAll()
        }
    }

    /** Checks (off the main thread) whether the selected certificate's key and chain are still readable. */
    override suspend fun diagnoseAccessDenied(): AccessDeniedReason = withContext(ioDispatcher) {
        val alias = getSelectedAlias() ?: return@withContext AccessDeniedReason.NoCertificateSelected
        val key = keyChain.getPrivateKey(alias)
        val chain = keyChain.getCertificateChain(alias)
        if (key == null || chain.isNullOrEmpty()) {
            tls.reset()
            AccessDeniedReason.CertificateUnavailable(alias)
        } else {
            AccessDeniedReason.CertificateRejected(alias)
        }
    }
}
