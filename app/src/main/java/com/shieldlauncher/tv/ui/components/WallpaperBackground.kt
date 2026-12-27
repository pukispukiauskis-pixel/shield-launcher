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
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.shieldlauncher.tv.R
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.data.WallpaperCatalog
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val AMBIENT_AUDIO_TARGET_VOLUME = 0.6f

/**
 * 4K OLED full-screen background renderer supporting:
 * - [BackgroundMode.DEFAULT_VIDEO]: Bundled `asset:///wallpapers/<file>` MP4 via Media3 ExoPlayer.
 * - [BackgroundMode.UPLOADED_FILE]: Browser-uploaded MP4 (ExoPlayer) or JPG/PNG (full-res ImageBitmap)
 *   stored in `filesDir/wallpapers/`.
 * - [BackgroundMode.PURE_BLACK]: True #000000 OLED black.
 * - [BackgroundMode.CUSTOM_URI]: Shield storage document picker image/GIF via native ImageDecoder.
 *
 * Audio policy:
 * - Always `handleAudioFocus = false` so audio from Kodi, Stremio, YouTube, or Tidal is never stolen.
 * - Default muted (`volume = 0f` + audio track disabled). When unmuted while active in foreground,
 *   smoothly raises ExoPlayer volume to 0.6f; immediately mutes & pauses on ON_PAUSE/ON_STOP or app launch.
 */
@Composable
fun WallpaperBackground(
    selection: BackgroundSelection,
    ambientAudioEnabled: Boolean,
    forceSilenceAndPause: Boolean,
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

    val isPlaybackAllowed = isResumed && !forceSilenceAndPause

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (selection.mode == BackgroundMode.PURE_BLACK) {
                    ShieldColors.PureBlack
                } else {
                    ShieldColors.DeepBackdrop
                },
            ),
    ) {
        when (selection.mode) {
            BackgroundMode.PURE_BLACK -> Unit

            BackgroundMode.DEFAULT_VIDEO -> {
                val uri = remember(selection.assetFileName) {
                    WallpaperCatalog.buildAssetUri(selection.assetFileName)
                }
                ExoVideoBackground(
                    context = context,
                    videoUri = uri,
                    isPlaybackAllowed = isPlaybackAllowed,
                    ambientAudioEnabled = ambientAudioEnabled,
                )
            }

            BackgroundMode.UPLOADED_FILE -> {
                val fileName = selection.uploadedFileName
                val uploadedFile = remember(context, fileName) {
                    fileName?.let { WallpaperCatalog.getUploadedFile(context, it) }
                }
                when {
                    uploadedFile == null -> {
                        // Fallback cleanly to bundled video if uploaded file was deleted
                        ExoVideoBackground(
                            context = context,
                            videoUri = WallpaperCatalog.buildAssetUri(selection.assetFileName),
                            isPlaybackAllowed = isPlaybackAllowed,
                            ambientAudioEnabled = ambientAudioEnabled,
                        )
                    }

                    WallpaperCatalog.isVideoFile(uploadedFile.name) -> {
                        ExoVideoBackground(
                            context = context,
                            videoUri = Uri.fromFile(uploadedFile),
                            isPlaybackAllowed = isPlaybackAllowed,
                            ambientAudioEnabled = ambientAudioEnabled,
                        )
                    }

                    else -> {
                        UploadedStaticImageBackground(file = uploadedFile)
                    }
                }
            }

            BackgroundMode.CUSTOM_URI -> {
                CustomUriBackground(
                    context = context,
                    uriString = selection.customUri,
                    fallbackAssetFileName = selection.assetFileName,
                    isPlaybackAllowed = isPlaybackAllowed,
                    ambientAudioEnabled = ambientAudioEnabled,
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
    isPlaybackAllowed: Boolean,
    ambientAudioEnabled: Boolean,
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .build()
            .apply {
                trackSelectionParameters = TrackSelectionParameters.Builder(context)
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            }
    }

    // Smoothly raise/lower volume only while unmuted AND active in foreground
    val smoothVolume by animateFloatAsState(
        targetValue = if (ambientAudioEnabled && isPlaybackAllowed) AMBIENT_AUDIO_TARGET_VOLUME else 0f,
        animationSpec = tween(durationMillis = if (ambientAudioEnabled && isPlaybackAllowed) 450 else 120),
        label = "ambientVideoVolume",
    )

    // Enable audio track only when user explicitly unmutes (zero AudioTrack overhead when muted)
    LaunchedEffect(exoPlayer, ambientAudioEnabled, isPlaybackAllowed) {
        val enableAudioTrack = ambientAudioEnabled && isPlaybackAllowed
        exoPlayer.trackSelectionParameters = TrackSelectionParameters.Builder(context)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !enableAudioTrack)
            .build()
        if (!enableAudioTrack) {
            exoPlayer.volume = 0f
        }
    }

    LaunchedEffect(exoPlayer, smoothVolume, isPlaybackAllowed) {
        exoPlayer.volume = if (isPlaybackAllowed) smoothVolume else 0f
    }

    // Load or switch active video URI on the same ExoPlayer instance
    LaunchedEffect(exoPlayer, videoUri) {
        exoPlayer.setMediaItem(MediaItem.fromUri(videoUri))
        exoPlayer.prepare()
        val shouldPlay = isPlaybackAllowed &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        exoPlayer.playWhenReady = shouldPlay
        if (shouldPlay) exoPlayer.play()
    }

    // Strictly mute & pause on ON_PAUSE/ON_STOP or app launch, resume on ON_RESUME, release on destroy
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (isPlaybackAllowed) {
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }
                }

                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.volume = 0f
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }

                Lifecycle.Event.ON_DESTROY -> {
                    runCatching { exoPlayer.release() }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                exoPlayer.volume = 0f
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(isPlaybackAllowed, exoPlayer) {
        if (isPlaybackAllowed) {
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
private fun UploadedStaticImageBackground(file: File) {
    var bitmap by remember(file.absolutePath, file.lastModified()) {
        mutableStateOf<ImageBitmap?>(null)
    }

    LaunchedEffect(file.absolutePath, file.lastModified()) {
        bitmap = withContext(Dispatchers.IO) {
            decodeScaledImageFile(file, maxWidth = 3840, maxHeight = 2160)
        }
    }

    val loaded = bitmap ?: return
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        EdgeLegibilityVignette()
    }
}

@Composable
private fun CustomUriBackground(
    context: Context,
    uriString: String?,
    fallbackAssetFileName: String,
    isPlaybackAllowed: Boolean,
    ambientAudioEnabled: Boolean,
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
            videoUri = WallpaperCatalog.buildAssetUri(fallbackAssetFileName),
            isPlaybackAllowed = isPlaybackAllowed,
            ambientAudioEnabled = ambientAudioEnabled,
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
