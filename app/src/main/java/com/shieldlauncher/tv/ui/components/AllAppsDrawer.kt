package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.ui.ReorderSession
import com.shieldlauncher.tv.ui.theme.LocalAccentColor
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.ui.theme.accentBright
import com.shieldlauncher.tv.ui.theme.accentDarkPillBg
import kotlinx.coroutines.delay

const val DRAWER_GRID_COLUMNS = 5

/**
 * Full-screen frosted dark-glass All Apps drawer overlay opened by pressing D-pad DOWN from the dock.
 * Pressing BACK (or D-pad UP from row 0) closes the drawer and restores focus to the bottom dock.
 */
@Composable
fun AllAppsDrawerOverlay(
    visible: Boolean,
    apps: List<AppInfo>,
    reorderSession: ReorderSession?,
    focusRequesterFor: (String) -> FocusRequester,
    onCloseDrawer: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onAppOptions: (AppInfo) -> Unit,
    onReorderMove: (Int) -> Unit,
    onReorderConfirm: () -> Unit,
    onReorderCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val rows = remember(apps) { apps.chunked(DRAWER_GRID_COLUMNS) }

    // Focus first grid tile when the drawer opens
    LaunchedEffect(visible, apps.firstOrNull()?.packageName) {
        if (visible && reorderSession == null) {
            val first = apps.firstOrNull() ?: return@LaunchedEffect
            listState.scrollToItem(0)
            delay(30L)
            runCatching { focusRequesterFor(first.packageName).requestFocus() }
        }
    }

    // Keep focus locked to the moving tile during Reorder Mode inside the drawer
    LaunchedEffect(visible, reorderSession?.packageName, apps) {
        val session = reorderSession ?: return@LaunchedEffect
        if (!visible || session.isInDock) return@LaunchedEffect
        val idx = apps.indexOfFirst { it.packageName == session.packageName }
        if (idx >= 0) {
            listState.animateScrollToItem(idx / DRAWER_GRID_COLUMNS)
        }
        delay(24L)
        runCatching { focusRequesterFor(session.packageName).requestFocus() }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(170)) { it / 8 },
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ShieldColors.DrawerScrim)
                .padding(horizontal = 44.dp, vertical = 26.dp),
        ) {
            // Drawer header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val accent = LocalAccentColor.current
                val accentBright = accent.accentBright()
                if (reorderSession != null && !reorderSession.isInDock) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent.accentDarkPillBg(alpha = 0.82f))
                            .border(1.dp, accent, RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Perkėlimas: ${reorderSession.label}  ·  ◀ ▶ ▲ ▼ perkelti  ·  OK išsaugoti  ·  Atgal atšaukti",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = accentBright,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Visos programėlės",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ShieldColors.TextPrimary,
                        )
                        Text(
                            text = "${apps.size}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = accent,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    Text(
                        text = "Ilgas OK – parinktys  ·  Atgal – uždaryti",
                        fontSize = 12.sp,
                        color = ShieldColors.TextMuted,
                    )
                }
            }

            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Nerasta matomų programėlių.",
                        fontSize = 14.sp,
                        color = ShieldColors.TextMuted,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(top = 18.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(
                        items = rows,
                        key = { rowIndex, _ -> "drawer_row_$rowIndex" },
                    ) { rowIndex, rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            for (col in 0 until DRAWER_GRID_COLUMNS) {
                                val app = rowApps.getOrNull(col)
                                if (app != null) {
                                    key(app.packageName) {
                                        val isMovingThis =
                                            reorderSession != null &&
                                                !reorderSession.isInDock &&
                                                reorderSession.packageName == app.packageName
                                        AppTile(
                                            app = app,
                                            onLaunch = onLaunchApp,
                                            onLongPress = onAppOptions,
                                            focusScale = 1.07f,
                                            showLabelBelow = true,
                                            isReordering = isMovingThis,
                                            onDpadUp = if (rowIndex == 0) {
                                                {
                                                    onCloseDrawer()
                                                    true
                                                }
                                            } else {
                                                null
                                            },
                                            onReorderMove = onReorderMove,
                                            onReorderConfirm = onReorderConfirm,
                                            onReorderCancel = onReorderCancel,
                                            modifier = Modifier.weight(1f),
                                            focusModifier = Modifier.focusRequester(
                                                focusRequesterFor(app.packageName),
                                            ),
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
