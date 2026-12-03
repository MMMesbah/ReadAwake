package com.readawake.app.data

import com.readawake.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

data class GitHubReleaseInfo(
    val tagName: String,
    val downloadUrl: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val downloadUrl: String
    ) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult
    data object Error : UpdateCheckResult
}

/**
 * Pure semantic version parser and comparator supporting optional leading `v`/`V`
 * and SemVer pre-release identifiers (e.g. `v1.2.0` vs `1.0.0-beta.1`).
 */
object VersionComparator {

    data class SemanticVersion(
        val coreParts: List<Int>,
        val preRelease: String?
    ) : Comparable<SemanticVersion> {

        override fun compareTo(other: SemanticVersion): Int {
            val maxLen = maxOf(coreParts.size, other.coreParts.size)
            for (i in 0 until maxLen) {
                val left = coreParts.getOrElse(i) { 0 }
                val right = other.coreParts.getOrElse(i) { 0 }
                if (left != right) return left.compareTo(right)
            }

            if (preRelease == other.preRelease) return 0
            if (preRelease == null) return 1
            if (other.preRelease == null) return -1

            val leftTokens = preRelease.split('.')
            val rightTokens = other.preRelease.split('.')
            val tokenCount = maxOf(leftTokens.size, rightTokens.size)
            for (i in 0 until tokenCount) {
                val leftToken = leftTokens.getOrNull(i) ?: return -1
                val rightToken = rightTokens.getOrNull(i) ?: return 1
                if (leftToken == rightToken) continue

                val leftNum = leftToken.toIntOrNull()
                val rightNum = rightToken.toIntOrNull()
                return when {
                    leftNum != null && rightNum != null -> leftNum.compareTo(rightNum)
                    leftNum != null -> -1
                    rightNum != null -> 1
                    else -> leftToken.compareTo(rightToken)
                }
            }
            return 0
        }
    }

    fun stripLeadingV(rawVersion: String): String =
        rawVersion.trim().removePrefix("v").removePrefix("V").trim()

    fun parse(rawVersion: String): SemanticVersion? {
        val withoutPrefix = stripLeadingV(rawVersion).substringBefore('+').trim()
        if (withoutPrefix.isEmpty()) return null

        val dashIndex = withoutPrefix.indexOf('-')
        val coreString = if (dashIndex >= 0) withoutPrefix.substring(0, dashIndex) else withoutPrefix
        val preRelease = if (dashIndex >= 0) {
            withoutPrefix.substring(dashIndex + 1).takeIf { it.isNotBlank() }
        } else {
            null
        }

        val coreParts = coreString.split('.').map { segment ->
            segment.toIntOrNull()?.takeIf { it >= 0 } ?: return null
        }
        if (coreParts.isEmpty()) return null

        return SemanticVersion(coreParts = coreParts, preRelease = preRelease)
    }

    fun isNewerVersion(candidateVersion: String, currentVersion: String): Boolean {
        val candidate = parse(candidateVersion) ?: return false
        val current = parse(currentVersion) ?: return false
        return candidate > current
    }
}

/**
 * Checks GitHub Releases (`MMMesbah/ReadAwake`) for newer published APK builds.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/MMMesbah/ReadAwake/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    suspend fun checkForUpdates(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ReadAwake-Android")
            }

            val statusCode = connection.responseCode
            if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (statusCode !in 200..299) {
                return@withContext UpdateCheckResult.Error
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val release = parseReleaseJson(body) ?: return@withContext UpdateCheckResult.Error
            evaluateRelease(release = release, currentVersionName = currentVersionName)
        } catch (_: IOException) {
            UpdateCheckResult.Error
        } catch (_: JSONException) {
            UpdateCheckResult.Error
        } catch (_: SecurityException) {
            UpdateCheckResult.Error
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseReleaseJson(jsonText: String): GitHubReleaseInfo? {
        val json = JSONObject(jsonText)
        val tagName = json.optString("tag_name").trim()
        val htmlUrl = json.optString("html_url").trim()
        if (tagName.isEmpty()) return null

        var apkDownloadUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                val browserUrl = asset.optString("browser_download_url").trim()
                if (assetName.endsWith(".apk", ignoreCase = true) && browserUrl.isNotEmpty()) {
                    apkDownloadUrl = browserUrl
                    break
                }
            }
        }

        val resolvedUrl = apkDownloadUrl ?: htmlUrl
        if (resolvedUrl.isEmpty()) return null

        return GitHubReleaseInfo(tagName = tagName, downloadUrl = resolvedUrl)
    }

    internal fun evaluateRelease(
        release: GitHubReleaseInfo,
        currentVersionName: String
    ): UpdateCheckResult {
        return if (VersionComparator.isNewerVersion(release.tagName, currentVersionName)) {
            UpdateCheckResult.UpdateAvailable(
                latestVersion = VersionComparator.stripLeadingV(release.tagName),
                downloadUrl = release.downloadUrl
            )
        } else {
            UpdateCheckResult.UpToDate
        }
    }
}
