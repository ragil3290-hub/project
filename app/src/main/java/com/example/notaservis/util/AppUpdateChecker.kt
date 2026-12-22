package com.example.notaservis.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class InstalledAppVersion(
    val versionName: String,
    val versionCode: Long
)

data class AppUpdateInfo(
    val currentVersionName: String,
    val currentVersionCode: Long,
    val latestVersionName: String,
    val latestVersionCode: Long?,
    val releaseNotes: String,
    val downloadUrl: String,
    val releaseUrl: String,
    val isUpdateAvailable: Boolean
)

object AppUpdateChecker {

    private val json = Json { ignoreUnknownKeys = true }
    private val repoSlugRegex = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val buildCodeRegex = Regex("Build\\s*:\\s*(\\d+)", RegexOption.IGNORE_CASE)

    fun getInstalledVersion(context: Context): InstalledAppVersion {
        return runCatching {
            val pm = context.packageManager
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            InstalledAppVersion(
                versionName = pInfo.versionName ?: "1.0",
                versionCode = PackageInfoCompat.getLongVersionCode(pInfo)
            )
        }.getOrDefault(InstalledAppVersion(versionName = "1.0", versionCode = 1L))
    }

    fun normalizeRepoSlug(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        return trimmed.takeIf { repoSlugRegex.matches(it) }
    }

    fun parseBuildCodeFromNotes(body: String): Long? {
        return buildCodeRegex.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    fun compareVersionStrings(remote: String, local: String): Int {
        val remoteParts = remote.trim().removePrefix("v").removePrefix("V")
            .split(Regex("[.\\-_]+"))
            .map { it.toIntOrNull() ?: 0 }
        val localParts = local.trim().removePrefix("v").removePrefix("V")
            .split(Regex("[.\\-_]+"))
            .map { it.toIntOrNull() ?: 0 }

        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    fun evaluateReleaseUpdate(
        release: GitHubReleaseResponse,
        currentVersionName: String,
        currentVersionCode: Long
    ): AppUpdateInfo {
        val latestTag = release.tagName.trim().ifEmpty { release.name.trim() }
        val latestVersionClean = latestTag.removePrefix("v").removePrefix("V").ifEmpty { currentVersionName }
        val remoteBuildCode = parseBuildCodeFromNotes(release.body)
        val apkAssetUrl = release.assets
            .firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank() }
            ?.browserDownloadUrl
        val downloadUrl = apkAssetUrl ?: release.htmlUrl

        val isNewer = if (release.draft || release.prerelease || downloadUrl.isBlank()) {
            false
        } else if (remoteBuildCode != null) {
            remoteBuildCode > currentVersionCode
        } else {
            compareVersionStrings(latestVersionClean, currentVersionName) > 0
        }

        val cleanedNotes = release.body.lineSequence()
            .filterNot { it.trim().matches(buildCodeRegex) }
            .joinToString("\n")
            .trim()

        return AppUpdateInfo(
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
            latestVersionName = latestVersionClean,
            latestVersionCode = remoteBuildCode,
            releaseNotes = cleanedNotes,
            downloadUrl = downloadUrl,
            releaseUrl = release.htmlUrl,
            isUpdateAvailable = isNewer
        )
    }

    fun selectLatestAndroidRelease(releases: List<GitHubReleaseResponse>): GitHubReleaseResponse? {
        val candidates = releases.filter { release ->
            if (release.draft || release.prerelease) return@filter false
            val tag = release.tagName.trim()
            val hasApk = release.assets.any { it.name.endsWith(".apk", ignoreCase = true) }
            val isPcTag = tag.startsWith("pc-v", ignoreCase = true)
            hasApk || (!isPcTag && tag.startsWith("v", ignoreCase = true))
        }
        return candidates.maxWithOrNull { a, b ->
            val aCode = parseBuildCodeFromNotes(a.body)
            val bCode = parseBuildCodeFromNotes(b.body)
            if (aCode != null && bCode != null && aCode != bCode) {
                aCode.compareTo(bCode)
            } else {
                val aVer = a.tagName.trim().ifEmpty { a.name.trim() }
                val bVer = b.tagName.trim().ifEmpty { b.name.trim() }
                compareVersionStrings(aVer, bVer)
            }
        }
    }

    suspend fun checkLatestGitHubRelease(
        context: Context,
        repoSlug: String
    ): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = normalizeRepoSlug(repoSlug)
                ?: throw IllegalArgumentException("Format repositori harus owner/nama-repo (contoh: ragil3290-hub/project).")

            val installed = getInstalledVersion(context)
            val url = URL("https://api.github.com/repos/$cleanRepo/releases?per_page=20")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "NotaServis-Android/${installed.versionName}")
            }

            try {
                val code = conn.responseCode
                if (code == 404) {
                    throw IllegalStateException("Belum ada rilis APK yang dipublikasikan di GitHub ($cleanRepo).")
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Gagal memeriksa GitHub (HTTP $code).")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val releases = json.decodeFromString<List<GitHubReleaseResponse>>(body)
                val release = selectLatestAndroidRelease(releases)
                    ?: throw IllegalStateException("Belum ada rilis APK Android yang dipublikasikan di GitHub ($cleanRepo).")
                evaluateReleaseUpdate(
                    release = release,
                    currentVersionName = installed.versionName,
                    currentVersionCode = installed.versionCode
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun openUpdateUrl(context: Context, url: String): Boolean {
        return runCatching {
            val parsed = Uri.parse(url)
            if (parsed.scheme != "https" && parsed.scheme != "http") return false
            val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
