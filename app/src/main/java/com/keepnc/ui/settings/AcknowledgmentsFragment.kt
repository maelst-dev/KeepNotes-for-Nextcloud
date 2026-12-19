package com.keepnc.ui.settings

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.keepnc.R
import com.keepnc.databinding.FragmentAcknowledgmentsBinding

/**
 * Offline-first screen thanking community contributors who opted in to be listed,
 * with links to GitHub Issues and the source repository.
 */
class AcknowledgmentsFragment : Fragment() {

    private var _binding: FragmentAcknowledgmentsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAcknowledgmentsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val contributors = AcknowledgmentsData.contributors
        val adapter = ContributorAdapter { contributor ->
            openUrl(contributor.profileUrl)
        }
        binding.rvContributors.layoutManager = LinearLayoutManager(requireContext())
        binding.rvContributors.adapter = adapter
        adapter.submitList(contributors)

        binding.rvContributors.visibility = if (contributors.isNotEmpty()) View.VISIBLE else View.GONE
        binding.tvContributorsEmpty.visibility = if (contributors.isEmpty()) View.VISIBLE else View.GONE

        binding.rowGithubIssues.setOnClickListener {
            openUrl(AcknowledgmentsData.ISSUES_URL)
        }
        binding.rowGithubRepo.setOnClickListener {
            openUrl(AcknowledgmentsData.REPO_URL)
        }
    }

    private fun openUrl(url: String) {
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(requireContext(), url.toUri())
        } catch (_: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.acknowledgments_no_browser, Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
