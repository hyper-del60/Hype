@file:OptIn(ExperimentalFoundationApi::class)

package com.mist.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Ripple ke bina tap + long-press; `pressed` se text ko halka dim karte hain. */
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (pressed: Boolean) -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val longClick: (() -> Unit)? = onLongClick?.let { callback ->
        val wrapped: () -> Unit = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            callback()
        }
        wrapped
    }

    Box(
        modifier.combinedClickable(
            interactionSource = source,
            indication = null,
            onLongClick = longClick,
            onClick = onClick
        )
    ) {
        content(pressed)
    }
}

/** A-Z scroller ke liye bucket letter; baaki sab '#' mein. */
fun bucketOf(label: String): Char {
    val c = label.trim().firstOrNull() ?: return '#'
    return if (c.isLetter()) c.uppercaseChar() else '#'
}
