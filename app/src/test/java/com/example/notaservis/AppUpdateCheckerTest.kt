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

    @Test
    fun selectLatestAndroidRelease_ignoresPcReleasesAndPicksHighestAndroidBuild() {
        val pcRelease = GitHubReleaseResponse(
            tagName = "pc-v1.1.99",
            name = "Nota Servis PC (Windows) v1.1.99",
            body = "Versi PC Windows.",
            assets = listOf(GitHubReleaseAsset(name = "NotaServis-Setup-1.1.99.exe", browserDownloadUrl = "https://example.com/setup.exe"))
        )
        val oldAndroid = GitHubReleaseResponse(
            tagName = "v1.0.5",
            name = "Nota Servis v1.0.5",
            body = "Build: 105",
            assets = listOf(GitHubReleaseAsset(name = "NotaServis-v1.0.5.apk", browserDownloadUrl = "https://example.com/105.apk"))
        )
        val newAndroid = GitHubReleaseResponse(
            tagName = "v1.1.12",
            name = "Nota Servis v1.1.12",
            body = "Build: 1012",
            assets = listOf(GitHubReleaseAsset(name = "NotaServis-v1.1.12.apk", browserDownloadUrl = "https://example.com/1012.apk"))
        )
        val draftAndroid = GitHubReleaseResponse(
            tagName = "v1.2.0",
            draft = true,
            body = "Build: 1200",
            assets = listOf(GitHubReleaseAsset(name = "NotaServis-v1.2.0.apk", browserDownloadUrl = "https://example.com/1200.apk"))
        )

        val selected = AppUpdateChecker.selectLatestAndroidRelease(
            listOf(pcRelease, oldAndroid, newAndroid, draftAndroid)
        )
        assertEquals("v1.1.12", selected?.tagName)
    }

    @Test
    fun parseLatestAndroidReleaseFromAtom_ignoresPcAndParsesBuildCode() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <link rel="alternate" type="text/html" href="https://github.com/ragil3290-hub/project/releases/tag/pc-v1.1.15"/>
                <content type="html">Versi PC Windows.</content>
              </entry>
              <entry>
                <link rel="alternate" type="text/html" href="https://github.com/ragil3290-hub/project/releases/tag/v1.1.14"/>
                <content type="html">&lt;p&gt;Pembaruan otomatis. Build: 1014&lt;/p&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val parsed = AppUpdateChecker.parseLatestAndroidReleaseFromAtom(xml, "ragil3290-hub/project")
        assertEquals("v1.1.14", parsed?.tagName)
        assertEquals(1014L, AppUpdateChecker.parseBuildCodeFromNotes(parsed?.body.orEmpty()))
        assertTrue(parsed?.assets?.firstOrNull()?.browserDownloadUrl?.endsWith("/NotaServis-v1.1.14.apk") == true)
    }
}
