package com.readawake.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `detects newer semantic versions across major minor and patch`() {
        assertTrue(VersionComparator.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.1.0", "1.0.9"))
        assertTrue(VersionComparator.isNewerVersion("V2.0.0", "1.9.9"))
        assertTrue(VersionComparator.isNewerVersion("v1.10.0", "1.2.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.1", "1.0.5"))
    }

    @Test
    fun `equal or older versions do not trigger update`() {
        assertFalse(VersionComparator.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("V1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("v1.0", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("1.2.3", "1.2.4"))
    }

    @Test
    fun `handles pre-release tags according to semver rules`() {
        assertFalse(VersionComparator.isNewerVersion("v1.0.0-beta.1", "1.0.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.0.0", "1.0.0-beta.1"))
        assertTrue(VersionComparator.isNewerVersion("v1.0.0-beta.2", "1.0.0-beta.1"))
        assertTrue(VersionComparator.isNewerVersion("v1.1.0-alpha.1", "1.0.0"))
    }

    @Test
    fun `invalid or empty tags safely return false`() {
        assertFalse(VersionComparator.isNewerVersion("", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("latest", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("v1.2.0", ""))
        assertFalse(VersionComparator.isNewerVersion("v1.-2.0", "1.0.0"))
    }

    @Test
    fun `evaluateRelease returns UpdateAvailable with stripped version or UpToDate`() {
        val newerRelease = GitHubReleaseInfo(
            tagName = "v1.2.0",
            downloadUrl = "https://github.com/MMMesbah/ReadAwake/releases/download/v1.2.0/ReadAwake-v1.2.0.apk"
        )
        val newerResult = UpdateChecker.evaluateRelease(newerRelease, "1.0.0")
        assertEquals(
            UpdateCheckResult.UpdateAvailable(
                latestVersion = "1.2.0",
                downloadUrl = newerRelease.downloadUrl
            ),
            newerResult
        )

        val currentRelease = GitHubReleaseInfo(
            tagName = "v1.0.0",
            downloadUrl = "https://github.com/MMMesbah/ReadAwake/releases/tag/v1.0.0"
        )
        assertEquals(
            UpdateCheckResult.UpToDate,
            UpdateChecker.evaluateRelease(currentRelease, "1.0.0")
        )
    }
}
