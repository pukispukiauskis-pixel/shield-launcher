package com.shieldlauncher.tv.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.LayoutInflater
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.shieldlauncher.tv.R
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.data.DynamicWallpaperLogic
import com.shieldlauncher.tv.data.ExternalWallpaperRef
import com.shieldlauncher.tv.data.WallpaperCatalog
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class VideoSourceSpec(
    val uri: Uri,
    val reloadKey: String,
    val isBuiltInFallback: Boolean,
)

private sealed interface StaticImageLoadState {
    data object Loading : StaticImageLoadState
    data class Loaded(val bitmap: ImageBitmap) : StaticImageLoadState
    data object Failed : StaticImageLoadState
}

/**
 * 4K OLED full-screen background renderer supporting:
 * - Dynamic 12-month + sunrise/sunset + weather local `.mp4` / static image (`ExternalWallpaperRef`).
 * - [BackgroundMode.DEFAULT_VIDEO]: Bundled `asset:///wallpapers/<file>` MP4 via Media3 ExoPlayer.
 * - [BackgroundMode.UPLOADED_FILE]: Browser-uploaded MP4 (ExoPlayer) or JPG/PNG (`filesDir/wallpapers/`).
 * - [BackgroundMode.PURE_BLACK]: True #000000 OLED black.
 * - [BackgroundMode.CUSTOM_URI]: Shield storage document picker image/GIF via native ImageDecoder.
 *
 * Stability & hardware decoder policy:
 * - `handleAudioFocus = false` so audio from Kodi, Stremio, YouTube, or Tidal is never stolen.
 * - Smooth mute/unmute volume animation (`0f <-> 1f`) without reloading or stuttering playback.
 * - `ON_PAUSE`: immediately mutes (`volume = 0f`) and pauses playback.
 * - `ON_STOP`: calls `stop()` and `clearMediaItems()` to fully release the Tegra X1+ 4K MediaCodec
 *   and audio pipeline while other apps run; re-prepares cleanly on `ON_START` / `ON_RESUME`.
 * - Reload keys include `lastModified` and `sizeBytes` so same-path SMB overwrites reload immediately.
 * - Any ExoPlayer playback error or static image decode failure falls back cleanly to the built-in default MP4.
 */
@Composable
fun WallpaperBackground(
    selection: BackgroundSelection,
    isMuted: Boolean,
    forcePauseVideo: Boolean,
    dynamicWallpaperRef: ExternalWallpaperRef? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isPlaybackAllowed = isResumed && !forcePauseVideo
    val activeDynamicRef = dynamicWallpaperRef?.takeIf { it.file.isFile }

    val fallbackVideoSource = remember(selection.assetFileName) {
        val uri = WallpaperCatalog.buildAssetUri(selection.assetFileName)
        VideoSourceSpec(
            uri = uri,
            reloadKey = "asset|${uri}",
            isBuiltInFallback = true,
        )
    }

    // Resolve uploaded file snapshot (with lastModified + sizeBytes for overwrite detection)
    val uploadedFileRef: ExternalWallpaperRef? = remember(
        context,
        selection.mode,
        selection.uploadedFileName,
    ) {
        if (selection.mode != BackgroundMode.UPLOADED_FILE) return@remember null
        val file = selection.uploadedFileName?.let { WallpaperCatalog.getUploadedFile(context, it) }
            ?: return@remember null
        ExternalWallpaperRef.fromFile(file)
    }

    // Resolve primary video source when the selected source is a video
    val primaryVideoSource: VideoSourceSpec? = remember(
        activeDynamicRef,
        selection.mode,
        fallbackVideoSource,
        uploadedFileRef,
    ) {
        when {
            activeDynamicRef != null -> {
                if (DynamicWallpaperLogic.isVideoFileName(activeDynamicRef.file.name)) {
                    VideoSourceSpec(
                        uri = Uri.fromFile(activeDynamicRef.file),
                        reloadKey = "dyn|${activeDynamicRef.fingerprint}",
                        isBuiltInFallback = false,
                    )
                } else {
                    null
                }
            }

            selection.mode == BackgroundMode.DEFAULT_VIDEO -> fallbackVideoSource

            selection.mode == BackgroundMode.UPLOADED_FILE -> {
                when {
                    uploadedFileRef == null -> fallbackVideoSource
                    WallpaperCatalog.isVideoFile(uploadedFileRef.file.name) -> VideoSourceSpec(
                        uri = Uri.fromFile(uploadedFileRef.file),
                        reloadKey = "up|${uploadedFileRef.fingerprint}",
                        isBuiltInFallback = false,
                    )

                    else -> null
                }
            }

            else -> null
        }
    }

    // Track failed external video keys so ExoPlayer onPlayerError gracefully falls back to built-in default
    var failedVideoKey by remember(primaryVideoSource?.reloadKey) { mutableStateOf<String?>(null) }

    val effectiveVideoSource: VideoSourceSpec? = when {
        primaryVideoSource == null -> null
        !primaryVideoSource.isBuiltInFallback && failedVideoKey == primaryVideoSource.reloadKey -> {
            fallbackVideoSource
        }

        else -> primaryVideoSource
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (activeDynamicRef == null && selection.mode == BackgroundMode.PURE_BLACK) {
                    ShieldColors.PureBlack
                } else {
                    ShieldColors.DeepBackdrop
                },
            ),
    ) {
        when {
            effectiveVideoSource != null -> {
                ExoVideoBackground(
                    context = context,
                    videoUri = effectiveVideoSource.uri,
                    reloadKey = effectiveVideoSource.reloadKey,
                    isMuted = isMuted,
                    isPlaybackAllowed = isPlaybackAllowed,
                    onPlaybackError = {
                        if (!effectiveVideoSource.isBuiltInFallback) {
                            failedVideoKey = effectiveVideoSource.reloadKey
                        }
                    },
                )
            }

            activeDynamicRef != null -> {
                UploadedStaticImageBackground(
                    fileRef = activeDynamicRef,
                    fallbackContent = {
                        ExoVideoBackground(
                            context = context,
                            videoUri = fallbackVideoSource.uri,
                            reloadKey = fallbackVideoSource.reloadKey,
                            isMuted = isMuted,
                            isPlaybackAllowed = isPlaybackAllowed,
                            onPlaybackError = {},
                        )
                    },
                )
            }

            selection.mode == BackgroundMode.PURE_BLACK -> Unit

            selection.mode == BackgroundMode.UPLOADED_FILE && uploadedFileRef != null -> {
                UploadedStaticImageBackground(
                    fileRef = uploadedFileRef,
                    fallbackContent = {
                        ExoVideoBackground(
                            context = context,
                            videoUri = fallbackVideoSource.uri,
                            reloadKey = fallbackVideoSource.reloadKey,
                            isMuted = isMuted,
                            isPlaybackAllowed = isPlaybackAllowed,
                            onPlaybackError = {},
                        )
                    },
                )
            }

            selection.mode == BackgroundMode.CUSTOM_URI -> {
                CustomUriBackground(
                    context = context,
                    uriString = selection.customUri,
                    fallbackVideoSource = fallbackVideoSource,
                    isMuted = isMuted,
                    isPlaybackAllowed = isPlaybackAllowed,
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ExoVideoBackground(
    context: Context,
    videoUri: Uri,
    reloadKey: String,
    isMuted: Boolean,
    isPlaybackAllowed: Boolean,
    onPlaybackError: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestVideoUri by rememberUpdatedState(videoUri)
    val latestReloadKey by rememberUpdatedState(reloadKey)
    val latestPlaybackAllowed by rememberUpdatedState(isPlaybackAllowed)
    val latestOnPlaybackError by rememberUpdatedState(onPlaybackError)

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            }
    }

    // Smoothly switch volume between 0f and 1f without reloading, restarting, or stuttering the video
    val targetVolume = if (!isMuted && isPlaybackAllowed) 1f else 0f
    val smoothVolume by animateFloatAsState(
        targetValue = targetVolume,
        animationSpec = tween(durationMillis = if (targetVolume > 0f) 280 else 140),
        label = "bgVideoVolume",
    )

    LaunchedEffect(exoPlayer, smoothVolume, isPlaybackAllowed) {
        exoPlayer.volume = if (isPlaybackAllowed) smoothVolume else 0f
    }

    // Deduplicate reloads using reloadKey (includes lastModified + sizeBytes for local overwrites).
    // `needsPrepare` is set to true on ON_STOP after stop()+clearMediaItems() releases the 4K MediaCodec.
    var lastLoadedKey by remember(exoPlayer) { mutableStateOf<String?>(null) }
    var needsPrepare by remember(exoPlayer) { mutableStateOf(true) }

    fun ensurePrepared(uri: Uri, key: String) {
        if (lastLoadedKey != key || needsPrepare) {
            lastLoadedKey = key
            needsPrepare = false
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
        }
    }

    LaunchedEffect(exoPlayer, reloadKey) {
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            needsPrepare = true
            return@LaunchedEffect
        }
        ensurePrepared(videoUri, reloadKey)
        val shouldPlay = latestPlaybackAllowed &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        exoPlayer.playWhenReady = shouldPlay
        if (shouldPlay) exoPlayer.play()
    }

    // Lifecycle & error listener:
    // - ON_PAUSE: immediately mute & pause
    // - ON_STOP: stop() + clearMediaItems() to release Tegra X1+ 4K hardware MediaCodec
    // - ON_START / ON_RESUME: cleanly re-prepare and resume with saved mute state
    // - onPlayerError: notify caller to fall back cleanly to built-in default wallpaper
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val playerListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                latestOnPlaybackError()
            }
        }
        exoPlayer.addListener(playerListener)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    ensurePrepared(latestVideoUri, latestReloadKey)
                }

                Lifecycle.Event.ON_RESUME -> {
                    ensurePrepared(latestVideoUri, latestReloadKey)
                    if (latestPlaybackAllowed) {
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    exoPlayer.volume = 0f
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }

                Lifecycle.Event.ON_STOP -> {
                    exoPlayer.volume = 0f
                    exoPlayer.playWhenReady = false
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                    needsPrepare = true
                }

                Lifecycle.Event.ON_DESTROY -> {
                    runCatching {
                        exoPlayer.volume = 0f
                        exoPlayer.release()
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(playerListener)
            runCatching {
                exoPlayer.volume = 0f
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(isPlaybackAllowed, exoPlayer) {
        if (isPlaybackAllowed) {
            ensurePrepared(latestVideoUri, latestReloadKey)
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.volume = 0f
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val view = LayoutInflater.from(ctx)
                    .inflate(R.layout.background_player_view, null) as PlayerView
                view.apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    isFocusable = false
                    isFocusableInTouchMode = false
                    player = exoPlayer
                }
            },
            update = { playerView ->
                if (playerView.player !== exoPlayer) {
                    playerView.player = exoPlayer
                }
            },
            onRelease = { playerView ->
                playerView.player = null
            },
            modifier = Modifier.fillMaxSize(),
        )

        EdgeLegibilityVignette()
    }
}

@Composable
private fun UploadedStaticImageBackground(
    fileRef: ExternalWallpaperRef,
    fallbackContent: @Composable () -> Unit,
) {
    var loadState by remember(fileRef.fingerprint) {
        mutableStateOf<StaticImageLoadState>(StaticImageLoadState.Loading)
    }

    LaunchedEffect(fileRef.fingerprint) {
        loadState = StaticImageLoadState.Loading
        val decoded = withContext(Dispatchers.IO) {
            decodeScaledImageFile(fileRef.file, maxWidth = 3840, maxHeight = 2160)
        }
        loadState = if (decoded != null) {
            StaticImageLoadState.Loaded(decoded)
        } else {
            StaticImageLoadState.Failed
        }
    }

    when (val current = loadState) {
        StaticImageLoadState.Loading -> Unit

        StaticImageLoadState.Failed -> {
            fallbackContent()
        }

        is StaticImageLoadState.Loaded -> {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = current.bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                EdgeLegibilityVignette()
            }
        }
    }
}

@Composable
private fun CustomUriBackground(
    context: Context,
    uriString: String?,
    fallbackVideoSource: VideoSourceSpec,
    isMuted: Boolean,
    isPlaybackAllowed: Boolean,
) {
    var decodedDrawable by remember { mutableStateOf<Drawable?>(null) }
    var failedToLoad by remember { mutableStateOf(false) }

    LaunchedEffect(uriString) {
        (decodedDrawable as? AnimatedImageDrawable)?.stop()
        failedToLoad = false

        if (uriString.isNullOrBlank()) {
            failedToLoad = true
            decodedDrawable = null
            return@LaunchedEffect
        }

        val loaded = withContext(Dispatchers.IO) {
            decodeCustomUri(context, uriString)
        }
        if (loaded == null) {
            failedToLoad = true
            decodedDrawable = null
        } else {
            if (loaded is AnimatedImageDrawable) {
                loaded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            }
            decodedDrawable = loaded
        }
    }

    DisposableEffect(decodedDrawable, isPlaybackAllowed) {
        val animated = decodedDrawable as? AnimatedImageDrawable
        if (isPlaybackAllowed) animated?.start() else animated?.stop()
        onDispose { animated?.stop() }
    }

    if (failedToLoad) {
        ExoVideoBackground(
            context = context,
            videoUri = fallbackVideoSource.uri,
            reloadKey = fallbackVideoSource.reloadKey,
            isMuted = isMuted,
            isPlaybackAllowed = isPlaybackAllowed,
            onPlaybackError = {},
        )
        return
    }

    val currentDrawable = decodedDrawable ?: return
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
            },
            update = { imageView ->
                if (imageView.drawable !== currentDrawable) {
                    (imageView.drawable as? AnimatedImageDrawable)?.stop()
                    imageView.setImageDrawable(currentDrawable)
                }
                if (currentDrawable is AnimatedImageDrawable &&
                    isPlaybackAllowed &&
                    !currentDrawable.isRunning
                ) {
                    currentDrawable.start()
                }
            },
            onRelease = { imageView ->
                (imageView.drawable as? AnimatedImageDrawable)?.stop()
                imageView.setImageDrawable(null)
            },
            modifier = Modifier.fillMaxSize(),
        )
        EdgeLegibilityVignette()
    }
}

@Composable
private fun EdgeLegibilityVignette() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0x8A040509),
                        0.20f to Color(0x22040509),
                        0.32f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.86f to Color(0x52040509),
                        1.00f to Color(0xC2040509),
                    ),
                ),
            ),
    )
}

private fun decodeScaledImageFile(file: File, maxWidth: Int, maxHeight: Int): ImageBitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > maxWidth ||
            (bounds.outHeight / sampleSize) > maxHeight
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inScaled = false
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
    }.getOrNull()
}

private fun decodeCustomUri(context: Context, uriString: String): Drawable? {
    val metrics = context.resources.displayMetrics
    val maxWidth = metrics.widthPixels.coerceIn(960, 3840)
    val maxHeight = metrics.heightPixels.coerceIn(540, 2160)

    return runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(uriString))
        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            if (srcW > maxWidth || srcH > maxHeight) {
                val scale = minOf(maxWidth.toFloat() / srcW, maxHeight.toFloat() / srcH)
                decoder.setTargetSize(
                    (srcW * scale).toInt().coerceAtLeast(1),
                    (srcH * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    }.getOrNull()
}
