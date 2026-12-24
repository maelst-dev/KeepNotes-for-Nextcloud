package com.keepnc.ui.tls

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.security.KeyChain
import androidx.core.net.toUri
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.keepnc.R
import com.keepnc.data.remote.ServerUrlUtils
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Opens the system dialog listing certificates installed under
 * "VPN & app user certificates". Choosing one also grants this app access to its private key;
 * without that grant the key cannot be read, so this dialog is the only way to select one.
 */
object ClientCertPicker {

    /**
     * On Android 10+, [KeyChain.choosePrivateKeyAlias] silently closes without showing a UI
     * and invokes the callback with `null` when no user client certificates are installed.
     */
    internal const val AUTO_DISMISS_THRESHOLD_MS = 1_000L

    internal fun isImmediateDismissal(elapsedMs: Long): Boolean =
        elapsedMs in 0 until AUTO_DISMISS_THRESHOLD_MS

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
     * @param onNotChosen called on the main thread when no certificate was chosen;
     *   `wasImmediate` is true when the system picker likely auto-closed because no
     *   user client certificates are installed (or the picker could not be launched).
     */
    fun pick(
        activity: Activity,
        serverUrl: String?,
        currentAlias: String?,
        onNotChosen: (wasImmediate: Boolean) -> Unit = {},
        onPicked: (String) -> Unit
    ) {
        val serverUri = normalizePickerUrl(serverUrl)?.toUri()
        val startedAtMs = SystemClock.elapsedRealtime()
        try {
            KeyChain.choosePrivateKeyAlias(
                activity,
                { alias ->
                    if (alias != null) {
                        onPicked(alias)
                    } else {
                        val wasImmediate =
                            isImmediateDismissal(SystemClock.elapsedRealtime() - startedAtMs)
                        activity.runOnUiThread {
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                onNotChosen(wasImmediate)
                            }
                        }
                    }
                },
                null, // any key type
                null, // any issuer
                serverUri,
                currentAlias
            )
        } catch (_: ActivityNotFoundException) {
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    onNotChosen(true)
                }
            }
        } catch (_: SecurityException) {
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    onNotChosen(true)
                }
            }
        }
    }

    /**
     * Opens Android Security settings (or falls back to top-level Settings) so the user
     * can install a `.p12`/`.pfx` VPN & app user certificate.
     */
    fun openSecuritySettings(activity: Activity): Boolean {
        return try {
            activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            true
        } catch (_: ActivityNotFoundException) {
            try {
                activity.startActivity(Intent(Settings.ACTION_SETTINGS))
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }

    /** Explains that no installable/selectable VPN & app user certificate was found. */
    fun showNoCertificatesDialog(
        activity: Activity,
        onBeforeOpenSettings: () -> Unit = {}
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.client_cert_none_installed_title)
            .setMessage(R.string.client_cert_none_installed_message)
            .setPositiveButton(R.string.client_cert_open_android_settings) { _, _ ->
                onBeforeOpenSettings()
                openSecuritySettings(activity)
            }
            .setNegativeButton(android.R.string.ok, null)
            .show()
    }
}
