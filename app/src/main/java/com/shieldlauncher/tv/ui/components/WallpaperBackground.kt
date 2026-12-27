package com.shieldlauncher.tv.ui.components

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.LayoutInflater
import android.widget.ImageView
import androidx.annotation.OptIn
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

/**
 * 4K OLED full-screen background renderer:
 * - [BackgroundMode.DEFAULT_VIDEO]: Hardware-accelerated Media3 ExoPlayer playing
 *   `asset:///wallpapers/<selectedFile>` inside a TextureView PlayerView
 *   (RESIZE_MODE_ZOOM, no controller, muted, handleAudioFocus = false, audio track disabled).
 *   Switches moods instantly without leaking players; pauses on ON_PAUSE/ON_STOP and releases on dispose.
 * - [BackgroundMode.PURE_BLACK]: True #000000 OLED black.
 * - [BackgroundMode.CUSTOM_URI]: Custom static image or animated GIF from Shield storage via native ImageDecoder.
 */
@Composable
fun WallpaperBackground(
    selection: BackgroundSelection,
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
                AssetVideoBackground(
                    context = context,
                    assetFileName = selection.assetFileName,
                    isResumed = isResumed,
                )
            }

            BackgroundMode.CUSTOM_URI -> {
                CustomUriBackground(
                    context = context,
                    uriString = selection.customUri,
                    fallbackAssetFileName = selection.assetFileName,
                    isResumed = isResumed,
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AssetVideoBackground(
    context: Context,
    assetFileName: String,
    isResumed: Boolean,
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .build()
            .apply {
                // Disable audio track decoding + mute so audio from Kodi/Tidal/Stremio is never interrupted
                trackSelectionParameters = TrackSelectionParameters.Builder(context)
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            }
    }

    // Load or switch active asset:///wallpapers/<fileName> cleanly on the same ExoPlayer instance
    LaunchedEffect(exoPlayer, assetFileName) {
        val uri = WallpaperCatalog.buildAssetUri(assetFileName)
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        val shouldPlay = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        exoPlayer.playWhenReady = shouldPlay
        if (shouldPlay) exoPlayer.play()
    }

    // Pause cleanly on ON_PAUSE / ON_STOP, resume on ON_RESUME, release on dispose / ON_DESTROY
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }

                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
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
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(isResumed, exoPlayer) {
        if (isResumed) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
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
private fun CustomUriBackground(
    context: Context,
    uriString: String?,
    fallbackAssetFileName: String,
    isResumed: Boolean,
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

    DisposableEffect(decodedDrawable, isResumed) {
        val animated = decodedDrawable as? AnimatedImageDrawable
        if (isResumed) animated?.start() else animated?.stop()
        onDispose { animated?.stop() }
    }

    if (failedToLoad) {
        AssetVideoBackground(
            context = context,
            assetFileName = fallbackAssetFileName,
            isResumed = isResumed,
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
                if (currentDrawable is AnimatedImageDrawable && isResumed && !currentDrawable.isRunning) {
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
