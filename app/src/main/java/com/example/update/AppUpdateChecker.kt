package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import com.example.BuildConfig
import com.example.logging.AppLogger
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkAssetName: String? = null
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

/**
 * Lightweight offline-safe GitHub Releases update checker for ImageConv.
 * Queries the public GitHub Releases API and directs users to the official GitHub Releases
 * download page when a newer version is available. Never downloads or executes code dynamically.
 */
object AppUpdateChecker {

    const val GITHUB_RELEASES_PAGE_URL = "https://github.com/Ayush9942/ImageConv/releases"
    const val GITHUB_LATEST_RELEASE_PAGE_URL = "https://github.com/Ayush9942/ImageConv/releases/latest"
    private const val GITHUB_LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/Ayush9942/ImageConv/releases/latest"

    fun resolveInstalledVersionName(context: Context): String {
        return runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        }.getOrDefault(BuildConfig.VERSION_NAME)
    }

    /**
     * Checks GitHub's latest release endpoint for Ayush9942/ImageConv.
     * Safe to invoke from Dispatchers.IO.
     */
    fun checkForUpdate(currentVersion: String): UpdateCheckState {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(GITHUB_LATEST_RELEASE_API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ImageConv-Android/$currentVersion")
            }

            val statusCode = connection.responseCode
            when (statusCode) {
                HttpURLConnection.HTTP_OK -> {
                    val body = BufferedReader(InputStreamReader(connection.inputStream)).use { reader ->
                        reader.readText()
                    }
                    val info = parseLatestReleaseJson(body)
                        ?: return UpdateCheckState.UpToDate(currentVersion)

                    if (isNewerVersion(info.latestVersion, currentVersion)) {
                        AppLogger.i("UpdateChecker", "Update available: v${info.latestVersion} (installed v$currentVersion)")
                        UpdateCheckState.UpdateAvailable(info)
                    } else {
                        AppLogger.d("UpdateChecker", "App is up to date (installed v$currentVersion, latest v${info.latestVersion})")
                        UpdateCheckState.UpToDate(currentVersion)
                    }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    AppLogger.d("UpdateChecker", "No published GitHub release found (HTTP 404)")
                    UpdateCheckState.UpToDate(currentVersion)
                }
                HttpURLConnection.HTTP_FORBIDDEN -> {
                    AppLogger.w("UpdateChecker", "GitHub Releases API rate limit reached (HTTP 403)")
                    UpdateCheckState.Error("GitHub rate limit reached. Try again later or open GitHub Releases.")
                }
                else -> {
                    AppLogger.w("UpdateChecker", "Unexpected HTTP status $statusCode while checking for updates")
                    UpdateCheckState.Error("Could not check for updates (HTTP $statusCode).")
                }
            }
        } catch (e: Exception) {
            AppLogger.w("UpdateChecker", "Update check could not reach GitHub (${e.javaClass.simpleName})")
            UpdateCheckState.Error("Unable to reach GitHub. Check your internet connection and try again.")
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseLatestReleaseJson(jsonText: String): AppUpdateInfo? {
        val root = JSONObject(jsonText)
        if (root.optBoolean("draft", false)) return null

        val rawTag = root.optString("tag_name", "").trim()
        if (rawTag.isBlank()) return null

        val releaseTitle = root.optString("name", "").trim().ifBlank { rawTag }
        val releaseNotes = root.optString("body", "").trim()
        val htmlUrl = root.optString("html_url", "").trim().ifBlank { GITHUB_LATEST_RELEASE_PAGE_URL }

        var apkAssetName: String? = null
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkAssetName = name
                    break
                }
            }
        }

        val normalizedVersion = normalizeVersionTag(rawTag)
        return AppUpdateInfo(
            latestVersion = normalizedVersion,
            releaseTitle = releaseTitle,
            releaseNotes = releaseNotes,
            releasePageUrl = htmlUrl,
            apkAssetName = apkAssetName
        )
    }

    fun normalizeVersionTag(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V").trim()
    }

    /**
     * Semantic numeric comparison: returns true if [remoteVersion] is strictly newer than [currentVersion].
     * Examples: "v2.1" > "2.0", "2.0.1" > "2.0", "v2.10" > "2.2", "2.0" == "v2.0".
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseNumericSegments(remoteVersion)
        val currentParts = parseNumericSegments(currentVersion)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseNumericSegments(version: String): List<Int> {
        val cleaned = normalizeVersionTag(version)
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split('.').mapNotNull { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }

    /**
     * Opens the GitHub Releases download page safely in the user's browser or GitHub app.
     */
    fun openGitHubDownloadPage(context: Context, url: String = GITHUB_LATEST_RELEASE_PAGE_URL): Boolean {
        return runCatching {
            val safeUrl = if (url.startsWith("https://github.com/")) url else GITHUB_LATEST_RELEASE_PAGE_URL
            val intent = Intent(Intent.ACTION_VIEW, safeUrl.toUri()).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
