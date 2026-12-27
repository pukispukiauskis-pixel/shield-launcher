package com.shieldlauncher.tv.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shieldlauncher.tv.R
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 4K OLED full-screen background renderer:
 * - [BackgroundMode.DEFAULT_STORM]: Full-resolution drawable-nodpi/background.jpg with
 *   hardware-efficient 60 FPS Compose Ken Burns breathing + subtle sky lightning flash glow
 *   (automatically paused when the launcher goes to background).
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

            BackgroundMode.DEFAULT_STORM -> {
                DefaultStormBackground(
                    context = context,
                    animate = isResumed,
                )
            }

            BackgroundMode.CUSTOM_URI -> {
                CustomUriBackground(
                    context = context,
                    uriString = selection.customUri,
                    isResumed = isResumed,
                )
            }
        }
    }
}

@Composable
private fun DefaultStormBackground(
    context: Context,
    animate: Boolean,
) {
    var stormBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(Unit) {
        stormBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inScaled = false // Preserve full nodpi resolution for 4K TV
                }
                BitmapFactory.decodeResource(context.resources, R.drawable.background, opts)
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }

    val bitmap = stormBitmap ?: return

    // Only run 60 FPS GPU animation while foregrounded (0% overhead when watching video)
    val scale: Float
    val panX: Float
    val panY: Float
    val lightningGlow: Float

    if (animate) {
        val transition = rememberInfiniteTransition(label = "oledStormAmbient")

        val animScale by transition.animateFloat(
            initialValue = 1.00f,
            targetValue = 1.048f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 26_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "kenBurnsScale",
        )
        val animPanX by transition.animateFloat(
            initialValue = -14f,
            targetValue = 14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 32_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "kenBurnsPanX",
        )
        val animPanY by transition.animateFloat(
            initialValue = -7f,
            targetValue = 7f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 29_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "kenBurnsPanY",
        )
        // Subtle organic double-flicker lightning glow in the sky every ~14 seconds
        val animLightning by transition.animateFloat(
            initialValue = 0f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 14_000
                    0.00f at 0 using LinearEasing
                    0.00f at 3800 using LinearEasing
                    0.46f at 3920 using FastOutSlowInEasing
                    0.12f at 4050 using LinearEasing
                    0.34f at 4180 using FastOutSlowInEasing
                    0.00f at 4580 using FastOutSlowInEasing
                    0.00f at 9800 using LinearEasing
                    0.22f at 9960 using FastOutSlowInEasing
                    0.00f at 10550 using FastOutSlowInEasing
                    0.00f at 14000 using LinearEasing
                },
                repeatMode = RepeatMode.Restart,
            ),
            label = "skyLightningFlash",
        )

        scale = animScale
        panX = animPanX
        panY = animPanY
        lightningGlow = animLightning
    } else {
        scale = 1.01f
        panX = 0f
        panY = 0f
        lightningGlow = 0f
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = panX
                    translationY = panY
                },
        )

        // Hardware-efficient subtle lightning illumination synced to the storm sky & bolt
        if (lightningGlow > 0.005f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Bolt core atmospheric bloom (aligned to background.jpg's strike at ~40.5%, 48%)
                val boltCenter = Offset(w * 0.405f, h * 0.48f)
                val boltRadius = w * 0.30f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE6ECFF).copy(alpha = lightningGlow * 0.62f),
                            Color(0xFFA7B4FF).copy(alpha = lightningGlow * 0.30f),
                            Color.Transparent,
                        ),
                        center = boltCenter,
                        radius = boltRadius,
                    ),
                    radius = boltRadius,
                    center = boltCenter,
                    blendMode = BlendMode.Screen,
                )

                // Soft thundercloud canopy illumination above the strike
                val cloudCenter = Offset(w * 0.36f, h * 0.28f)
                val cloudRadius = w * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFB5C4FF).copy(alpha = lightningGlow * 0.32f),
                            Color(0xFF7B8CD9).copy(alpha = lightningGlow * 0.14f),
                            Color.Transparent,
                        ),
                        center = cloudCenter,
                        radius = cloudRadius,
                    ),
                    radius = cloudRadius,
                    center = cloudCenter,
                    blendMode = BlendMode.Screen,
                )
            }
        }

        // Minimal edge vignette: leaves 80%+ center completely open & vivid while grounding top bar & bottom dock
        EdgeLegibilityVignette()
    }
}

@Composable
private fun CustomUriBackground(
    context: Context,
    uriString: String?,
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
        DefaultStormBackground(context = context, animate = isResumed)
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
                        0.00f to Color(0x96040509),
                        0.20f to Color(0x28040509),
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
