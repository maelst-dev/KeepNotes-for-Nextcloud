package com.keepnc.ui.tls

import android.app.Activity
import android.security.KeyChain
import androidx.core.net.toUri
import com.keepnc.data.remote.ServerUrlUtils
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Opens the system dialog listing certificates installed under
 * "VPN & app user certificates". Choosing one also grants this app access to its private key;
 * without that grant the key cannot be read, so this dialog is the only way to select one.
 */
object ClientCertPicker {

    /**
     * Normalizes a user-entered or stored server URL into an HTTPS URL string for the
     * system KeyChain dialog, or returns null when blank or using a non-HTTPS scheme.
     */
    internal fun normalizePickerUrl(serverUrl: String?): String? {
        val raw = serverUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = ServerUrlUtils.normalizeServerUrl(raw)
        if (normalized.isBlank()) return null

        val candidate = when {
            normalized.startsWith("https://", ignoreCase = true) -> normalized
            !normalized.contains("://") -> "https://$normalized"
            else -> return null
        }
        return candidate.toHttpUrlOrNull()?.toString()
    }

    /**
     * @param serverUrl shown by the system dialog as the server asking for the certificate (optional)
     * @param currentAlias pre-selected in the dialog
     * @param onPicked called with the chosen alias on an arbitrary (binder) thread;
     *   not called when the user cancels
     */
    fun pick(
        activity: Activity,
        serverUrl: String?,
        currentAlias: String?,
        onPicked: (String) -> Unit
    ) {
        val serverUri = normalizePickerUrl(serverUrl)?.toUri()
        KeyChain.choosePrivateKeyAlias(
            activity,
            { alias -> if (alias != null) onPicked(alias) },
            null, // any key type
            null, // any issuer
            serverUri,
            currentAlias
        )
    }
}
