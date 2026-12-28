package com.shieldlauncher.tv.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale

data class MediaHistoryItem(
    val id: String,
    val packageName: String,
    val title: String,
    val subtitle: String?,
    val thumbPath: String?,
    val artUri: String?,
    val timestampMs: Long,
    val mediaId: String? = null,
    val mediaUri: String? = null,
)

data class MediaHistoryStatus(
    val hasNotificationAccess: Boolean = false,
    val totalItems: Int = 0,
    val appsWithHistory: Int = 0,
) {
    fun formatStatusLine(): String {
        return if (hasNotificationAccess) {
            "Aktyvuota · $totalItems įrašų ($appsWithHistory prog.)"
        } else {
            "Reikalingas leidimas (Notification Access)"
        }
    }
}

object MediaHistoryBus {
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun notifyChanged() {
        _revision.value = _revision.value + 1L
    }
}

sealed interface MediaLaunchPlan {
    data class DeepLink(val uri: String) : MediaLaunchPlan
    data class YouTubeTitleSearch(val query: String, val searchUrl: String) : MediaLaunchPlan
    data object AppMainLaunch : MediaLaunchPlan
}

object MediaHistoryLogic {

    const val MAX_ITEMS_PER_APP: Int = 6

    private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

    fun normalizePackage(raw: String?): String? {
        return raw?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
    }

    fun isYouTubeFamilyPackage(packageName: String?): Boolean {
        val norm = normalizePackage(packageName) ?: return false
        return norm.contains("youtube") ||
            norm.contains("smarttube") ||
            norm.contains("teamsmart") ||
            norm.contains("liskovsoft") ||
            norm.contains("vanced") ||
            norm.contains("newpipe") ||
            norm.contains("tizentube")
    }

    fun isYouTubeSearchFallbackPackage(packageName: String?): Boolean {
        val norm = normalizePackage(packageName) ?: return false
        return norm.contains("smarttube") ||
            norm.contains("teamsmart") ||
            norm.contains("liskovsoft") ||
            norm.contains("youtube")
    }

    /**
     * Best-effort deep-link URI resolution for a recorded [MediaHistoryItem]:
     * 1. Explicit `mediaUri` if captured from MediaMetadata.
     * 2. YouTube watch URL if `mediaId` is a valid 11-char YouTube video ID on a YouTube/SmartTube package.
     * 3. Otherwise null.
     */
    fun resolveDeepLinkUri(item: MediaHistoryItem): String? {
        val explicitUri = item.mediaUri?.trim()?.takeIf { it.contains(":") && it.length > 4 }
        if (explicitUri != null) return explicitUri

        val id = item.mediaId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (isYouTubeFamilyPackage(item.packageName) && YOUTUBE_ID_REGEX.matches(id)) {
            return "https://www.youtube.com/watch?v=$id"
        }
        return null
    }

    /**
     * Resolves the launch strategy for a history item:
     * 1. Direct deep link (`mediaUri` or 11-char YouTube `mediaId`).
     * 2. Title-search fallback for SmartTube / YouTube packages when no URI/ID was captured.
     * 3. Standard app main Leanback/launch intent.
     */
    fun resolveLaunchPlan(item: MediaHistoryItem): MediaLaunchPlan {
        val deepLink = resolveDeepLinkUri(item)
        if (deepLink != null) {
            return MediaLaunchPlan.DeepLink(deepLink)
        }
        val cleanTitle = item.title.trim()
        if (cleanTitle.isNotEmpty() && isYouTubeSearchFallbackPackage(item.packageName)) {
            val encoded = URLEncoder.encode(cleanTitle, "UTF-8").replace("+", "%20")
            return MediaLaunchPlan.YouTubeTitleSearch(
                query = cleanTitle,
                searchUrl = "https://www.youtube.com/results?search_query=$encoded",
            )
        }
        return MediaLaunchPlan.AppMainLaunch
    }

    /**
     * Returns ONLY the recorded history items belonging to [packageName],
     * sorted most-recent first and capped at [maxPerApp] (default 6).
     */
    fun historyForPackage(
        byPackage: Map<String, List<MediaHistoryItem>>,
        packageName: String?,
        maxPerApp: Int = MAX_ITEMS_PER_APP,
    ): List<MediaHistoryItem> {
        val norm = normalizePackage(packageName) ?: return emptyList()
        return byPackage[norm]
            .orEmpty()
            .sortedByDescending { it.timestampMs }
            .take(maxPerApp)
    }

    fun buildItemId(packageName: String, title: String): String {
        val normPkg = normalizePackage(packageName) ?: packageName
        val titleHash = title.trim().lowercase(Locale.ROOT).hashCode().toUInt().toString(16)
        return "${normPkg}_$titleHash"
    }

    /**
     * Inserts or updates [incoming] at the front of [existing], deduplicating by case-insensitive title.
     * Preserves previously cached artwork if [incoming] does not include new artwork.
     * Caps the list at [maxPerApp] and returns both the kept items and pruned items (for thumbnail cleanup).
     */
    fun upsertAndPrune(
        existing: List<MediaHistoryItem>,
        incoming: MediaHistoryItem,
        maxPerApp: Int = MAX_ITEMS_PER_APP,
    ): Pair<List<MediaHistoryItem>, List<MediaHistoryItem>> {
        val incomingKey = incoming.title.trim().lowercase(Locale.ROOT)
        val priorMatch = existing.firstOrNull { it.title.trim().lowercase(Locale.ROOT) == incomingKey }

        val merged = incoming.copy(
            subtitle = incoming.subtitle?.takeIf { it.isNotBlank() } ?: priorMatch?.subtitle,
            thumbPath = incoming.thumbPath?.takeIf { it.isNotBlank() } ?: priorMatch?.thumbPath,
            artUri = incoming.artUri?.takeIf { it.isNotBlank() } ?: priorMatch?.artUri,
            mediaId = incoming.mediaId?.takeIf { it.isNotBlank() } ?: priorMatch?.mediaId,
            mediaUri = incoming.mediaUri?.takeIf { it.isNotBlank() } ?: priorMatch?.mediaUri,
        )

        val remaining = existing.filterNot { it.title.trim().lowercase(Locale.ROOT) == incomingKey }
        val combined = listOf(merged) + remaining
        val kept = combined.take(maxPerApp)
        val pruned = combined.drop(maxPerApp)
        return kept to pruned
    }

    fun serialize(byPackage: Map<String, List<MediaHistoryItem>>): String {
        val root = JSONObject()
        for ((pkg, list) in byPackage) {
            val arr = JSONArray()
            for (item in list) {
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("pkg", item.packageName)
                        .put("title", item.title)
                        .put("subtitle", item.subtitle ?: JSONObject.NULL)
                        .put("thumbPath", item.thumbPath ?: JSONObject.NULL)
                        .put("artUri", item.artUri ?: JSONObject.NULL)
                        .put("ts", item.timestampMs)
                        .put("mediaId", item.mediaId ?: JSONObject.NULL)
                        .put("mediaUri", item.mediaUri ?: JSONObject.NULL),
                )
            }
            root.put(pkg, arr)
        }
        return root.toString()
    }

    fun deserialize(rawJson: String?): Map<String, List<MediaHistoryItem>> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, List<MediaHistoryItem>>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val pkg = normalizePackage(keys.next()) ?: continue
            val arr = root.optJSONArray(pkg) ?: continue
            val list = ArrayList<MediaHistoryItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                if (title.isEmpty()) continue
                val id = obj.optString("id", "").ifBlank { buildItemId(pkg, title) }
                val subtitle = obj.optString("subtitle", "").takeIf { it.isNotBlank() && it != "null" }
                val thumbPath = obj.optString("thumbPath", "").takeIf { it.isNotBlank() && it != "null" }
                val artUri = obj.optString("artUri", "").takeIf { it.isNotBlank() && it != "null" }
                val ts = obj.optLong("ts", 0L)
                val mediaId = obj.optString("mediaId", "").takeIf { it.isNotBlank() && it != "null" }
                val mediaUri = obj.optString("mediaUri", "").takeIf { it.isNotBlank() && it != "null" }
                list.add(
                    MediaHistoryItem(
                        id = id,
                        packageName = pkg,
                        title = title,
                        subtitle = subtitle,
                        thumbPath = thumbPath,
                        artUri = artUri,
                        timestampMs = ts,
                        mediaId = mediaId,
                        mediaUri = mediaUri,
                    ),
                )
            }
            if (list.isNotEmpty()) {
                result[pkg] = list.take(MAX_ITEMS_PER_APP)
            }
        }
        return result
    }
}

class MediaHistoryStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val thumbsDir: File = File(appContext.filesDir, THUMBS_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    @Synchronized
    fun recordPlayback(
        packageName: String,
        title: String,
        subtitle: String?,
        artBitmap: Bitmap?,
        artUri: String?,
        mediaId: String? = null,
        mediaUri: String? = null,
        timestampMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val normPkg = MediaHistoryLogic.normalizePackage(packageName) ?: return false
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return false

        val cleanSubtitle = subtitle?.trim()?.takeIf { it.isNotEmpty() && !it.equals(cleanTitle, ignoreCase = true) }
        val itemId = MediaHistoryLogic.buildItemId(normPkg, cleanTitle)

        val savedThumbPath = artBitmap?.let { bmp -> saveThumbnail(itemId, bmp) }

        val currentMap = loadAllByPackage().toMutableMap()
        val existingList = currentMap[normPkg].orEmpty()

        val incoming = MediaHistoryItem(
            id = itemId,
            packageName = normPkg,
            title = cleanTitle,
            subtitle = cleanSubtitle,
            thumbPath = savedThumbPath,
            artUri = artUri?.trim()?.takeIf { it.isNotEmpty() },
            timestampMs = timestampMs,
            mediaId = mediaId?.trim()?.takeIf { it.isNotEmpty() },
            mediaUri = mediaUri?.trim()?.takeIf { it.isNotEmpty() },
        )

        val (kept, pruned) = MediaHistoryLogic.upsertAndPrune(existingList, incoming)
        currentMap[normPkg] = kept

        // Remove pruned thumbnail files to keep Shield storage tidy
        val keptThumbs = kept.mapNotNullTo(HashSet()) { it.thumbPath }
        for (old in pruned) {
            val path = old.thumbPath
            if (!path.isNullOrBlank() && path !in keptThumbs) {
                runCatching { File(path).delete() }
            }
        }

        prefs.edit()
            .putString(KEY_HISTORY_JSON, MediaHistoryLogic.serialize(currentMap))
            .apply()

        MediaHistoryBus.notifyChanged()
        return true
    }

    @Synchronized
    fun clearAllHistory() {
        prefs.edit().remove(KEY_HISTORY_JSON).apply()
        runCatching {
            thumbsDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    runCatching { file.delete() }
                }
            }
        }
        MediaHistoryBus.notifyChanged()
    }

    @Synchronized
    fun loadAllByPackage(): Map<String, List<MediaHistoryItem>> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null)
        return MediaHistoryLogic.deserialize(raw)
    }

    fun buildStatus(): MediaHistoryStatus {
        val all = loadAllByPackage()
        val total = all.values.sumOf { it.size }
        return MediaHistoryStatus(
            hasNotificationAccess = isNotificationAccessGranted(appContext),
            totalItems = total,
            appsWithHistory = all.size,
        )
    }

    private fun saveThumbnail(itemId: String, source: Bitmap): String? {
        return runCatching {
            if (!thumbsDir.exists()) thumbsDir.mkdirs()
            val safeName = itemId.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".jpg"
            val outFile = File(thumbsDir, safeName)

            val maxW = 384
            val maxH = 216
            val scaled: Bitmap = if (source.width > maxW || source.height > maxH) {
                val ratio = minOf(maxW.toFloat() / source.width, maxH.toFloat() / source.height)
                val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                source
            }

            FileOutputStream(outFile).use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                stream.flush()
            }
            if (scaled !== source) {
                scaled.recycle()
            }
            outFile.absolutePath
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "shield_media_history_prefs"
        private const val KEY_HISTORY_JSON = "media_history_json"
        private const val THUMBS_DIR_NAME = "history_thumbs"

        fun listenerComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, MediaHistoryListenerService::class.java)
        }

        fun adbAllowListenerCommand(context: Context): String {
            return "adb shell cmd notification allow_listener ${listenerComponentName(context).flattenToString()}"
        }

        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledByCompat = runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }.getOrDefault(false)
            if (enabledByCompat) return true

            val flat = runCatching {
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            }.getOrNull().orEmpty()
            val target = listenerComponentName(context).flattenToString()
            return flat.contains(target, ignoreCase = true) ||
                flat.contains(context.packageName, ignoreCase = true)
        }
    }
}
