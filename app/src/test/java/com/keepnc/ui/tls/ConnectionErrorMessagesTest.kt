package com.keepnc.ui.tls

import com.keepnc.R
import com.keepnc.data.remote.HttpStatusException
import com.keepnc.data.tls.AccessDeniedReason
import com.keepnc.data.tls.FakeClientCertDiagnostics
import com.keepnc.ui.UiText
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import javax.net.ssl.SSLHandshakeException

class ConnectionErrorMessagesTest {

    private fun httpException(code: Int): HttpException =
        HttpException(Response.error<Unit>(code, "".toResponseBody("text/plain".toMediaType())))

    @Test
    fun `403 with no certificate points to login or settings`() = runTest {
        val diag = FakeClientCertDiagnostics(AccessDeniedReason.NoCertificateSelected)

        val login = ConnectionErrorMessages.describe(
            HttpStatusException(403, "Forbidden"),
            diag,
            ConnectionErrorMessages.Screen.LOGIN
        )
        assertEquals(UiText.Resource(R.string.client_cert_error_none_login), login)

        val app = ConnectionErrorMessages.describe(
            httpException(403),
            diag,
            ConnectionErrorMessages.Screen.APP
        )
        assertEquals(UiText.Resource(R.string.client_cert_error_none_app), app)
    }

    @Test
    fun `403 with unavailable certificate includes alias`() = runTest {
        val diag = FakeClientCertDiagnostics(AccessDeniedReason.CertificateUnavailable("my-cert"))
        val result = ConnectionErrorMessages.describe(
            httpException(403),
            diag,
            ConnectionErrorMessages.Screen.APP
        )
        assertEquals(
            UiText.Resource(R.string.client_cert_error_unavailable, listOf("my-cert")),
            result
        )
    }

    @Test
    fun `403 with rejected certificate includes alias`() = runTest {
        val diag = FakeClientCertDiagnostics(AccessDeniedReason.CertificateRejected("cf-client"))
        val result = ConnectionErrorMessages.describe(
            HttpStatusException(403, "Forbidden"),
            diag,
            ConnectionErrorMessages.Screen.LOGIN
        )
        assertEquals(
            UiText.Resource(R.string.client_cert_error_rejected, listOf("cf-client")),
            result
        )
    }

    @Test
    fun `direct and nested SSLException produce TLS failure hint`() = runTest {
        val diag = FakeClientCertDiagnostics()
        val direct = SSLHandshakeException("bad certificate")
        assertEquals(
            UiText.Resource(R.string.error_tls_failed, listOf("bad certificate")),
            ConnectionErrorMessages.describe(direct, diag, ConnectionErrorMessages.Screen.LOGIN)
        )

        val wrapped = IOException("connect failed", SSLHandshakeException("handshake aborted"))
        assertEquals(
            UiText.Resource(R.string.error_tls_failed, listOf("handshake aborted")),
            ConnectionErrorMessages.describe(wrapped, diag, ConnectionErrorMessages.Screen.APP)
        )
        assertEquals(0, diag.calls)
    }

    @Test
    fun `unrelated errors return null`() = runTest {
        val diag = FakeClientCertDiagnostics()
        assertNull(ConnectionErrorMessages.describe(httpException(500), diag, ConnectionErrorMessages.Screen.APP))
        assertNull(ConnectionErrorMessages.describe(IOException("timeout"), diag, ConnectionErrorMessages.Screen.LOGIN))
        assertEquals(0, diag.calls)
    }
}
