package com.shieldlauncher.tv.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Monitors active Android TV MediaSessions (YouTube, Kodi, Stremio, IPTV players, etc.)
 * via NotificationListenerService + MediaSessionManager, recording non-empty MediaMetadata
 * locally into [MediaHistoryStore] (last 6 unique titles per app + cached thumbnails).
 */
class MediaHistoryListenerService : NotificationListenerService() {

    private lateinit var store: MediaHistoryStore
    private var mediaSessionManager: MediaSessionManager? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val trackedControllers =
        LinkedHashMap<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            syncControllers(controllers.orEmpty())
        }

    override fun onCreate() {
        super.onCreate()
        store = MediaHistoryStore(applicationContext)
        mediaSessionManager =
            getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        attachSessionListener()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        attachSessionListener()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        detachSessionListener()
    }

    override fun onDestroy() {
        detachSessionListener()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun attachSessionListener() {
        val manager = mediaSessionManager ?: return
        val component = ComponentName(this, MediaHistoryListenerService::class.java)
        try {
            manager.removeOnActiveSessionsChangedListener(activeSessionsListener)
            manager.addOnActiveSessionsChangedListener(activeSessionsListener, component)
            val active = manager.getActiveSessions(component)
            syncControllers(active)
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification Access not granted yet: ${se.message}")
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to attach MediaSession listener: ${t.javaClass.simpleName}")
        }
    }

    private fun detachSessionListener() {
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
        }
        synchronized(trackedControllers) {
            for ((controller, callback) in trackedControllers.values) {
                runCatching { controller.unregisterCallback(callback) }
            }
            trackedControllers.clear()
        }
    }

    private fun syncControllers(controllers: List<MediaController>) {
        synchronized(trackedControllers) {
            val activeTokens = controllers.mapTo(HashSet()) { it.sessionToken }

            // Unregister gone sessions
            val iterator = trackedControllers.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key !in activeTokens) {
                    runCatching { entry.value.first.unregisterCallback(entry.value.second) }
                    iterator.remove()
                }
            }

            // Register newly active sessions
            for (controller in controllers) {
                val pkg = controller.packageName ?: continue
                if (pkg == packageName) continue

                val token = controller.sessionToken
                if (!trackedControllers.containsKey(token)) {
                    val callback = object : MediaController.Callback() {
                        override fun onMetadataChanged(metadata: MediaMetadata?) {
                            captureMetadata(pkg, metadata)
                        }

                        override fun onPlaybackStateChanged(state: PlaybackState?) {
                            val activeState = state?.state
                            if (activeState == PlaybackState.STATE_PLAYING ||
                                activeState == PlaybackState.STATE_BUFFERING ||
                                activeState == PlaybackState.STATE_PAUSED
                            ) {
                                captureMetadata(pkg, controller.metadata)
                            }
                        }
                    }
                    runCatching {
                        controller.registerCallback(callback)
                        trackedControllers[token] = controller to callback
                    }
                }

                // Immediately capture current metadata if already populated
                captureMetadata(pkg, controller.metadata)
            }
        }
    }

    private fun captureMetadata(pkg: String, metadata: MediaMetadata?) {
        if (metadata == null) return
        val extracted = extractMetadata(metadata) ?: return
        serviceScope.launch {
            store.recordPlayback(
                packageName = pkg,
                title = extracted.title,
                subtitle = extracted.subtitle,
                artBitmap = extracted.artBitmap,
                artUri = extracted.artUri,
                mediaId = extracted.mediaId,
                mediaUri = extracted.mediaUri,
            )
        }
    }

    companion object {
        private const val TAG = "ShieldMediaHistory"

        data class ExtractedMetadata(
            val title: String,
            val subtitle: String?,
            val artBitmap: Bitmap?,
            val artUri: String?,
            val mediaId: String?,
            val mediaUri: String?,
        )

        fun extractMetadata(metadata: MediaMetadata): ExtractedMetadata? {
            val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                ?: return null

            val subtitle = listOf(
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM,
            ).firstNotNullOfOrNull { key ->
                metadata.getString(key)?.trim()?.takeIf { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
            }

            val artBitmap: Bitmap? = runCatching {
                metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            }.getOrNull()

            val artUri: String? = listOf(
                MediaMetadata.METADATA_KEY_ART_URI,
                MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
            ).firstNotNullOfOrNull { key ->
                metadata.getString(key)?.trim()?.takeIf { it.isNotEmpty() }
            }

            val mediaId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val mediaUri = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_URI)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            return ExtractedMetadata(
                title = title,
                subtitle = subtitle,
                artBitmap = artBitmap,
                artUri = artUri,
                mediaId = mediaId,
                mediaUri = mediaUri,
            )
        }

        /**
         * Best-effort snapshot poll of active sessions when the launcher resumes.
         * Safely ignores SecurityException if Notification Access is not granted.
         */
        fun snapshotActiveSessions(context: Context, store: MediaHistoryStore) {
            if (!MediaHistoryStore.isNotificationAccessGranted(context)) return
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return
            val component = MediaHistoryStore.listenerComponentName(context)
            runCatching {
                val active = manager.getActiveSessions(component)
                for (controller in active) {
                    val pkg = controller.packageName ?: continue
                    if (pkg == context.packageName) continue
                    val extracted = controller.metadata?.let(::extractMetadata) ?: continue
                    store.recordPlayback(
                        packageName = pkg,
                        title = extracted.title,
                        subtitle = extracted.subtitle,
                        artBitmap = extracted.artBitmap,
                        artUri = extracted.artUri,
                        mediaId = extracted.mediaId,
                        mediaUri = extracted.mediaUri,
                    )
                }
            }
        }
    }
}
