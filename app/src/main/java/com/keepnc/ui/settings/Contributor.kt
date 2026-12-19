package com.keepnc.ui.settings

import androidx.annotation.StringRes
import com.keepnc.R

/**
 * Reusable localized contribution categories displayed under each community contributor.
 */
enum class ContributionRole(@StringRes val labelRes: Int) {
    BUG_REPORTS(R.string.acknowledgments_role_bug_reports),
    FEATURE_IDEAS(R.string.acknowledgments_role_ideas),
    TESTING(R.string.acknowledgments_role_testing),
    TRANSLATIONS(R.string.acknowledgments_role_translations),
    CODE(R.string.acknowledgments_role_code)
}

/**
 * Represents a community contributor who explicitly opted in to be listed in the app.
 */
data class Contributor(
    val githubUsername: String,
    val roles: List<ContributionRole>
) {
    val displayHandle: String get() = "@$githubUsername"
    val profileUrl: String get() = "https://github.com/$githubUsername"
    val monogram: String get() = githubUsername.firstOrNull()?.uppercase() ?: "?"
}

/**
 * Static offline-first registry of project links and opted-in community contributors.
 *
 * Privacy rule: only add GitHub usernames of people who explicitly opted in
 * (see GitHub issue #21 or future closing-comment confirmations).
 */
object AcknowledgmentsData {
    const val REPO_URL = "https://github.com/maelst-dev/KeepNotes-for-Nextcloud"
    const val ISSUES_URL = "https://github.com/maelst-dev/KeepNotes-for-Nextcloud/issues"

    val contributors: List<Contributor> = listOf(
        Contributor(
            githubUsername = "dasdirksche",
            roles = listOf(ContributionRole.BUG_REPORTS, ContributionRole.TESTING)
        ),
        Contributor(
            githubUsername = "davidpwhelan",
            roles = listOf(ContributionRole.BUG_REPORTS)
        ),
        Contributor(
            githubUsername = "davidvanwijk",
            roles = listOf(ContributionRole.BUG_REPORTS)
        ),
        Contributor(
            githubUsername = "flaevers",
            roles = listOf(
                ContributionRole.FEATURE_IDEAS,
                ContributionRole.BUG_REPORTS,
                ContributionRole.TESTING
            )
        ),
        Contributor(
            githubUsername = "fyjet",
            roles = listOf(ContributionRole.FEATURE_IDEAS, ContributionRole.TESTING)
        ),
        Contributor(
            githubUsername = "grrosminet",
            roles = listOf(ContributionRole.BUG_REPORTS, ContributionRole.FEATURE_IDEAS)
        )
    )
}
