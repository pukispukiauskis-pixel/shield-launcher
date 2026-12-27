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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.focus.focusProperties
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
import com.shieldlauncher.tv.data.WatchHistoryItem
import com.shieldlauncher.tv.ui.theme.ShieldColors

/**
 * Compact translucent "Tęsti žiūrėjimą" strip shown contextually just above the bottom dock
 * ONLY when the currently focused dock app has Android TV Watch Next / Preview Programs.
 * Kept compact & low so the central lightning bolt and storm sky remain unobstructed.
 */
@Composable
fun WatchHistoryStrip(
    visible: Boolean,
    appLabel: String,
    items: List<WatchHistoryItem>,
    firstItemFocusRequester: FocusRequester,
    topBarFocusRequester: FocusRequester,
    returnToDockFocusRequester: FocusRequester?,
    onHistoryFocusedChanged: (Boolean) -> Unit,
    onItemClick: (WatchHistoryItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible && items.isNotEmpty(),
        enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 3 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(170)) { it / 3 },
        modifier = modifier.fillMaxWidth(),
    ) {
        val stripShape = RoundedCornerShape(18.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(stripShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ShieldColors.StripGlass,
                            Color(0x990A0B10),
                        ),
                    ),
                )
                .border(1.dp, ShieldColors.GlassBorder, stripShape)
                .padding(top = 8.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(ShieldColors.FocusOrange),
                )
                Text(
                    text = "Tęsti žiūrėjimą · $appLabel",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    color = ShieldColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(7.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val navModifier = Modifier
                        .then(
                            if (index == 0) {
                                Modifier.focusRequester(firstItemFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .focusProperties {
                            up = topBarFocusRequester
                            if (returnToDockFocusRequester != null) {
                                down = returnToDockFocusRequester
                            }
                        }

                    WatchHistoryPosterCard(
                        item = item,
                        focusModifier = navModifier,
                        onFocusChanged = onHistoryFocusedChanged,
                        onClick = { onItemClick(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchHistoryPosterCard(
    item: WatchHistoryItem,
    focusModifier: Modifier,
    onFocusChanged: (Boolean) -> Unit,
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
        targetValue = if (isFocused) 14.dp else 2.dp,
        label = "historyCardElevation",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) ShieldColors.FocusOrange else ShieldColors.GlassBorder,
        label = "historyCardBorder",
    )

    val cardShape = RoundedCornerShape(11.dp)

    Box(
        modifier = Modifier
            .zIndex(if (isFocused) 2f else 0f)
            .width(146.dp)
            .height(82.dp)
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
                onFocusChange = { focused ->
                    isFocused = focused
                    onFocusChanged(focused)
                },
                onClick = onClick,
            ),
    ) {
        if (!item.posterUri.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.posterUri)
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

        // Bottom title scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.48f to Color(0x22000000),
                            1.0f to Color(0xD6050609),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = item.title,
                fontSize = 11.sp,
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

        // Subtle playback progress bar along bottom edge (for Watch Next items)
        val progress = item.progressFraction
        if (progress != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color(0x45FFFFFF)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(ShieldColors.FocusOrange),
                )
            }
        }
    }
}
