package com.mist.launcher

import android.content.pm.ShortcutInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ActionSheet(
    app: AppEntry,
    pinned: Boolean,
    hidden: Boolean,
    folders: List<Folder>,
    onPin: () -> Unit,
    onMove: (() -> Unit)? = null,
    onHide: () -> Unit,
    onFolder: (Folder) -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
    shortcuts: List<ShortcutInfo> = emptyList(),
    onShortcut: (ShortcutInfo) -> Unit = {},
    limitLabel: String? = null,
    onLimit: (() -> Unit)? = null
) {
    val theme = LocalTheme.current
    val scrimSource = remember { MutableInteractionSource() }
    val cardSource = remember { MutableInteractionSource() }

    Box(
        Modifier
            .fillMaxSize()
            .background(theme.scrim)
            .clickable(interactionSource = scrimSource, indication = null, onClick = onDismiss)
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(theme.sheetBg)
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .clickable(interactionSource = cardSource, indication = null, onClick = {})
                .padding(vertical = 12.dp)
        ) {
            MistText(
                text = app.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                style = TextStyle(
                    color = theme.faint,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            if (shortcuts.isNotEmpty()) {
                shortcuts.forEach { s ->
                    SheetItem(Shortcuts.label(s), { onShortcut(s) })
                }
                Box(
                    Modifier
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                        .fillMaxWidth()
                        .heightIn(min = 1.dp, max = 1.dp)
                        .background(theme.faint.copy(alpha = 0.25f))
                )
            }
            SheetItem(if (pinned) "Remove from home" else "Pin to home", onPin)
            if (pinned && onMove != null) {
                SheetItem("Move on home", onMove)
            }
            folders.forEach { folder ->
                val inFolder = app.key in folder.keys
                SheetItem(
                    label = if (inFolder) "Remove from ${folder.name}" else "Add to ${folder.name}",
                    onClick = { onFolder(folder) }
                )
            }
            SheetItem(if (hidden) "Unhide" else "Hide", onHide)
            if (limitLabel != null && onLimit != null) {
                SheetItem("Daily limit: $limitLabel", onLimit)
            }
            SheetItem("App info", onInfo)
            SheetItem("Uninstall", onUninstall, danger = true)
        }
    }
}

/** Usage Breaker: zyada use hue app ko kholne se pehle halka sa reminder. */
@Composable
fun BreakerSheet(app: AppEntry, minutes: Int, onBreak: () -> Unit, onOpen: () -> Unit) {
    val theme = LocalTheme.current
    val scrimSource = remember { MutableInteractionSource() }
    val cardSource = remember { MutableInteractionSource() }
    val used = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "$minutes min"

    Box(
        Modifier
            .fillMaxSize()
            .background(theme.scrim)
            .clickable(interactionSource = scrimSource, indication = null, onClick = onBreak)
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(32.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(theme.sheetBg)
                .clickable(interactionSource = cardSource, indication = null, onClick = {})
                .padding(28.dp)
        ) {
            MistText(
                text = "TAKE A BREAK?",
                style = TextStyle(
                    color = theme.faint,
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            MistText(
                text = "You've spent $used on ${app.label} today.",
                modifier = Modifier.padding(top = 14.dp, bottom = 22.dp),
                style = TextStyle(
                    color = theme.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Light,
                    lineHeight = 30.sp
                )
            )
            Row {
                Pressable(onClick = onBreak) { pressed ->
                    MistText(
                        text = "Not now",
                        modifier = Modifier
                            .padding(end = 28.dp, top = 4.dp, bottom = 4.dp)
                            .alpha(if (pressed) 0.5f else 1f),
                        style = TextStyle(
                            color = theme.accent,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
                Pressable(onClick = onOpen) { pressed ->
                    MistText(
                        text = "Open anyway",
                        modifier = Modifier
                            .padding(top = 4.dp, bottom = 4.dp)
                            .alpha(if (pressed) 0.5f else 1f),
                        style = TextStyle(
                            color = theme.dim,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetItem(label: String, onClick: () -> Unit, danger: Boolean = false) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) { pressed ->
        MistText(
            text = label,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .alpha(if (pressed) 0.5f else 1f),
            style = TextStyle(
                color = if (danger) Color(0xFFFF6B6B) else theme.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Normal
            )
        )
    }
}
