package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.shieldlauncher.tv.media.MediaHistoryItem
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlinx.coroutines.delay
import java.io.File

/**
 * On-demand unified "Tęsti žiūrėjimą" overlay showing the most recent recorded items across
 * ALL apps (sorted by most recent, with an app badge on each card).
 * Revealed ONLY when the user explicitly presses DOWN from the stationary bottom dock,
 * and hidden immediately on UP or Back.
 */
@Composable
fun WatchHistoryStrip(
    visible: Boolean,
    items: List<MediaHistoryItem>,
    appLabelForPackage: (String) -> String,
    firstItemFocusRequester: FocusRequester,
    onDismiss: () -> Unit,
    onItemClick: (MediaHistoryItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(visible, items.firstOrNull()?.id) {
        if (visible && items.isNotEmpty()) {
            delay(32L)
            runCatching { firstItemFocusRequester.requestFocus() }
        }
    }

    AnimatedVisibility(
        visible = visible && items.isNotEmpty(),
        enter = fadeIn(tween(190)) + slideInVertically(tween(220)) { it / 3 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 3 },
        modifier = modifier.fillMaxWidth(),
    ) {
        val stripShape = RoundedCornerShape(22.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(stripShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xEB101219),
                            Color(0xF5090A0F),
                        ),
                    ),
                )
                .border(1.dp, ShieldColors.GlassBorder, stripShape)
                .padding(top = 12.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(ShieldColors.FocusOrange),
                    )
                    Text(
                        text = "Tęsti žiūrėjimą",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        color = ShieldColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = "▲ arba Atgal – grįžti",
                    fontSize = 11.sp,
                    color = ShieldColors.TextMuted,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val focusMod = if (index == 0) {
                        Modifier.focusRequester(firstItemFocusRequester)
                    } else {
                        Modifier
                    }

                    WatchHistoryPosterCard(
                        item = item,
                        appName = appLabelForPackage(item.packageName),
                        focusModifier = focusMod,
                        onDpadUp = {
                            onDismiss()
                            true
                        },
                        onClick = { onItemClick(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchHistoryPosterCard(
    item: MediaHistoryItem,
    appName: String,
    focusModifier: Modifier,
    onDpadUp: () -> Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "historyCardScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (isFocused) 16.dp else 3.dp,
        label = "historyCardElevation",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) ShieldColors.FocusOrange else ShieldColors.GlassBorder,
        label = "historyCardBorder",
    )

    val imageModel: Any? = remember(item.thumbPath, item.artUri) {
        val localThumb = item.thumbPath?.let { File(it) }?.takeIf { it.isFile }
        localThumb ?: item.artUri?.takeIf { it.isNotBlank() }
    }

    val cardShape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .zIndex(if (isFocused) 2f else 0f)
            .width(164.dp)
            .height(94.dp)
            .scale(scale)
            .shadow(
                elevation = elevation,
                shape = cardShape,
                ambientColor = if (isFocused) ShieldColors.AmberGlow else Color.Black,
                spotColor = if (isFocused) ShieldColors.AmberGlow else Color.Black,
            )
            .clip(cardShape)
            .background(Color(0xFF161923))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = cardShape,
            )
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { focused -> isFocused = focused },
                onClick = onClick,
                onDpadUp = onDpadUp,
            ),
    ) {
        if (imageModel != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageModel)
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF232736), Color(0xFF12141C)),
                        ),
                    ),
            )
        }

        // Top & bottom contrast scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x66050609),
                            0.35f to Color.Transparent,
                            0.55f to Color(0x30000000),
                            1.0f to Color(0xE0050609),
                        ),
                    ),
                ),
        )

        // Small app badge pill in top-left corner
        if (appName.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 7.dp, top = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xB80A0C12))
                    .border(0.75.dp, Color(0x38FFFFFF), RoundedCornerShape(999.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = appName,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ShieldColors.AmberBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Bottom title + optional subtitle
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = item.title,
                fontSize = 11.5.sp,
                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                color = ShieldColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Text(
                    text = item.subtitle,
                    fontSize = 9.5.sp,
                    color = ShieldColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
