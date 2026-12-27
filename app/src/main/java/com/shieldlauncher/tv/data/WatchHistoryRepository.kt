package com.shieldlauncher.tv.data

import android.content.Context
import android.database.Cursor
import androidx.tvprovider.media.tv.TvContractCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WatchHistoryItem(
    val id: String,
    val packageName: String,
    val title: String,
    val subtitle: String?,
    val posterUri: String?,
    val intentUri: String,
    val progressFraction: Float?,
    val isWatchNext: Boolean,
    val sortKey: Long,
)

object WatchHistoryHelper {

    const val MAX_ITEMS_PER_APP: Int = 10

    fun computeProgressFraction(positionMillis: Long, durationMillis: Long): Float? {
        if (durationMillis <= 0L || positionMillis <= 0L) return null
        val fraction = positionMillis.toFloat() / durationMillis.toFloat()
        return fraction.coerceIn(0.02f, 1.0f)
    }

    /**
     * Groups items by packageName, prioritizing Watch Next programs (newest engagement first)
     * followed by Preview Programs (highest weight first), deduplicating by intentUri/title.
     */
    fun groupAndDeduplicate(
        items: List<WatchHistoryItem>,
        maxPerApp: Int = MAX_ITEMS_PER_APP,
    ): Map<String, List<WatchHistoryItem>> {
        if (items.isEmpty()) return emptyMap()

        val result = LinkedHashMap<String, List<WatchHistoryItem>>()
        val byPackage = items.groupBy { it.packageName }

        for ((pkg, pkgItems) in byPackage) {
            val sorted = pkgItems.sortedWith(
                compareByDescending<WatchHistoryItem> { it.isWatchNext }
                    .thenByDescending { it.sortKey },
            )
            val deduped = ArrayList<WatchHistoryItem>(minOf(sorted.size, maxPerApp))
            val seenKeys = HashSet<String>()

            for (item in sorted) {
                val dedupeKey = item.intentUri.ifBlank { item.title.lowercase() }
                if (seenKeys.add(dedupeKey)) {
                    deduped.add(item)
                    if (deduped.size >= maxPerApp) break
                }
            }
            if (deduped.isNotEmpty()) {
                result[pkg] = deduped
            }
        }
        return result
    }
}

class WatchHistoryRepository(
    private val context: Context,
) {
    private val contentResolver = context.contentResolver

    /**
     * Queries Android TV's WatchNextPrograms and PreviewPrograms safely.
     * Gracefully returns an empty map on missing EPG permissions, SecurityException, or empty rows.
     */
    suspend fun loadWatchHistoryByPackage(): Map<String, List<WatchHistoryItem>> =
        withContext(Dispatchers.IO) {
            val collected = mutableListOf<WatchHistoryItem>()
            collected += queryWatchNextPrograms()
            collected += queryPreviewPrograms()
            WatchHistoryHelper.groupAndDeduplicate(collected)
        }

    private fun queryWatchNextPrograms(): List<WatchHistoryItem> {
        val projection = arrayOf(
            TvContractCompat.WatchNextPrograms._ID,
            TvContractCompat.WatchNextPrograms.COLUMN_PACKAGE_NAME,
            TvContractCompat.WatchNextPrograms.COLUMN_TITLE,
            TvContractCompat.WatchNextPrograms.COLUMN_EPISODE_TITLE,
            TvContractCompat.WatchNextPrograms.COLUMN_POSTER_ART_URI,
            TvContractCompat.WatchNextPrograms.COLUMN_THUMBNAIL_URI,
            TvContractCompat.WatchNextPrograms.COLUMN_INTENT_URI,
            TvContractCompat.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
            TvContractCompat.WatchNextPrograms.COLUMN_DURATION_MILLIS,
            TvContractCompat.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
            TvContractCompat.WatchNextPrograms.COLUMN_BROWSABLE,
        )

        return runCatching {
            val items = mutableListOf<WatchHistoryItem>()
            contentResolver.query(
                TvContractCompat.WatchNextPrograms.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    parseWatchNextRow(cursor)?.let(items::add)
                }
            }
            items
        }.getOrDefault(emptyList())
    }

    private fun queryPreviewPrograms(): List<WatchHistoryItem> {
        val projection = arrayOf(
            TvContractCompat.PreviewPrograms._ID,
            TvContractCompat.PreviewPrograms.COLUMN_PACKAGE_NAME,
            TvContractCompat.PreviewPrograms.COLUMN_TITLE,
            TvContractCompat.PreviewPrograms.COLUMN_EPISODE_TITLE,
            TvContractCompat.PreviewPrograms.COLUMN_POSTER_ART_URI,
            TvContractCompat.PreviewPrograms.COLUMN_THUMBNAIL_URI,
            TvContractCompat.PreviewPrograms.COLUMN_INTENT_URI,
            TvContractCompat.PreviewPrograms.COLUMN_WEIGHT,
            TvContractCompat.PreviewPrograms.COLUMN_BROWSABLE,
        )

        return runCatching {
            val items = mutableListOf<WatchHistoryItem>()
            contentResolver.query(
                TvContractCompat.PreviewPrograms.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    parsePreviewRow(cursor)?.let(items::add)
                }
            }
            items
        }.getOrDefault(emptyList())
    }

    private fun parseWatchNextRow(cursor: Cursor): WatchHistoryItem? {
        if (!cursor.getBooleanOrTrue(TvContractCompat.WatchNextPrograms.COLUMN_BROWSABLE)) {
            return null
        }
        val pkg = cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_PACKAGE_NAME)
            ?.takeIf { it.isNotBlank() } ?: return null
        val intentUri = cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_INTENT_URI)
            ?.takeIf { it.isNotBlank() } ?: return null
        val title = cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_TITLE)
            ?.takeIf { it.isNotBlank() } ?: return null

        val id = cursor.getLongSafe(TvContractCompat.WatchNextPrograms._ID)
        val episodeTitle = cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_EPISODE_TITLE)
            ?.takeIf { it.isNotBlank() && it != title }
        val posterUri = cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_THUMBNAIL_URI)
            ?.takeIf { it.isNotBlank() }
            ?: cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_POSTER_ART_URI)
                ?.takeIf { it.isNotBlank() }
        val engagement = cursor.getLongSafe(
            TvContractCompat.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
        )
        val duration = cursor.getLongSafe(TvContractCompat.WatchNextPrograms.COLUMN_DURATION_MILLIS)
        val position = cursor.getLongSafe(
            TvContractCompat.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
        )

        return WatchHistoryItem(
            id = "wn_${pkg}_$id",
            packageName = pkg,
            title = title,
            subtitle = episodeTitle,
            posterUri = posterUri,
            intentUri = intentUri,
            progressFraction = WatchHistoryHelper.computeProgressFraction(position, duration),
            isWatchNext = true,
            sortKey = engagement,
        )
    }

    private fun parsePreviewRow(cursor: Cursor): WatchHistoryItem? {
        if (!cursor.getBooleanOrTrue(TvContractCompat.PreviewPrograms.COLUMN_BROWSABLE)) {
            return null
        }
        val pkg = cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_PACKAGE_NAME)
            ?.takeIf { it.isNotBlank() } ?: return null
        val intentUri = cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_INTENT_URI)
            ?.takeIf { it.isNotBlank() } ?: return null
        val title = cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_TITLE)
            ?.takeIf { it.isNotBlank() } ?: return null

        val id = cursor.getLongSafe(TvContractCompat.PreviewPrograms._ID)
        val episodeTitle = cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_EPISODE_TITLE)
            ?.takeIf { it.isNotBlank() && it != title }
        val posterUri = cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_THUMBNAIL_URI)
            ?.takeIf { it.isNotBlank() }
            ?: cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_POSTER_ART_URI)
                ?.takeIf { it.isNotBlank() }
        val weight = cursor.getLongSafe(TvContractCompat.PreviewPrograms.COLUMN_WEIGHT)

        return WatchHistoryItem(
            id = "pv_${pkg}_$id",
            packageName = pkg,
            title = title,
            subtitle = episodeTitle,
            posterUri = posterUri,
            intentUri = intentUri,
            progressFraction = null,
            isWatchNext = false,
            sortKey = weight,
        )
    }

    private fun Cursor.getStringSafe(columnName: String): String? {
        val idx = getColumnIndex(columnName)
        if (idx < 0 || isNull(idx)) return null
        return runCatching { getString(idx)?.trim() }.getOrNull()
    }

    private fun Cursor.getLongSafe(columnName: String): Long {
        val idx = getColumnIndex(columnName)
        if (idx < 0 || isNull(idx)) return 0L
        return runCatching { getLong(idx) }.getOrDefault(0L)
    }

    private fun Cursor.getBooleanOrTrue(columnName: String): Boolean {
        val idx = getColumnIndex(columnName)
        if (idx < 0 || isNull(idx)) return true
        return runCatching { getInt(idx) != 0 }.getOrDefault(true)
    }
}
