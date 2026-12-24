package com.keepnc.data.tls

/** Configurable [ClientCertDiagnostics] fake for ViewModel and UI helper tests. */
class FakeClientCertDiagnostics(
    var reason: AccessDeniedReason = AccessDeniedReason.NoCertificateSelected
) : ClientCertDiagnostics {
    var calls = 0
        private set

    override suspend fun diagnoseAccessDenied(): AccessDeniedReason {
        calls++
        return reason
    }
}
