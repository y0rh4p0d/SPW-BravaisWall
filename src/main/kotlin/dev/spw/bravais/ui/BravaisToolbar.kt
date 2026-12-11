package dev.spw.bravais.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spw.bravais.BravaisController
import dev.spw.bravais.WallSort

/**
 * Compact floating HUD anchored at the top-right of the wall.
 */
@Composable
internal fun BravaisToolbar(
    controller: BravaisController,
    itemCount: Int,
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val barBg = if (darkTheme) Color(0xD9191816) else Color(0xE6F6F3EC)
    val border = if (darkTheme) Color(0x2EFFFFFF) else Color(0x24000000)
    val ink = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1A1816)
    val subInk = if (darkTheme) Color(0x9EF5F2EC) else Color(0x9E1A1816)
    val activeBg = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1A1816)
    val activeInk = if (darkTheme) Color(0xFF141210) else Color(0xFFFAF8F4)
    val idleBg = if (darkTheme) Color(0x18FFFFFF) else Color(0x12000000)

    Row(
        modifier = modifier
            .drawBehind {
                val r = 20.dp.toPx()
                drawRoundRect(color = barBg, cornerRadius = CornerRadius(r))
                drawRoundRect(
                    color = border,
                    topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                    size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                    cornerRadius = CornerRadius(r),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // View switcher: Bravais Collage Wall <-> iOS 8 Flat Coverflow.
        Row(
            modifier = Modifier
                .background(idleBg, RoundedCornerShape(14.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ToolbarChip(
                text = "拼贴墙",
                selected = !controller.coverflowMode,
                activeBg = activeBg,
                activeInk = activeInk,
                idleBg = Color.Transparent,
                idleInk = subInk,
                onClick = { if (controller.coverflowMode) controller.toggleCoverflowMode() }
            )
            ToolbarChip(
                text = "平铺 Coverflow",
                selected = controller.coverflowMode,
                activeBg = activeBg,
                activeInk = activeInk,
                idleBg = Color.Transparent,
                idleInk = subInk,
                onClick = { if (!controller.coverflowMode) controller.toggleCoverflowMode() }
            )
        }

        // Row count switcher in iOS 8 Coverflow mode (2 / 3 / 4 rows).
        if (controller.coverflowMode) {
            ToolbarChip(
                text = "${controller.coverflowRows} 行",
                selected = false,
                activeBg = activeBg,
                activeInk = activeInk,
                idleBg = idleBg,
                idleInk = ink,
                onClick = { controller.cycleCoverflowRows() }
            )
        }

        // Album merge toggle.
        ToolbarChip(
            text = if (controller.mergeAlbums) "合并专辑 ✓" else "单曲模式",
            selected = controller.mergeAlbums,
            activeBg = activeBg,
            activeInk = activeInk,
            idleBg = idleBg,
            idleInk = ink,
            onClick = { controller.toggleMergeAlbums() }
        )

        // Sort order cycler.
        ToolbarChip(
            text = "排序: ${controller.sort.label}",
            selected = controller.sort != WallSort.DEFAULT,
            activeBg = idleBg,
            activeInk = ink,
            idleBg = idleBg,
            idleInk = subInk,
            onClick = { controller.cycleSort() }
        )
        if (controller.sort == WallSort.SHUFFLE) {
            ToolbarChip(
                text = "重排",
                selected = false,
                activeBg = activeBg,
                activeInk = activeInk,
                idleBg = idleBg,
                idleInk = ink,
                onClick = { controller.reshuffle() }
            )
        }

        // Locate now playing.
        val hasPlaying = controller.playingItemIndex >= 0
        ToolbarChip(
            text = "◎ 定位",
            selected = false,
            activeBg = activeBg,
            activeInk = activeInk,
            idleBg = idleBg,
            idleInk = if (hasPlaying) ink else subInk.copy(alpha = 0.55f),
            onClick = { controller.requestLocatePlaying() }
        )

        // Expandable inline search field.
        if (controller.searchOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(idleBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Box(Modifier.width(140.dp).height(18.dp), contentAlignment = Alignment.CenterStart) {
                    if (controller.searchQuery.isEmpty()) {
                        BasicText(
                            text = "搜索专辑、歌曲、艺术家…",
                            style = TextStyle(color = subInk, fontSize = 12.sp)
                        )
                    }
                    BasicTextField(
                        value = controller.searchQuery,
                        onValueChange = { controller.updateSearch(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = ink, fontSize = 12.sp),
                        cursorBrush = SolidColor(ink),
                        modifier = Modifier.width(140.dp)
                    )
                }
                BasicText(
                    text = "✕",
                    modifier = Modifier
                        .clickable { controller.toggleSearch() }
                        .padding(start = 6.dp),
                    style = TextStyle(color = subInk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
            }
        } else {
            ToolbarChip(
                text = "搜索",
                selected = false,
                activeBg = activeBg,
                activeInk = activeInk,
                idleBg = idleBg,
                idleInk = subInk,
                onClick = { controller.toggleSearch() }
            )
        }

        // Open SPW native playback control page directly.
        ToolbarChip(
            text = "播放页 ↗",
            selected = false,
            activeBg = activeBg,
            activeInk = activeInk,
            idleBg = idleBg,
            idleInk = ink,
            onClick = { controller.openNativePlayer() }
        )

        // Immersive fullscreen toggle.
        ToolbarChip(
            text = if (controller.fullscreen) "退出全屏" else "⛶ 全屏",
            selected = controller.fullscreen,
            activeBg = activeBg,
            activeInk = activeInk,
            idleBg = idleBg,
            idleInk = ink,
            onClick = { controller.toggleFullscreen() }
        )

        val unit = if (controller.mergeAlbums) "项" else "首"
        BasicText(
            text = "$itemCount $unit",
            modifier = Modifier.padding(horizontal = 4.dp),
            style = TextStyle(color = subInk, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
    }
}

@Composable
private fun ToolbarChip(
    text: String,
    selected: Boolean,
    activeBg: Color,
    activeInk: Color,
    idleBg: Color,
    idleInk: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .background(if (selected) activeBg else idleBg, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (selected) activeInk else idleInk,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}
