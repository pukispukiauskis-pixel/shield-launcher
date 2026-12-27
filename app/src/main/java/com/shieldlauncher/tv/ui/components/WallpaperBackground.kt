package com.shieldlauncher.tv.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shieldlauncher.tv.R
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Normalized [0..1] segment of a procedural branching lightning bolt.
 */
data class LightningSegment(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val weight: Float,
)

data class LightningStrike(
    val segments: List<LightningSegment>,
    val originX: Float,
    val originY: Float,
    val endX: Float,
    val endY: Float,
)

object LightningGenerator {

    fun generateStrike(random: Random = Random.Default): LightningStrike {
        // Strike originates in the brooding upper storm canopy and arcs toward the horizon
        val originX = 0.18f + random.nextFloat() * 0.64f
        val originY = 0.06f + random.nextFloat() * 0.14f
        val endX = (originX + (random.nextFloat() - 0.5f) * 0.18f).coerceIn(0.12f, 0.88f)
        val endY = 0.48f + random.nextFloat() * 0.12f

        val segments = ArrayList<LightningSegment>(96)

        fun subdivide(
            ax: Float,
            ay: Float,
            bx: Float,
            by: Float,
            displacement: Float,
            depth: Int,
            weight: Float,
        ) {
            if (depth <= 0) {
                segments.add(LightningSegment(ax, ay, bx, by, weight))
                return
            }

            val jitterX = (random.nextFloat() - 0.5f) * 2f * displacement
            val jitterY = (random.nextFloat() - 0.5f) * 0.30f * displacement
            val mx = (0.5f * (ax + bx) + jitterX).coerceIn(0.02f, 0.98f)
            val my = (0.5f * (ay + by) + jitterY).coerceIn(0.02f, 0.64f)

            subdivide(ax, ay, mx, my, displacement * 0.54f, depth - 1, weight)
            subdivide(mx, my, bx, by, displacement * 0.54f, depth - 1, weight * 0.92f)

            // Spawn organic jagged side branches from upper/mid trunk
            if (depth >= 2 && weight >= 0.40f && random.nextFloat() < 0.42f) {
                val dir = if (random.nextBoolean()) 1f else -1f
                val forkDx = dir * (0.045f + random.nextFloat() * 0.085f) * weight
                val forkDy = (0.09f + random.nextFloat() * 0.15f) * weight
                val fx = (mx + forkDx).coerceIn(0.04f, 0.96f)
                val fy = (my + forkDy).coerceAtMost(0.62f)
                subdivide(
                    ax = mx,
                    ay = my,
                    bx = fx,
                    by = fy,
                    displacement = displacement * 0.52f,
                    depth = (depth - 1).coerceAtLeast(2),
                    weight = weight * 0.48f,
                )
            }
        }

        subdivide(
            ax = originX,
            ay = originY,
            bx = endX,
            by = endY,
            displacement = 0.048f,
            depth = 5,
            weight = 1.0f,
        )

        return LightningStrike(
            segments = segments,
            originX = originX,
            originY = originY,
            endX = endX,
            endY = endY,
        )
    }
}

/**
 * 4K OLED full-screen background renderer:
 * - [BackgroundMode.DEFAULT_STORM]: Full-resolution drawable-nodpi/background.jpg with
 *   hardware-efficient 60 FPS Compose Ken Burns breathing + procedural branching Canvas lightning
 *   strikes at random 7–15s intervals (automatically paused when the launcher goes to background).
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

    // Procedural branching lightning state (random 7–15s interval, quick double-flicker)
    var activeStrike by remember { mutableStateOf<LightningStrike?>(null) }
    val strikeIntensity = remember { Animatable(0f) }

    LaunchedEffect(animate) {
        if (!animate) {
            strikeIntensity.snapTo(0f)
            activeStrike = null
            return@LaunchedEffect
        }

        // First subtle strike ~4s after launch, then random every 7–15 seconds
        delay(Random.nextLong(3_500L, 6_000L))
        while (isActive) {
            activeStrike = LightningGenerator.generateStrike()

            // Quick realistic double-flicker: surge -> brief dip -> restrike -> soft decay
            strikeIntensity.snapTo(0f)
            strikeIntensity.animateTo(1.0f, tween(durationMillis = 45, easing = LinearEasing))
            strikeIntensity.animateTo(0.20f, tween(durationMillis = 65, easing = LinearEasing))
            strikeIntensity.animateTo(0.86f, tween(durationMillis = 42, easing = LinearEasing))
            strikeIntensity.animateTo(0.0f, tween(durationMillis = 270, easing = FastOutSlowInEasing))
            activeStrike = null

            delay(Random.nextLong(7_000L, 15_001L))
        }
    }

    // Hardware-accelerated 60 FPS ambient Ken Burns motion (paused automatically in background)
    val scale: Float
    val panX: Float
    val panY: Float

    if (animate) {
        val transition = rememberInfiniteTransition(label = "oledStormAmbient")

        val animScale by transition.animateFloat(
            initialValue = 1.00f,
            targetValue = 1.045f,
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

        scale = animScale
        panX = animPanX
        panY = animPanY
    } else {
        scale = 1.01f
        panX = 0f
        panY = 0f
    }

    val intensity = strikeIntensity.value
    val strike = activeStrike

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

        // Procedural branching lightning Canvas (zero draw overhead when calm)
        if (strike != null && intensity > 0.005f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // 1. Subtle sky & storm canopy illumination around strike origin and horizon
                val originCenter = Offset(w * strike.originX, h * (strike.originY + 0.08f))
                val canopyRadius = w * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFD0D9FF).copy(alpha = intensity * 0.28f),
                            Color(0xFF7B8AE6).copy(alpha = intensity * 0.14f),
                            Color.Transparent,
                        ),
                        center = originCenter,
                        radius = canopyRadius,
                    ),
                    radius = canopyRadius,
                    center = originCenter,
                    blendMode = BlendMode.Screen,
                )

                val horizonCenter = Offset(w * strike.endX, h * strike.endY)
                val horizonRadius = w * 0.24f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE0D6FF).copy(alpha = intensity * 0.24f),
                            Color(0xFF8C7FE0).copy(alpha = intensity * 0.10f),
                            Color.Transparent,
                        ),
                        center = horizonCenter,
                        radius = horizonRadius,
                    ),
                    radius = horizonRadius,
                    center = horizonCenter,
                    blendMode = BlendMode.Screen,
                )

                val outerWidthBase = 13.dp.toPx()
                val midWidthBase = 5.5.dp.toPx()
                val coreWidthBase = 2.0.dp.toPx()

                // 2. Violet-white outer glow halo along every branching segment
                for (seg in strike.segments) {
                    val p0 = Offset(seg.x0 * w, seg.y0 * h)
                    val p1 = Offset(seg.x1 * w, seg.y1 * h)

                    drawLine(
                        color = Color(0xFF8B7BFF).copy(alpha = (intensity * 0.24f * seg.weight).coerceIn(0f, 1f)),
                        start = p0,
                        end = p1,
                        strokeWidth = (outerWidthBase * seg.weight).coerceAtLeast(2.5f),
                        cap = StrokeCap.Round,
                        blendMode = BlendMode.Screen,
                    )
                    drawLine(
                        color = Color(0xFFD5DCFF).copy(alpha = (intensity * 0.52f * seg.weight).coerceIn(0f, 1f)),
                        start = p0,
                        end = p1,
                        strokeWidth = (midWidthBase * seg.weight).coerceAtLeast(1.5f),
                        cap = StrokeCap.Round,
                        blendMode = BlendMode.Screen,
                    )
                }

                // 3. Blazing white-violet core bolt
                for (seg in strike.segments) {
                    val p0 = Offset(seg.x0 * w, seg.y0 * h)
                    val p1 = Offset(seg.x1 * w, seg.y1 * h)
                    drawLine(
                        color = Color(0xFFFAF8FF).copy(alpha = (intensity * 0.96f * (0.45f + 0.55f * seg.weight)).coerceIn(0f, 1f)),
                        start = p0,
                        end = p1,
                        strokeWidth = (coreWidthBase * seg.weight).coerceAtLeast(1.0f),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // Minimal edge vignette keeping 80%+ center vivid while grounding top bar & bottom dock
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
