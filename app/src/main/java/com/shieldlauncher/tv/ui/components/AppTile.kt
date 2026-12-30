package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.ui.theme.LocalAccentColor
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.ui.theme.accentBright
import com.shieldlauncher.tv.ui.theme.accentDarkPillBg
import com.shieldlauncher.tv.ui.theme.accentGlow

@Composable
fun AppTile(
    app: AppInfo,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    focusScale: Float = 1.08f,
    showLabelBelow: Boolean = true,
    monochromeWhenUnfocused: Boolean = false,
    isReordering: Boolean = false,
    onFocusedChanged: (Boolean) -> Unit = {},
    onDpadDown: (() -> Boolean)? = null,
    onDpadUp: (() -> Boolean)? = null,
    onReorderMove: ((delta: Int) -> Unit)? = null,
    onReorderConfirm: (() -> Unit)? = null,
    onReorderCancel: (() -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val highlighted = isFocused || isReordering
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()
    val accentGlow = accent.accentGlow()

    val scale by animateFloatAsState(
        targetValue = when {
            isReordering -> focusScale + 0.03f
            isFocused -> focusScale
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tileScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (highlighted) 20.dp else 3.dp,
        label = "tileElevation",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isReordering -> accentBright
            isFocused -> accent
            else -> ShieldColors.GlassBorder
        },
        label = "tileBorder",
    )
    val labelColor by animateColorAsState(
        targetValue = if (highlighted) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
        label = "tileLabel",
    )

    // Smooth Monochrome Glass transition: grayscale + 0.70f alpha when unfocused -> full vivid color on focus
    val saturation by animateFloatAsState(
        targetValue = if (monochromeWhenUnfocused && !highlighted) 0f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "tileSaturation",
    )
    val tileContentAlpha by animateFloatAsState(
        targetValue = if (monochromeWhenUnfocused && !highlighted) 0.70f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "tileAlpha",
    )
    val imageColorFilter = remember(saturation) {
        if (saturation >= 0.995f) {
            null
        } else {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
        }
    }

    val tileShape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .zIndex(if (highlighted) 3f else 0f)
            .scale(scale),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .shadow(
                    elevation = elevation,
                    shape = tileShape,
                    ambientColor = if (highlighted) accentGlow else Color.Black,
                    spotColor = if (highlighted) accentGlow else Color.Black,
                )
                .clip(tileShape)
                .background(ShieldColors.TileSurface)
                .border(
                    width = when {
                        isReordering -> 2.8.dp
                        isFocused -> 2.3.dp
                        else -> 1.dp
                    },
                    color = borderColor,
                    shape = tileShape,
                )
                .then(focusModifier)
                .tvFocusableAction(
                    onFocusChange = { focused ->
                        isFocused = focused
                        onFocusedChanged(focused)
                    },
                    onClick = { onLaunch(app) },
                    onLongClick = { onLongPress(app) },
                    onDpadDown = onDpadDown,
                    onDpadUp = onDpadUp,
                    isReordering = isReordering,
                    onReorderMove = onReorderMove,
                    onReorderConfirm = onReorderConfirm,
                    onReorderCancel = onReorderCancel,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (app.bannerBitmap != null) {
                Image(
                    bitmap = app.bannerBitmap,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    colorFilter = imageColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(tileContentAlpha),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(tileContentAlpha)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF1F212B),
                                    Color(0xFF121319),
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (app.iconBitmap != null) {
                        Image(
                            bitmap = app.iconBitmap,
                            contentDescription = app.label,
                            contentScale = ContentScale.Fit,
                            colorFilter = imageColorFilter,
                            modifier = Modifier.size(42.dp),
                        )
                    } else {
                        Text(
                            text = app.label.take(2).uppercase(),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ShieldColors.TextPrimary,
                        )
                    }
                }
            }

            if (highlighted) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentBright.copy(alpha = 0.14f),
                                    Color.Transparent,
                                    accent.copy(alpha = 0.10f),
                                ),
                            ),
                        ),
                )
            }

            if (isReordering) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent.accentDarkPillBg(alpha = 0.85f))
                        .border(1.dp, accent, RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "◀  Perkelti  ▶",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentBright,
                    )
                }
            }
        }

        if (showLabelBelow) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = app.label,
                fontSize = 12.sp,
                fontWeight = if (highlighted) FontWeight.Medium else FontWeight.Normal,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            )
        }
    }
}
