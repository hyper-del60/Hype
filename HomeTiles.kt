package com.mist.launcher

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tile ka naap (dp, scale 1.0 par): ek app ka cell, cell ke beech gap, aur dono taraf ka padding.
private const val CELL_W = 66f
private const val CELL_GAP = 6f
private const val SIDE_PAD = 20f
private const val ICON_BASE = 38f

/** Tile ki shape: Pill, Rounded, Angled (cut corners, thoda triangle jaisa look) ya Square. */
fun tileShapeOf(shape: Int): Shape = when (shape) {
    LauncherState.TILE_ROUNDED -> RoundedCornerShape(26.dp)
    LauncherState.TILE_ANGLED -> CutCornerShape(topStart = 26.dp, topEnd = 6.dp, bottomEnd = 26.dp, bottomStart = 6.dp)
    LauncherState.TILE_SQUARE -> RoundedCornerShape(6.dp)
    else -> RoundedCornerShape(percent = 50)
}

/** Home par folders ko glass tiles bana kar dikhata hai (Settings > Folder tiles se control hota hai). */
@Composable
fun HomeTiles(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    if (!state.tilesOn) return
    val tiles = state.tileFolders()
    if (tiles.isEmpty()) return

    var openId by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((10f * state.tileScale).dp)
    ) {
        tiles.forEach { (folder, apps) ->
            FolderTile(
                state = state,
                title = folder.name,
                apps = apps,
                // Compact folders: title dabao = wahin khulta / band hota hai. Lamba dabao = poora folders screen.
                onTitleClick = {
                    if (Zen.compactFolders) {
                        openId = if (openId == folder.id) null else folder.id
                    } else {
                        state.openFolders()
                    }
                },
                onTitleLongClick = { state.openFolders() },
                expanded = openId == folder.id,
                onLaunch = onLaunch,
                onLongPress = { state.sheetApp = it }
            )
        }
    }
}

/** Ek glass tile. Chuni hui size screen ki chaudai se badi ho to apne aap utni hi rehti hai jitni screen mein aaye. */
@Composable
fun FolderTile(
    state: LauncherState,
    title: String,
    apps: List<AppEntry>,
    onTitleClick: () -> Unit = {},
    onTitleLongClick: (() -> Unit)? = null,
    expanded: Boolean = true,
    onLaunch: (AppEntry) -> Unit = {},
    onLongPress: (AppEntry) -> Unit = {}
) {
    val theme = LocalTheme.current
    val cols = state.tileCols
    val baseWidth = cols * CELL_W + (cols - 1) * CELL_GAP + 2f * SIDE_PAD

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val s = minOf(state.tileScale, maxWidth.value / baseWidth)
        val shape = tileShapeOf(state.tileShape)
        val glass = when (state.tileGlass) {
            0 -> 0.5f
            1 -> 1f
            2 -> 1.9f
            else -> 3.2f
        }
        val top = (0.14f * glass).coerceAtMost(0.92f)
        val bottom = (0.05f * glass).coerceAtMost(0.92f)
        val edge = if (theme.darkIcons) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.3f)

        CompositionLocalProvider(LocalIconScale provides s) {
            Column(
                Modifier
                    .width((baseWidth * s).dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = top), Color.White.copy(alpha = bottom))
                        )
                    )
                    .then(if (state.tileBorder) Modifier.border(1.dp, edge, shape) else Modifier)
                    .padding(horizontal = (SIDE_PAD * s).dp, vertical = (12f * s).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val compact = Zen.compactFolders
                val showApps = !compact || expanded
                if (state.tileTitle || compact) {
                    Pressable(onClick = onTitleClick, onLongClick = onTitleLongClick) {
                        MistText(
                            text = if (compact) {
                                title + "  ·  " + apps.size + (if (expanded) "  ▴" else "  ▾")
                            } else {
                                title
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = theme.text,
                                fontSize = (14f * s).sp,
                                fontWeight = FontWeight.Medium,
                                shadow = theme.shadow
                            )
                        )
                    }
                    if (showApps) {
                        Spacer(Modifier.height((6f * s).dp))
                    }
                }
                AnimatedVisibility(visible = showApps) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy((CELL_GAP * s).dp, Alignment.CenterHorizontally)
                ) {
                    apps.take(cols).forEach { app ->
                        Pressable(
                            onClick = { onLaunch(app) },
                            onLongClick = { onLongPress(app) }
                        ) {
                            Column(
                                Modifier.width((CELL_W * s).dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AppIcon(app, ICON_BASE.dp)
                                if (state.tileNames && Zen.labelMode != 2) {
                                    Spacer(Modifier.height((4f * s).dp))
                                    MistText(
                                        text = app.label,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(
                                            color = theme.text,
                                            fontSize = (11.5f * s * Zen.labelScale()).sp,
                                            textAlign = TextAlign.Center,
                                            shadow = theme.shadow
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
