package com.shieldlauncher.tv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Single-target D-pad friendly modifier supporting:
 * - Short-press OK/Enter -> [onClick] (only fires if this element received the matching ACTION_DOWN)
 * - Long-press OK/Enter or Menu key -> [onLongClick]
 * - Optional [onDpadDown] / [onDpadUp] interception (e.g., opening/closing the All Apps drawer)
 * - Pointer/mouse tap & long-press via [pointerInput] without adding a duplicate focus target
 * - Interactive Reorder Mode ([isReordering] = true):
 *   Left/Right/Up/Down swap positions, OK confirms, Back cancels.
 */
fun Modifier.tvFocusableAction(
    onFocusChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onDpadDown: (() -> Boolean)? = null,
    onDpadUp: (() -> Boolean)? = null,
    isReordering: Boolean = false,
    onReorderMove: ((delta: Int) -> Unit)? = null,
    onReorderConfirm: (() -> Unit)? = null,
    onReorderCancel: (() -> Unit)? = null,
): Modifier = composed {
    var keyDownReceived by remember { mutableStateOf(false) }
    var backDownReceived by remember { mutableStateOf(false) }
    var longPressHandled by remember { mutableStateOf(false) }

    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongClick by rememberUpdatedState(onLongClick)
    val latestOnDpadDown by rememberUpdatedState(onDpadDown)
    val latestOnDpadUp by rememberUpdatedState(onDpadUp)
    val latestIsReordering by rememberUpdatedState(isReordering)
    val latestOnReorderMove by rememberUpdatedState(onReorderMove)
    val latestOnReorderConfirm by rememberUpdatedState(onReorderConfirm)
    val latestOnReorderCancel by rememberUpdatedState(onReorderCancel)

    this
        .onFocusChanged { state ->
            if (!state.isFocused) {
                keyDownReceived = false
                backDownReceived = false
                longPressHandled = false
            }
            onFocusChange(state.isFocused)
        }
        .onPreviewKeyEvent { event ->
            val native = event.nativeKeyEvent
            val isConfirmKey = native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                native.keyCode == KeyEvent.KEYCODE_ENTER ||
                native.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

            if (latestIsReordering) {
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            latestOnReorderMove?.invoke(-1)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            latestOnReorderMove?.invoke(1)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            latestOnReorderMove?.invoke(-5)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            latestOnReorderMove?.invoke(5)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_BACK -> {
                        when (native.action) {
                            KeyEvent.ACTION_DOWN -> backDownReceived = true
                            KeyEvent.ACTION_UP -> {
                                if (backDownReceived) {
                                    backDownReceived = false
                                    latestOnReorderCancel?.invoke()
                                }
                            }
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        when (native.action) {
                            KeyEvent.ACTION_DOWN -> {
                                if (native.repeatCount == 0) {
                                    keyDownReceived = true
                                }
                            }

                            KeyEvent.ACTION_UP -> {
                                if (keyDownReceived) {
                                    keyDownReceived = false
                                    latestOnReorderConfirm?.invoke()
                                }
                            }
                        }
                        return@onPreviewKeyEvent true
                    }
                }
                return@onPreviewKeyEvent true
            }

            if (native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
                native.action == KeyEvent.ACTION_DOWN &&
                latestOnDpadDown != null
            ) {
                if (latestOnDpadDown?.invoke() == true) {
                    return@onPreviewKeyEvent true
                }
            }

            if (native.keyCode == KeyEvent.KEYCODE_DPAD_UP &&
                native.action == KeyEvent.ACTION_DOWN &&
                latestOnDpadUp != null
            ) {
                if (latestOnDpadUp?.invoke() == true) {
                    return@onPreviewKeyEvent true
                }
            }

            if (native.keyCode == KeyEvent.KEYCODE_MENU &&
                native.action == KeyEvent.ACTION_DOWN &&
                latestOnLongClick != null
            ) {
                latestOnLongClick?.invoke()
                return@onPreviewKeyEvent true
            }

            if (isConfirmKey) {
                when (native.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (native.repeatCount == 0) {
                            keyDownReceived = true
                            longPressHandled = false
                        } else if (keyDownReceived &&
                            native.repeatCount >= 2 &&
                            !longPressHandled &&
                            latestOnLongClick != null
                        ) {
                            longPressHandled = true
                            keyDownReceived = false
                            latestOnLongClick?.invoke()
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.ACTION_UP -> {
                        val shouldClick = keyDownReceived && !longPressHandled
                        keyDownReceived = false
                        longPressHandled = false
                        if (shouldClick) {
                            latestOnClick()
                        }
                        return@onPreviewKeyEvent true
                    }
                }
            }
            false
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    if (latestIsReordering) {
                        latestOnReorderConfirm?.invoke()
                    } else {
                        latestOnClick()
                    }
                },
                onLongPress = {
                    if (!latestIsReordering) {
                        latestOnLongClick?.invoke()
                    }
                },
            )
        }
        .focusable()
}
