package com.keepnc.data.tls

import com.keepnc.data.settings.SettingsStorage
import kotlinx.coroutines.runBlocking
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.security.cert.X509Certificate

/**
 * End-to-end mTLS handshake tests against a local HTTPS [MockWebServer] modeled after Cloudflare:
 * - Client auth is optional (TLS handshake completes even without a certificate)
 * - Accepted-issuer list can be empty
 * - Server checks presented peer certificate and returns 403 if missing/untrusted
 */
class ClientCertTlsTest {

    private lateinit var server: MockWebServer
    private lateinit var serverCa: HeldCertificate
    private lateinit var serverCert: HeldCertificate
    private lateinit var clientA: HeldCertificate
    private lateinit var clientB: HeldCertificate
    private lateinit var settingsStorage: SettingsStorage
    private lateinit var keyChain: FakeKeyChainSource
    private lateinit var tls: ClientCertTls
    private lateinit var connectionPool: ConnectionPool
    private lateinit var certManager: ClientCertManager
    private lateinit var client: OkHttpClient

    private var acceptedClientCn: String? = null

    @Before
    fun setUp() {
        val localhost = InetAddress.getByName("127.0.0.1").canonicalHostName
        serverCa = HeldCertificate.Builder().certificateAuthority(0).commonName("Test Server CA").build()
        serverCert = HeldCertificate.Builder()
            .signedBy(serverCa)
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .addSubjectAlternativeName(localhost)
            .build()

        clientA = HeldCertificate.Builder().commonName("client-a").build()
        clientB = HeldCertificate.Builder().commonName("client-b").build()

        val serverHandshakes = HandshakeCertificates.Builder()
            .heldCertificate(serverCert)
            .addTrustedCertificate(clientA.certificate)
            .addTrustedCertificate(clientB.certificate)
            .build()

        server = MockWebServer().apply {
            useHttps(serverHandshakes.sslSocketFactory(), false)
            requestClientAuth()
        }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val peerCerts = request.handshake?.peerCertificates
                    ?.filterIsInstance<X509Certificate>()
                    .orEmpty()
                val cn = peerCerts.firstOrNull()?.subjectX500Principal?.name
                return if (acceptedClientCn != null && cn?.contains("CN=$acceptedClientCn") == true) {
                    MockResponse().setResponseCode(200).setBody("ok:$acceptedClientCn")
                } else {
                    MockResponse().setResponseCode(403).setBody("mTLS required")
                }
            }
        }
        server.start()

        val clientTrust = HandshakeCertificates.Builder()
            .addTrustedCertificate(serverCa.certificate)
            .build()
            .trustManager

        settingsStorage = SettingsStorage()
        keyChain = FakeKeyChainSource().apply {
            put("a", clientA.keyPair.private, arrayOf(clientA.certificate))
            put("b", clientB.keyPair.private, arrayOf(clientB.certificate))
        }
        tls = ClientCertTls(
            keyManager = ClientCertKeyManager({ settingsStorage.getClientCertAlias() }, keyChain),
            trustManager = clientTrust
        )
        connectionPool = ConnectionPool()
        certManager = ClientCertManager(settingsStorage, tls, connectionPool, keyChain)

        client = OkHttpClient.Builder()
            .connectionPool(connectionPool)
            .sslSocketFactory(tls.socketFactory, tls.trustManager)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun executeGet(): Pair<Int, String> {
        val request = Request.Builder().url(server.url("/notes")).build()
        return client.newCall(request).execute().use { response ->
            response.code to (response.body?.string() ?: "")
        }
    }

    @Test
    fun `server rejects request without client cert and accepts after selecting one`() = runBlocking {
        acceptedClientCn = "client-a"

        assertEquals(403, executeGet().first)

        certManager.setSelectedAlias("a")
        val (code, body) = executeGet()
        assertEquals(200, code)
        assertEquals("ok:client-a", body)
    }

    @Test
    fun `switching certificate takes effect immediately without rebuilding client`() = runBlocking {
        acceptedClientCn = "client-b"
        certManager.setSelectedAlias("a")
        assertEquals(403, executeGet().first)

        certManager.setSelectedAlias("b")
        val (code, body) = executeGet()
        assertEquals(200, code)
        assertEquals("ok:client-b", body)
    }

    @Test
    fun `removing certificate drops session so TLS resumption cannot bypass removal`() = runBlocking {
        acceptedClientCn = "client-a"
        certManager.setSelectedAlias("a")
        assertEquals(200, executeGet().first)

        // Remove cert: pool eviction + fresh SSLContext must prevent resuming the authenticated session
        certManager.setSelectedAlias(null)
        assertEquals(403, executeGet().first)
    }
}
