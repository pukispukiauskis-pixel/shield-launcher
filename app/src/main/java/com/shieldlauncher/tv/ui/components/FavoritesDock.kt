package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shieldlauncher.tv.config.LauncherDefaults
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.ui.theme.ShieldColors

/**
 * Apple TV 4K inspired frosted translucent dark-glass bottom dock bar with 6 wide rounded tiles.
 * Shows the focused app's name cleanly above the dock (or reorder mode hint when moving a tile).
 */
@Composable
fun FavoritesDock(
    dockApps: List<AppInfo>,
    focusedDockApp: AppInfo?,
    reorderingPackage: String?,
    reorderingLabel: String?,
    topBarFocusRequester: FocusRequester,
    focusRequesterFor: (String) -> FocusRequester,
    onDockAppFocused: (AppInfo?) -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onAppOptions: (AppInfo) -> Unit,
    onReorderMove: (Int) -> Unit,
    onReorderConfirm: () -> Unit,
    onReorderCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(24.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        // Focused app name / reorder hint cleanly above the dock
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (reorderingPackage != null && reorderingLabel != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xB8241A0D))
                        .border(1.dp, ShieldColors.AmberPrimary.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Perkėlimas: $reorderingLabel  ·  ◀ ▶ perkelti  ·  OK išsaugoti  ·  Atgal atšaukti",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ShieldColors.AmberBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                AnimatedContent(
                    targetState = focusedDockApp?.label.orEmpty(),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "focusedDockName",
                ) { title ->
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.2.sp,
                            color = ShieldColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Frosted dark-glass dock tray
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ShieldColors.DockGlass,
                            Color(0x9E0C0D12),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ShieldColors.GlassBorder,
                            ShieldColors.GlassHighlight,
                        ),
                    ),
                    shape = dockShape,
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (index in 0 until LauncherDefaults.DOCK_SLOTS) {
                    val app = dockApps.getOrNull(index)
                    if (app != null) {
                        key(app.packageName) {
                            val isMovingThis = reorderingPackage == app.packageName
                            AppTile(
                                app = app,
                                onLaunch = onLaunchApp,
                                onLongPress = onAppOptions,
                                focusScale = 1.09f,
                                showLabelBelow = false,
                                isReordering = isMovingThis,
                                onFocusedChanged = { focused ->
                                    if (focused) {
                                        onDockAppFocused(app)
                                    } else if (focusedDockApp?.packageName == app.packageName) {
                                        onDockAppFocused(null)
                                    }
                                },
                                onReorderMove = { delta ->
                                    // Dock is a single row: only left/right swaps apply
                                    if (delta == -1 || delta == 1) onReorderMove(delta)
                                },
                                onReorderConfirm = onReorderConfirm,
                                onReorderCancel = onReorderCancel,
                                modifier = Modifier.weight(1f),
                                focusModifier = Modifier
                                    .focusRequester(focusRequesterFor(app.packageName))
                                    .focusProperties {
                                        up = topBarFocusRequester
                                    },
                            )
                        }
                    } else {
                        EmptyDockSlot(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDockSlot(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(Color(0x16FFFFFF))
            .border(1.dp, Color(0x18FFFFFF), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+",
            fontSize = 20.sp,
            fontWeight = FontWeight.Light,
            color = ShieldColors.TextMuted.copy(alpha = 0.65f),
        )
    }
}
