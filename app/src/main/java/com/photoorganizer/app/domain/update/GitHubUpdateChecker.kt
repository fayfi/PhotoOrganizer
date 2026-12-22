package com.photoorganizer.app.domain.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val htmlUrl: String,
    val downloadUrl: String,
    val hasDirectApkAsset: Boolean
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val currentVersion: String,
        val release: ReleaseInfo
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestTag: String
    ) : UpdateCheckResult

    data class Error(
        val message: String
    ) : UpdateCheckResult
}

object SemVerComparator {

    data class ParsedSemVer(
        val parts: List<Int>,
        val preRelease: String?
    )

    fun parse(raw: String): ParsedSemVer {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val withoutBuild = cleaned.substringBefore('+')
        val coreStr = withoutBuild.substringBefore('-')
        val preRelease = if ('-' in withoutBuild) {
            withoutBuild.substringAfter('-').trim().ifEmpty { null }
        } else {
            null
        }
        val parts = coreStr
            .split('.')
            .mapNotNull { seg -> Regex("""^\d+""").find(seg.trim())?.value?.toIntOrNull() }
            .ifEmpty { listOf(0) }
        return ParsedSemVer(parts = parts, preRelease = preRelease)
    }

    /**
     * Compares two semantic version strings (ignoring optional leading 'v'/'V').
     * Returns negative if [a] < [b], 0 if equal, positive if [a] > [b].
     */
    fun compare(a: String, b: String): Int {
        val va = parse(a)
        val vb = parse(b)
        val maxLen = maxOf(va.parts.size, vb.parts.size)
        for (i in 0 until maxLen) {
            val pa = va.parts.getOrElse(i) { 0 }
            val pb = vb.parts.getOrElse(i) { 0 }
            if (pa != pb) return pa.compareTo(pb)
        }
        // Stable release (preRelease == null) > pre-release (e.g., 1.2.0 > 1.2.0-rc1)
        val preA = va.preRelease
        val preB = vb.preRelease
        return when {
            preA == null && preB == null -> 0
            preA == null -> 1
            preB == null -> -1
            else -> comparePreRelease(preA, preB)
        }
    }

    fun isRemoteNewer(currentVersion: String, remoteVersion: String): Boolean =
        compare(remoteVersion, currentVersion) > 0

    private fun comparePreRelease(a: String, b: String): Int {
        val segA = a.split('.')
        val segB = b.split('.')
        val maxLen = maxOf(segA.size, segB.size)
        for (i in 0 until maxLen) {
            val sa = segA.getOrNull(i) ?: return -1
            val sb = segB.getOrNull(i) ?: return 1
            val na = sa.toIntOrNull()
            val nb = sb.toIntOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                else -> sa.compareTo(sb, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}

class GitHubUpdateChecker(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
    private val latestReleaseUrl: String = DEFAULT_LATEST_RELEASE_URL
) {

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(latestReleaseUrl)
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "PhotoOrganizer-Android/$currentVersion")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    return@use UpdateCheckResult.UpToDate(
                        currentVersion = currentVersion,
                        latestTag = "v$currentVersion"
                    )
                }
                if (!resp.isSuccessful) {
                    return@use UpdateCheckResult.Error("检查更新失败（HTTP ${resp.code}），请稍后重试")
                }
                evaluateRelease(currentVersion, body)
            }
        }.getOrElse { err ->
            val detail = err.message?.trim()?.take(80).orEmpty()
            UpdateCheckResult.Error(
                if (detail.isNotEmpty()) "网络连接异常：$detail" else "无法连接 GitHub，请检查网络后重试"
            )
        }
    }

    companion object {
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/fayfi/PhotoOrganizer/releases/latest"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun parseReleaseJson(rawJson: String): ReleaseInfo? {
            if (rawJson.isBlank()) return null
            val obj = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject
                ?: return null

            val tagName = (obj["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val htmlUrl = (obj["html_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (tagName.isEmpty() || htmlUrl.isEmpty()) return null

            val releaseName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: tagName
            val changelog = (obj["body"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

            val assets = obj["assets"] as? JsonArray
            var releaseApkUrl: String? = null
            var anyApkUrl: String? = null

            if (assets != null) {
                for (elem in assets) {
                    val assetObj = elem as? JsonObject ?: continue
                    val assetName = (assetObj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val downloadUrl = (assetObj["browser_download_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    if (downloadUrl.isEmpty()) continue
                    val lowerName = assetName.lowercase()
                    val lowerUrl = downloadUrl.lowercase()
                    if (lowerName.endsWith(".apk") || lowerUrl.endsWith(".apk")) {
                        if (anyApkUrl == null) anyApkUrl = downloadUrl
                        if (releaseApkUrl == null && (lowerName.endsWith("-release.apk") || lowerName.contains("release"))) {
                            releaseApkUrl = downloadUrl
                        }
                    }
                }
            }

            val preferredDownloadUrl = releaseApkUrl ?: anyApkUrl ?: htmlUrl
            val hasDirectApk = (releaseApkUrl ?: anyApkUrl) != null

            return ReleaseInfo(
                tagName = tagName,
                releaseName = releaseName,
                changelog = changelog,
                htmlUrl = htmlUrl,
                downloadUrl = preferredDownloadUrl,
                hasDirectApkAsset = hasDirectApk
            )
        }

        fun evaluateRelease(currentVersion: String, rawJson: String): UpdateCheckResult {
            val info = parseReleaseJson(rawJson)
                ?: return UpdateCheckResult.Error("版本信息解析失败，请稍后重试")
            return if (SemVerComparator.isRemoteNewer(currentVersion, info.tagName)) {
                UpdateCheckResult.UpdateAvailable(
                    currentVersion = currentVersion,
                    release = info
                )
            } else {
                UpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestTag = info.tagName
                )
            }
        }
    }
}
