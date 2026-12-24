package com.keepnc.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.keepnc.R
import com.keepnc.data.auth.BiometricAuthHelper
import com.keepnc.data.settings.AppLanguage
import com.keepnc.data.settings.AppTheme
import com.keepnc.data.settings.FontSizePreset
import com.keepnc.databinding.FragmentSettingsBinding
import com.keepnc.ui.MainActivity
import com.keepnc.ui.tls.ClientCertPicker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Settings screen allowing users to toggle confirmations for note saving and deletion,
 * configure font sizes, and view application information.
 */
@AndroidEntryPoint
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupClickListeners()
        setupLanguageInfo()
        setupAboutInfo()
        observePreferences()
    }

    private fun setupClickListeners() {
        binding.rowConfirmSave.setOnClickListener {
            viewModel.setConfirmSaveOnExit(!binding.switchConfirmSave.isChecked)
        }

        binding.rowConfirmDelete.setOnClickListener {
            viewModel.setConfirmDeleteNote(!binding.switchConfirmDelete.isChecked)
        }

        binding.rowConfirmDuplicate.setOnClickListener {
            viewModel.setConfirmDuplicateNote(!binding.switchConfirmDuplicate.isChecked)
        }

        binding.rowMoveCheckedToBottom.setOnClickListener {
            viewModel.setMoveCheckedToBottom(!binding.switchMoveCheckedToBottom.isChecked)
        }

        binding.rowStrikethroughChecked.setOnClickListener {
            viewModel.setStrikethroughCheckedInMarkdown(!binding.switchStrikethroughChecked.isChecked)
        }

        binding.rowShowShareInNextcloud.setOnClickListener {
            viewModel.setShowShareInNextcloud(!binding.switchShowShareInNextcloud.isChecked)
        }

        binding.rowAppTheme.setOnClickListener {
            showThemeDialog()
        }

        binding.rowEditorFontSize.setOnClickListener {
            showFontSizeDialog(
                titleRes = R.string.settings_editor_font_size_title,
                currentPreset = viewModel.editorFontSize.value
            ) { selectedPreset ->
                viewModel.setEditorFontSize(selectedPreset)
            }
        }

        binding.rowCardFontSize.setOnClickListener {
            showFontSizeDialog(
                titleRes = R.string.settings_card_font_size_title,
                currentPreset = viewModel.cardFontSize.value
            ) { selectedPreset ->
                viewModel.setCardFontSize(selectedPreset)
            }
        }

        binding.rowAppLanguage.setOnClickListener {
            showLanguageDialog()
        }

        binding.rowClientCert.setOnClickListener {
            onClientCertClicked()
        }

        binding.rowAppLock.setOnClickListener {
            val currentlyEnabled = binding.switchAppLock.isChecked
            if (!currentlyEnabled) {
                if (!BiometricAuthHelper.isDeviceSecure(requireContext())) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.settings_app_lock_title)
                        .setMessage(R.string.auth_error_no_credentials)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                } else {
                    BiometricAuthHelper.authenticate(
                        activity = requireActivity(),
                        title = getString(R.string.auth_enable_prompt_title),
                        subtitle = getString(R.string.auth_prompt_subtitle)
                    ) { success ->
                        if (success) {
                            viewModel.setAppLockEnabled(true)
                        }
                    }
                }
            } else {
                BiometricAuthHelper.authenticate(
                    activity = requireActivity(),
                    title = getString(R.string.auth_disable_prompt_title),
                    subtitle = getString(R.string.auth_prompt_subtitle)
                ) { success ->
                    if (success) {
                        viewModel.setAppLockEnabled(false)
                    }
                }
            }
        }

        binding.rowAcknowledgments.setOnClickListener {
            val navController = findNavController()
            if (navController.currentDestination?.id == R.id.settingsFragment) {
                navController.navigate(R.id.action_settingsFragment_to_acknowledgmentsFragment)
            }
        }
    }

    /**
     * Without a certificate: explain what mTLS is and offer to choose one or open Android settings.
     * With one: offer to change or remove it.
     */
    private fun onClientCertClicked() {
        val current = viewModel.clientCertAlias.value
        if (current == null) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.client_cert_title)
                .setMessage(R.string.client_cert_setup_dialog_message)
                .setPositiveButton(R.string.client_cert_choose) { _, _ -> pickClientCert(null) }
                .setNeutralButton(R.string.client_cert_open_android_settings) { _, _ ->
                    (activity as? MainActivity)?.suppressNextAppLock()
                    ClientCertPicker.openSecuritySettings(requireActivity())
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.client_cert_title)
            .setMessage(getString(R.string.client_cert_dialog_message, current))
            .setPositiveButton(R.string.client_cert_change) { _, _ -> pickClientCert(current) }
            .setNeutralButton(R.string.client_cert_remove) { _, _ ->
                viewModel.setClientCertAlias(null)
                Snackbar.make(binding.root, R.string.client_cert_removed, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickClientCert(currentAlias: String?) {
        // Avoid triggering App Lock while the system KeyChain dialog is in front
        (activity as? MainActivity)?.suppressNextAppLock()
        ClientCertPicker.pick(
            activity = requireActivity(),
            serverUrl = viewModel.serverUrl,
            currentAlias = currentAlias,
            onNotChosen = { wasImmediate ->
                if (wasImmediate && isAdded) {
                    ClientCertPicker.showNoCertificatesDialog(requireActivity()) {
                        (activity as? MainActivity)?.suppressNextAppLock()
                    }
                }
            }
        ) { alias ->
            viewModel.setClientCertAlias(alias)
            activity?.runOnUiThread {
                val root = _binding?.root ?: return@runOnUiThread
                if (isAdded) {
                    Snackbar.make(
                        root,
                        getString(R.string.client_cert_selected, alias),
                        Snackbar.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showThemeDialog() {
        val themes = AppTheme.entries.toTypedArray()
        val items = themes.map { getString(it.labelRes) }.toTypedArray()
        val current = viewModel.appTheme.value
        val checkedItem = themes.indexOf(current).coerceAtLeast(0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_theme_title)
            .setSingleChoiceItems(items, checkedItem) { dialog, which ->
                val selected = themes[which]
                if (selected != current) {
                    viewModel.setAppTheme(selected)
                }
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showFontSizeDialog(
        titleRes: Int,
        currentPreset: FontSizePreset,
        onSelect: (FontSizePreset) -> Unit
    ) {
        val presets = FontSizePreset.entries.toTypedArray()
        val items = presets.map { getString(it.labelRes) }.toTypedArray()
        val checkedItem = presets.indexOf(currentPreset).coerceAtLeast(0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(titleRes)
            .setSingleChoiceItems(items, checkedItem) { dialog, which ->
                onSelect(presets[which])
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showLanguageDialog() {
        val languages = AppLanguage.entries.toTypedArray()
        val items = languages.map { getString(it.labelRes) }.toTypedArray()
        val current = viewModel.currentLanguage
        val checkedItem = languages.indexOf(current).coerceAtLeast(0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_language_title)
            .setSingleChoiceItems(items, checkedItem) { dialog, which ->
                val selected = languages[which]
                if (selected != current) {
                    viewModel.setLanguage(selected)
                }
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun setupLanguageInfo() {
        binding.tvAppLanguageValue.text = getString(viewModel.currentLanguage.labelRes)
    }

    private fun setupAboutInfo() {
        binding.tvAppVersion.text = getString(R.string.settings_app_version, viewModel.appVersion)
        binding.tvServerUrl.text = viewModel.serverUrl ?: "—"
    }

    private fun observePreferences() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.confirmSaveOnExit.collect { isChecked ->
                        binding.switchConfirmSave.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.confirmDeleteNote.collect { isChecked ->
                        binding.switchConfirmDelete.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.confirmDuplicateNote.collect { isChecked ->
                        binding.switchConfirmDuplicate.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.moveCheckedToBottom.collect { isChecked ->
                        binding.switchMoveCheckedToBottom.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.strikethroughCheckedInMarkdown.collect { isChecked ->
                        binding.switchStrikethroughChecked.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.showShareInNextcloud.collect { isChecked ->
                        binding.switchShowShareInNextcloud.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.appTheme.collect { theme ->
                        binding.tvAppThemeValue.text = getString(theme.labelRes)
                    }
                }
                launch {
                    viewModel.editorFontSize.collect { preset ->
                        binding.tvEditorFontSizeValue.text = getString(preset.labelRes)
                    }
                }
                launch {
                    viewModel.cardFontSize.collect { preset ->
                        binding.tvCardFontSizeValue.text = getString(preset.labelRes)
                    }
                }
                launch {
                    viewModel.appLockEnabled.collect { isChecked ->
                        binding.switchAppLock.isChecked = isChecked
                    }
                }
                launch {
                    viewModel.clientCertAlias.collect { alias ->
                        binding.tvClientCertValue.text =
                            alias ?: getString(R.string.client_cert_settings_none)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
