package com.example.notaservis

import com.example.notaservis.util.AppUpdateChecker
import com.example.notaservis.util.GitHubReleaseAsset
import com.example.notaservis.util.GitHubReleaseResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun normalizeRepoSlug_acceptsSlugAndGithubUrl() {
        assertEquals("ragil3290-hub/project", AppUpdateChecker.normalizeRepoSlug("ragil3290-hub/project"))
        assertEquals("ragil3290-hub/project", AppUpdateChecker.normalizeRepoSlug("https://github.com/ragil3290-hub/project.git"))
        assertEquals("ragil3290-hub/project", AppUpdateChecker.normalizeRepoSlug(" https://github.com/ragil3290-hub/project/ "))
        assertNull(AppUpdateChecker.normalizeRepoSlug("invalid-repo"))
        assertNull(AppUpdateChecker.normalizeRepoSlug("owner/repo/extra"))
    }

    @Test
    fun parseBuildCodeFromNotes_extractsInteger() {
        assertEquals(105L, AppUpdateChecker.parseBuildCodeFromNotes("Pembaruan otomatis.\nBuild: 105\nPerbaikan bug."))
        assertNull(AppUpdateChecker.parseBuildCodeFromNotes("Tanpa kode build"))
    }

    @Test
    fun evaluateReleaseUpdate_detectsNewerBuildAndSelectsApkAsset() {
        val release = GitHubReleaseResponse(
            tagName = "v1.0.5",
            name = "Nota Servis v1.0.5",
            body = "Pembaruan fitur baru.\nBuild: 105",
            htmlUrl = "https://github.com/ragil3290-hub/project/releases/tag/v1.0.5",
            assets = listOf(
                GitHubReleaseAsset(
                    name = "NotaServis-v1.0.5.apk",
                    browserDownloadUrl = "https://github.com/ragil3290-hub/project/releases/download/v1.0.5/NotaServis-v1.0.5.apk"
                )
            )
        )

        val newer = AppUpdateChecker.evaluateReleaseUpdate(
            release = release,
            currentVersionName = "1.0",
            currentVersionCode = 1L
        )
        assertTrue(newer.isUpdateAvailable)
        assertEquals("1.0.5", newer.latestVersionName)
        assertEquals(105L, newer.latestVersionCode)
        assertTrue(newer.downloadUrl.endsWith(".apk"))

        val upToDate = AppUpdateChecker.evaluateReleaseUpdate(
            release = release,
            currentVersionName = "1.0.5",
            currentVersionCode = 105L
        )
        assertFalse(upToDate.isUpdateAvailable)
    }
}
