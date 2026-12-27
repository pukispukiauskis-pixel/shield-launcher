package com.shieldlauncher.tv.update

import org.json.JSONObject

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
)

object VersionComparator {

    /**
     * Returns true if [remoteTag] represents a strictly newer semantic version than [currentVersion].
     * Handles leading 'v'/'V' prefixes and '-debug' / prerelease suffixes.
     */
    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        val remote = parse(remoteTag)
        val current = parse(currentVersion)

        val maxLen = maxOf(remote.numbers.size, current.numbers.size)
        for (i in 0 until maxLen) {
            val r = remote.numbers.getOrElse(i) { 0 }
            val c = current.numbers.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        // Same numeric version: a stable release (no prerelease tag) is newer than a prerelease/debug build
        return remote.preRelease == null && current.preRelease != null
    }

    private data class ParsedVersion(
        val numbers: List<Int>,
        val preRelease: String?,
    )

    private fun parse(raw: String): ParsedVersion {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val core = cleaned.substringBefore("-").substringBefore("+")
        val preRelease = cleaned.substringAfter("-", "").takeIf { it.isNotBlank() }
        val numbers = core.split(".").map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
        return ParsedVersion(numbers = numbers, preRelease = preRelease)
    }
}

object GitHubReleaseParser {

    fun parseLatestRelease(jsonBody: String): ReleaseInfo? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        if (root.optBoolean("draft", false)) return null

        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null

        val assets = root.optJSONArray("assets") ?: return null
        var chosenAsset: JSONObject? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val downloadUrl = asset.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                chosenAsset = asset
                if (name.contains("release", ignoreCase = true)) {
                    break
                }
            }
        }

        val apkAsset = chosenAsset ?: return null
        val versionName = tagName.removePrefix("v").removePrefix("V")

        return ReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            title = root.optString("name", tagName).ifBlank { tagName },
            releaseNotes = root.optString("body", "").trim(),
            htmlUrl = root.optString("html_url", ""),
            apkName = apkAsset.optString("name", "shield-launcher.apk"),
            apkDownloadUrl = apkAsset.optString("browser_download_url", ""),
            apkSizeBytes = apkAsset.optLong("size", -1L),
        )
    }
}
