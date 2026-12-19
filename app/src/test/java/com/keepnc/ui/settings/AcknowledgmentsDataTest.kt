package com.keepnc.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AcknowledgmentsDataTest {

    @Test
    fun contributorDerivedProperties_formatHandleUrlAndMonogram() {
        val contributor = Contributor(
            githubUsername = "octocat",
            roles = listOf(ContributionRole.BUG_REPORTS, ContributionRole.TESTING)
        )

        assertEquals("@octocat", contributor.displayHandle)
        assertEquals("https://github.com/octocat", contributor.profileUrl)
        assertEquals("O", contributor.monogram)
    }

    @Test
    fun contributorMonogram_handlesHyphenatedAndBlankUsernames() {
        val hyphenated = Contributor(
            githubUsername = "dev-user",
            roles = listOf(ContributionRole.CODE)
        )
        val blank = Contributor(
            githubUsername = "",
            roles = listOf(ContributionRole.FEATURE_IDEAS)
        )

        assertEquals("D", hyphenated.monogram)
        assertEquals("?", blank.monogram)
    }

    @Test
    fun acknowledgmentsContributors_satisfyInvariants() {
        val contributors = AcknowledgmentsData.contributors
        val seenLowercase = mutableSetOf<String>()

        contributors.forEach { contributor ->
            val username = contributor.githubUsername
            assertTrue("Username must not be blank", username.isNotBlank())
            assertFalse("Username must not start with @", username.startsWith("@"))
            assertFalse("Username must not contain whitespace", username.any { it.isWhitespace() })
            assertTrue(
                "Duplicate contributor username: $username",
                seenLowercase.add(username.lowercase())
            )
            assertTrue("Contributor must have at least one role: $username", contributor.roles.isNotEmpty())
        }
    }

    @Test
    fun acknowledgmentsUrls_pointToProjectRepository() {
        val baseUrl = "https://github.com/maelst-dev/KeepNotes-for-Nextcloud"
        assertTrue(AcknowledgmentsData.REPO_URL.startsWith(baseUrl))
        assertTrue(AcknowledgmentsData.ISSUES_URL.startsWith(baseUrl))
    }
}
