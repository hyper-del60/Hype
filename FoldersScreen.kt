package com.mist.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Home pe right swipe se khulne wale pop-up folders. Left swipe se band. */
@Composable
fun FoldersScreen(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val theme = LocalTheme.current
    val notifs = NotificationStore.byPackage
    var expandedId by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    val create: () -> Unit = {
        if (state.createFolder(newName)) {
            expandedId = state.folders.lastOrNull()?.id
            newName = ""
            creating = false
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(theme.drawerBg)
            .pointerInput(Unit) {
                var dx = 0f
                val threshold = 80.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = { if (dx < -threshold) state.closeAll() },
                    onHorizontalDrag = { _, amount -> dx += amount }
                )
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            MistText(
                text = "FOLDERS",
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 20.dp),
                style = TextStyle(
                    color = theme.faint,
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Medium
                )
            )

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (state.folders.isEmpty()) {
                    MistText(
                        text = "No folders yet.\nCreate one below, then long-press any app and choose \"Add to ...\".",
                        modifier = Modifier.padding(horizontal = 32.dp),
                        style = TextStyle(
                            color = theme.dim,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Light,
                            lineHeight = 26.sp
                        )
                    )
                }

                state.folders.forEach { folder ->
                    val open = expandedId == folder.id
                    val folderApps = state.folderApps(folder)

                    Pressable(
                        onClick = { expandedId = if (open) null else folder.id },
                        modifier = Modifier.fillMaxWidth()
                    ) { pressed ->
                        Row(
                            Modifier
                                .padding(horizontal = 32.dp, vertical = 12.dp)
                                .alpha(if (pressed) 0.5f else 1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MistText(
                                text = folder.name,
                                style = TextStyle(
                                    color = theme.text,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Light
                                )
                            )
                            Spacer(Modifier.width(12.dp))
                            MistText(
                                text = "${folderApps.size}",
                                style = TextStyle(color = theme.faint, fontSize = 15.sp)
                            )
                        }
                    }

                    if (open) {
                        if (folderApps.isEmpty()) {
                            MistText(
                                text = "Empty. Long-press an app and choose \"Add to ${folder.name}\".",
                                modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
                                style = TextStyle(color = theme.faint, fontSize = 15.sp)
                            )
                        }
                        folderApps.forEach { app ->
                            AppRow(
                                app = app,
                                dot = state.showDots && notifs.containsKey(app.packageName),
                                dotCount = if (state.extras.notifCounts) notifs[app.packageName]?.size ?: 0 else 0,
                                onClick = { onLaunch(app) },
                                onLongClick = { state.sheetApp = app }
                            )
                        }
                        Pressable(
                            onClick = {
                                state.deleteFolder(folder.id)
                                expandedId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { pressed ->
                            MistText(
                                text = "Delete folder",
                                modifier = Modifier
                                    .padding(horizontal = 32.dp, vertical = 10.dp)
                                    .alpha(if (pressed) 0.5f else 1f),
                                style = TextStyle(color = Color(0xFFFF6B6B), fontSize = 15.sp)
                            )
                        }
                    }
                }
            }

            Box(Modifier.padding(horizontal = 32.dp, vertical = 16.dp)) {
                if (creating) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            singleLine = true,
                            textStyle = TextStyle(color = theme.text, fontSize = 18.sp).withFont(),
                            cursorBrush = SolidColor(theme.text),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { create() }),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(theme.field)
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (newName.isEmpty()) {
                                        MistText(
                                            text = "Folder name",
                                            style = TextStyle(color = theme.faint, fontSize = 18.sp)
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        Pressable(onClick = create) { pressed ->
                            MistText(
                                text = "Create",
                                modifier = Modifier
                                    .padding(start = 16.dp)
                                    .alpha(if (pressed) 0.5f else 1f),
                                style = TextStyle(
                                    color = theme.accent,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                } else if (state.folders.size < LauncherState.MAX_FOLDERS) {
                    Pressable(onClick = { creating = true }) { pressed ->
                        MistText(
                            text = "+ New folder",
                            modifier = Modifier.alpha(if (pressed) 0.5f else 1f),
                            style = TextStyle(
                                color = theme.accent,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }
    }
}
