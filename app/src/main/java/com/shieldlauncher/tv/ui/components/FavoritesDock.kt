package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shieldlauncher.tv.config.LauncherDefaults
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.ui.theme.ShieldColors

/**
 * Compact frosted-glass horizontal bottom dock holding 6 favorite apps,
 * plus a subtle "↓ Visos programėlės (N)" hint underneath.
 */
@Composable
fun FavoritesDock(
    dockApps: List<AppInfo>,
    totalVisibleAppsCount: Int,
    focusedDockApp: AppInfo?,
    monochromeDockEnabled: Boolean,
    isHistoryStripVisible: Boolean,
    reorderingPackage: String?,
    reorderingLabel: String?,
    historyFirstFocusRequester: FocusRequester,
    topBarFocusRequester: FocusRequester,
    hasHistoryForPackage: (String) -> Boolean,
    focusRequesterFor: (String) -> FocusRequester,
    onDockAppFocused: (AppInfo?) -> Unit,
    onOpenAllAppsDrawer: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onAppOptions: (AppInfo) -> Unit,
    onReorderMove: (Int) -> Unit,
    onReorderConfirm: () -> Unit,
    onReorderCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Reorder mode hint OR subtle focused app label (hidden when WatchHistoryStrip already displays it)
        if (reorderingPackage != null && reorderingLabel != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.Start)
                    .padding(start = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC241508))
                    .border(1.dp, ShieldColors.FocusOrange.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 13.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Perkėlimas: $reorderingLabel  ·  ◀ ▶ perkelti  ·  OK išsaugoti  ·  Atgal atšaukti",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = ShieldColors.AmberBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (!isHistoryStripVisible) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                AnimatedContent(
                    targetState = focusedDockApp?.label.orEmpty(),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "focusedDockName",
                ) { title ->
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.2.sp,
                            color = ShieldColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        } else {
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Compact frosted dark-glass dock tray
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ShieldColors.DockGlass,
                            Color(0xA80B0C11),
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            val appHasHistory = hasHistoryForPackage(app.packageName)

                            AppTile(
                                app = app,
                                onLaunch = onLaunchApp,
                                onLongPress = onAppOptions,
                                focusScale = 1.08f,
                                showLabelBelow = false,
                                monochromeWhenUnfocused = monochromeDockEnabled,
                                isReordering = isMovingThis,
                                onFocusedChanged = { focused ->
                                    if (focused) {
                                        onDockAppFocused(app)
                                    } else if (focusedDockApp?.packageName == app.packageName) {
                                        onDockAppFocused(null)
                                    }
                                },
                                onDpadDown = {
                                    onOpenAllAppsDrawer()
                                    true
                                },
                                onReorderMove = { delta ->
                                    if (delta == -1 || delta == 1) onReorderMove(delta)
                                },
                                onReorderConfirm = onReorderConfirm,
                                onReorderCancel = onReorderCancel,
                                modifier = Modifier.weight(1f),
                                focusModifier = Modifier
                                    .focusRequester(focusRequesterFor(app.packageName))
                                    .focusProperties {
                                        up = if (isHistoryStripVisible && appHasHistory) {
                                            historyFirstFocusRequester
                                        } else {
                                            topBarFocusRequester
                                        }
                                    },
                            )
                        }
                    } else {
                        EmptyDockSlot(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Subtle "↓ Visos programėlės (N)" hint below the dock
        Text(
            text = "↓  Visos programėlės ($totalVisibleAppsCount)",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp,
            color = ShieldColors.TextMuted.copy(alpha = 0.85f),
            modifier = Modifier
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onOpenAllAppsDrawer() })
                }
                .padding(horizontal = 12.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyDockSlot(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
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
