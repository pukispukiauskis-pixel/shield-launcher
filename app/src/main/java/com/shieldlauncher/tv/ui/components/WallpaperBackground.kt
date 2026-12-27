package com.shieldlauncher.tv.ui.components

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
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
import com.shieldlauncher.tv.R
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen native ImageDecoder / AnimatedImageDrawable background (minSdk 28).
 * - Smoothly loops animated GIFs with low memory footprint (clamped to 1080p target size).
 * - Starts animation only after attachment to ImageView, and automatically pauses/resumes on lifecycle events.
 * - Overlays top and bottom dark vignette gradients for crisp text and tile legibility.
 */
@Composable
fun WallpaperBackground(
    selection: BackgroundSelection,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var decodedDrawable by remember { mutableStateOf<Drawable?>(null) }

    LaunchedEffect(selection) {
        (decodedDrawable as? AnimatedImageDrawable)?.stop()

        if (selection.mode == BackgroundMode.PURE_BLACK) {
            decodedDrawable = null
            return@LaunchedEffect
        }

        val loaded = withContext(Dispatchers.IO) {
            decodeNativeBackground(context, selection)
        }
        if (loaded is AnimatedImageDrawable) {
            loaded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        }
        decodedDrawable = loaded
    }

    // Automatically pause GIF when launcher goes to background and resume on foreground
    DisposableEffect(lifecycleOwner, decodedDrawable) {
        val animated = decodedDrawable as? AnimatedImageDrawable
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> animated?.start()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> animated?.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            animated?.stop()
        }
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
        val currentDrawable = decodedDrawable
        if (selection.mode != BackgroundMode.PURE_BLACK && currentDrawable != null) {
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
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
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

            // Top & bottom subtle dark vignette gradients for razor-sharp text & dock contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xBD05060A),
                                0.24f to Color(0x4205060A),
                                0.50f to Color(0x1405060A),
                                0.74f to Color(0x6B05060A),
                                1.00f to Color(0xCF05060A),
                            ),
                        ),
                    ),
            )
        }
    }
}

private fun decodeNativeBackground(
    context: Context,
    selection: BackgroundSelection,
): Drawable? {
    val metrics = context.resources.displayMetrics
    val maxWidth = metrics.widthPixels.coerceIn(960, 1920)
    val maxHeight = metrics.heightPixels.coerceIn(540, 1080)

    val source: ImageDecoder.Source = when (selection.mode) {
        BackgroundMode.DEFAULT_GIF -> {
            ImageDecoder.createSource(context.resources, R.raw.background)
        }

        BackgroundMode.CUSTOM_URI -> {
            val uriString = selection.customUri ?: return decodeFallbackGif(context, maxWidth, maxHeight)
            runCatching {
                ImageDecoder.createSource(context.contentResolver, Uri.parse(uriString))
            }.getOrNull() ?: return decodeFallbackGif(context, maxWidth, maxHeight)
        }

        BackgroundMode.PURE_BLACK -> return null
    }

    return runCatching {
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
    }.getOrNull() ?: if (selection.mode == BackgroundMode.CUSTOM_URI) {
        decodeFallbackGif(context, maxWidth, maxHeight)
    } else {
        null
    }
}

private fun decodeFallbackGif(context: Context, maxWidth: Int, maxHeight: Int): Drawable? {
    val source = ImageDecoder.createSource(context.resources, R.raw.background)
    return runCatching {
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
