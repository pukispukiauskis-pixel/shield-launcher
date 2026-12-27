package com.shieldlauncher.tv.data

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.util.Log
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

data class WatchHistoryDiagnostics(
    val watchNextCount: Int = 0,
    val previewChannelsCount: Int = 0,
    val previewProgramsCount: Int = 0,
    val matchedAppsCount: Int = 0,
    val blockedByPermissions: Boolean = false,
    val errorSummary: String? = null,
) {
    fun formatStatusLine(): String {
        val total = watchNextCount + previewProgramsCount
        return when {
            blockedByPermissions && total == 0 ->
                "Blokuoja Android TV leidimai (ACCESS_ALL_EPG_DATA)"

            errorSummary != null && total == 0 ->
                "Klaida: $errorSummary"

            blockedByPermissions ->
                "Watch Next: $watchNextCount · Kanalai: $previewChannelsCount · Programos: $previewProgramsCount (ribota)"

            else ->
                "Watch Next: $watchNextCount · Kanalai: $previewChannelsCount · Programos: $previewProgramsCount ($matchedAppsCount prog.)"
        }
    }
}

data class WatchHistoryLoadResult(
    val itemsByPackage: Map<String, List<WatchHistoryItem>> = emptyMap(),
    val diagnostics: WatchHistoryDiagnostics = WatchHistoryDiagnostics(),
)

object WatchHistoryHelper {

    const val MAX_ITEMS_PER_APP: Int = 10

    fun normalizePackage(raw: String?): String? {
        return raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    }

    fun computeProgressFraction(positionMillis: Long, durationMillis: Long): Float? {
        if (durationMillis <= 0L || positionMillis <= 0L) return null
        val fraction = positionMillis.toFloat() / durationMillis.toFloat()
        return fraction.coerceIn(0.02f, 1.0f)
    }

    /**
     * Extracts a package name from an Android intent:// URI string (e.g., `;package=com.foo;` or `;component=com.foo/.Act;`).
     * Pure Kotlin so it is safe in both Android runtime and JVM unit tests.
     */
    fun extractPackageFromIntentUri(intentUri: String?): String? {
        if (intentUri.isNullOrBlank()) return null
        val pkgMatch = Regex("""(?:^|;)package=([A-Za-z0-9._]+)(?:;|$)""").find(intentUri)
        if (pkgMatch != null) return normalizePackage(pkgMatch.groupValues[1])

        val compMatch = Regex("""(?:^|;)component=([A-Za-z0-9._]+)/""").find(intentUri)
        if (compMatch != null) return normalizePackage(compMatch.groupValues[1])

        return null
    }

    /**
     * Groups items by normalized packageName, prioritizing Watch Next programs (newest engagement first)
     * followed by Preview Channel programs (highest weight first), deduplicating by intentUri/title.
     */
    fun groupAndDeduplicate(
        items: List<WatchHistoryItem>,
        maxPerApp: Int = MAX_ITEMS_PER_APP,
    ): Map<String, List<WatchHistoryItem>> {
        if (items.isEmpty()) return emptyMap()

        val result = LinkedHashMap<String, List<WatchHistoryItem>>()
        val byPackage = items.groupBy { normalizePackage(it.packageName) ?: it.packageName }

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

    private data class PreviewChannelMeta(
        val id: Long,
        val packageName: String,
        val displayName: String?,
        val appLinkIntentUri: String?,
    )

    private data class QueryOutcome<T>(
        val data: List<T>,
        val securityBlocked: Boolean = false,
        val error: String? = null,
    )

    /**
     * Queries Android TV's WatchNextPrograms, PreviewChannels (Channels table with TYPE_PREVIEW),
     * per-channel PreviewPrograms, and global PreviewPrograms safely.
     * Never crashes on SecurityException or restricted Shield TV provider access; reports diagnostics.
     */
    suspend fun loadWatchHistory(): WatchHistoryLoadResult = withContext(Dispatchers.IO) {
        val watchNextOutcome = queryWatchNextPrograms()
        val channelsOutcome = queryPreviewChannels()

        val channelPrograms = mutableListOf<WatchHistoryItem>()
        var previewProgramBlocked = false
        var previewProgramError: String? = null

        // 1. Query programs per PreviewChannel (most reliable on Android TV / Shield for YouTube, Kodi, Stremio, etc.)
        for (channel in channelsOutcome.data) {
            val perChannel = queryPreviewProgramsForChannel(channel)
            channelPrograms += perChannel.data
            if (perChannel.securityBlocked) previewProgramBlocked = true
            if (perChannel.error != null && previewProgramError == null) {
                previewProgramError = perChannel.error
            }
        }

        // 2. Also query global PreviewPrograms URI in case any apps expose rows directly without channel match
        val globalPreviewOutcome = queryGlobalPreviewPrograms(
            channelsById = channelsOutcome.data.associateBy { it.id },
        )
        channelPrograms += globalPreviewOutcome.data
        if (globalPreviewOutcome.securityBlocked) previewProgramBlocked = true
        if (globalPreviewOutcome.error != null && previewProgramError == null) {
            previewProgramError = globalPreviewOutcome.error
        }

        val allItems = watchNextOutcome.data + channelPrograms
        val grouped = WatchHistoryHelper.groupAndDeduplicate(allItems)

        val anyBlocked = watchNextOutcome.securityBlocked ||
            channelsOutcome.securityBlocked ||
            previewProgramBlocked

        val firstError = listOfNotNull(
            watchNextOutcome.error,
            channelsOutcome.error,
            previewProgramError,
        ).firstOrNull()

        val diagnostics = WatchHistoryDiagnostics(
            watchNextCount = watchNextOutcome.data.size,
            previewChannelsCount = channelsOutcome.data.size,
            previewProgramsCount = channelPrograms.size,
            matchedAppsCount = grouped.size,
            blockedByPermissions = anyBlocked,
            errorSummary = firstError,
        )

        Log.d(
            TAG,
            "WatchHistory load complete: ${diagnostics.formatStatusLine()} | packages=${grouped.keys}",
        )

        WatchHistoryLoadResult(
            itemsByPackage = grouped,
            diagnostics = diagnostics,
        )
    }

    private fun queryWatchNextPrograms(): QueryOutcome<WatchHistoryItem> {
        return try {
            val items = mutableListOf<WatchHistoryItem>()
            // Use null projection so provider-specific missing columns never cause IllegalArgumentException
            contentResolver.query(
                TvContractCompat.WatchNextPrograms.CONTENT_URI,
                null,
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    parseWatchNextRow(cursor)?.let(items::add)
                }
            }
            QueryOutcome(data = items)
        } catch (se: SecurityException) {
            Log.w(TAG, "WatchNextPrograms blocked by SecurityException: ${se.message}")
            QueryOutcome(data = emptyList(), securityBlocked = true, error = "SecurityException")
        } catch (t: Throwable) {
            Log.w(TAG, "WatchNextPrograms query failed: ${t.javaClass.simpleName}: ${t.message}")
            QueryOutcome(data = emptyList(), error = t.javaClass.simpleName)
        }
    }

    private fun queryPreviewChannels(): QueryOutcome<PreviewChannelMeta> {
        return try {
            val channels = mutableListOf<PreviewChannelMeta>()
            contentResolver.query(
                TvContractCompat.Channels.CONTENT_URI,
                null,
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val type = cursor.getStringSafe(TvContractCompat.Channels.COLUMN_TYPE)
                    // Prefer preview channels; if type is null on custom ROMs, still accept if browsable & has package
                    val isPreview = type == null ||
                        type == TvContractCompat.Channels.TYPE_PREVIEW
                    if (!isPreview) continue

                    val id = cursor.getLongSafe(TvContractCompat.Channels._ID)
                    if (id <= 0L) continue

                    val appLink = cursor.getStringSafe(TvContractCompat.Channels.COLUMN_APP_LINK_INTENT_URI)
                    val pkg = WatchHistoryHelper.normalizePackage(
                        cursor.getStringSafe(TvContractCompat.Channels.COLUMN_PACKAGE_NAME),
                    ) ?: resolvePackageFromIntent(appLink)
                        ?: continue

                    channels.add(
                        PreviewChannelMeta(
                            id = id,
                            packageName = pkg,
                            displayName = cursor.getStringSafe(TvContractCompat.Channels.COLUMN_DISPLAY_NAME),
                            appLinkIntentUri = appLink,
                        ),
                    )
                }
            }
            QueryOutcome(data = channels)
        } catch (se: SecurityException) {
            Log.w(TAG, "PreviewChannels blocked by SecurityException: ${se.message}")
            QueryOutcome(data = emptyList(), securityBlocked = true, error = "SecurityException")
        } catch (t: Throwable) {
            Log.w(TAG, "PreviewChannels query failed: ${t.javaClass.simpleName}: ${t.message}")
            QueryOutcome(data = emptyList(), error = t.javaClass.simpleName)
        }
    }

    private fun queryPreviewProgramsForChannel(channel: PreviewChannelMeta): QueryOutcome<WatchHistoryItem> {
        return try {
            val uri = TvContractCompat.buildPreviewProgramsUriForChannel(channel.id)
            val items = mutableListOf<WatchHistoryItem>()
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    parsePreviewRow(
                        cursor = cursor,
                        fallbackPackage = channel.packageName,
                        fallbackIntentUri = channel.appLinkIntentUri,
                    )?.let(items::add)
                }
            }
            QueryOutcome(data = items)
        } catch (se: SecurityException) {
            Log.w(TAG, "PreviewPrograms(channel=${channel.id}) SecurityException: ${se.message}")
            QueryOutcome(data = emptyList(), securityBlocked = true, error = "SecurityException")
        } catch (t: Throwable) {
            Log.w(TAG, "PreviewPrograms(channel=${channel.id}) failed: ${t.javaClass.simpleName}")
            QueryOutcome(data = emptyList(), error = t.javaClass.simpleName)
        }
    }

    private fun queryGlobalPreviewPrograms(
        channelsById: Map<Long, PreviewChannelMeta>,
    ): QueryOutcome<WatchHistoryItem> {
        return try {
            val items = mutableListOf<WatchHistoryItem>()
            contentResolver.query(
                TvContractCompat.PreviewPrograms.CONTENT_URI,
                null,
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val channelId = cursor.getLongSafe(TvContractCompat.PreviewPrograms.COLUMN_CHANNEL_ID)
                    val channel = channelsById[channelId]
                    parsePreviewRow(
                        cursor = cursor,
                        fallbackPackage = channel?.packageName,
                        fallbackIntentUri = channel?.appLinkIntentUri,
                    )?.let(items::add)
                }
            }
            QueryOutcome(data = items)
        } catch (se: SecurityException) {
            Log.w(TAG, "Global PreviewPrograms blocked by SecurityException: ${se.message}")
            QueryOutcome(data = emptyList(), securityBlocked = true, error = "SecurityException")
        } catch (t: Throwable) {
            Log.w(TAG, "Global PreviewPrograms query failed: ${t.javaClass.simpleName}")
            QueryOutcome(data = emptyList(), error = t.javaClass.simpleName)
        }
    }

    private fun parseWatchNextRow(cursor: Cursor): WatchHistoryItem? {
        if (!cursor.getBooleanOrTrue(TvContractCompat.WatchNextPrograms.COLUMN_BROWSABLE)) {
            return null
        }
        val intentUri = cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_INTENT_URI)
            ?.takeIf { it.isNotBlank() } ?: return null
        val pkg = WatchHistoryHelper.normalizePackage(
            cursor.getStringSafe(TvContractCompat.WatchNextPrograms.COLUMN_PACKAGE_NAME),
        ) ?: resolvePackageFromIntent(intentUri)
            ?: return null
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

    private fun parsePreviewRow(
        cursor: Cursor,
        fallbackPackage: String?,
        fallbackIntentUri: String?,
    ): WatchHistoryItem? {
        if (!cursor.getBooleanOrTrue(TvContractCompat.PreviewPrograms.COLUMN_BROWSABLE)) {
            return null
        }
        val intentUri = cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_INTENT_URI)
            ?.takeIf { it.isNotBlank() }
            ?: fallbackIntentUri?.takeIf { it.isNotBlank() }
            ?: return null
        val pkg = WatchHistoryHelper.normalizePackage(
            cursor.getStringSafe(TvContractCompat.PreviewPrograms.COLUMN_PACKAGE_NAME),
        ) ?: WatchHistoryHelper.normalizePackage(fallbackPackage)
            ?: resolvePackageFromIntent(intentUri)
            ?: return null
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

    private fun resolvePackageFromIntent(intentUri: String?): String? {
        if (intentUri.isNullOrBlank()) return null
        WatchHistoryHelper.extractPackageFromIntentUri(intentUri)?.let { return it }
        return runCatching {
            val parsed = Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME)
            WatchHistoryHelper.normalizePackage(parsed.`package` ?: parsed.component?.packageName)
                ?: run {
                    val resolved = context.packageManager.resolveActivity(parsed, 0)
                    WatchHistoryHelper.normalizePackage(resolved?.activityInfo?.packageName)
                }
        }.getOrNull() ?: runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(intentUri))
            val resolved = context.packageManager.resolveActivity(viewIntent, 0)
            WatchHistoryHelper.normalizePackage(resolved?.activityInfo?.packageName)
        }.getOrNull()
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

    companion object {
        private const val TAG = "ShieldWatchHistory"
    }
}
