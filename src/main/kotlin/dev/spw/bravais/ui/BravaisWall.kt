package dev.spw.bravais.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.spw.bravais.BravaisController
import dev.spw.bravais.CollageLayout
import dev.spw.bravais.GridFrame
import dev.spw.bravais.WallItem
import dev.spw.bravais.frame
import kotlin.math.abs
import kotlin.math.roundToInt

private val TileGap = 8.dp
private const val LiftMax = 1.04f
private const val LiftGapShare = 0.8f
private val NowPlayingRing = 2.dp
private const val PanColumns = 3

@Immutable
private class ItemSet(private val items: List<WallItem>) {
    val size: Int get() = items.size
    val isNotEmpty: Boolean get() = items.isNotEmpty()
    operator fun get(index: Int): WallItem = items[index]
}

private val TileShade = Brush.verticalGradient(
    0f to Color(0x0D000000),
    0.34f to Color(0x0D000000),
    0.56f to Color(0x3D000000),
    1f to Color(0xEB000000)
)

private const val TileDimAlpha = 0.36f

/**
 * Root wall view: switches between the Bravais Collage Wall and Flat Coverflow,
 * overlays the floating toolbar, and docks the Folia-style Album Seam drawer on the right.
 */
@Composable
fun BravaisWall(controller: BravaisController, darkTheme: Boolean) {
    val background = if (darkTheme) Color(0xFF11100F) else Color(0xFFF4F2EE)
    val items = controller.items
    val selectedAlbum = controller.selectedAlbum
    val fullscreen = controller.fullscreen
    val toolbarTopInset = if (controller.showToolbar) 58.dp else 10.dp
    // Normal mode keeps controls clear of SPW's frosted bottom mini-player;
    // Fullscreen mode leaves space only for the compact floating playback dock.
    val safeBottomInset = if (fullscreen) 76.dp else 108.dp

    BoxWithConstraints(
        Modifier.fillMaxSize().background(background),
        contentAlignment = Alignment.Center
    ) {
        val seamWidth = minOf(380.dp, maxWidth * 0.42f)

        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    controller.loading -> CenteredText("正在读取歌曲…", darkTheme)
                    controller.error != null -> CenteredText(controller.error.orEmpty(), darkTheme)
                    controller.tracks.isEmpty() -> CenteredText("音乐库中还没有歌曲", darkTheme)
                    items.isEmpty() -> CenteredText("没有匹配“${controller.searchQuery}”的结果", darkTheme)
                    controller.coverflowMode -> CoverflowView(
                        controller = controller,
                        items = items,
                        darkTheme = darkTheme,
                        topInset = toolbarTopInset,
                        bottomInset = safeBottomInset
                    )
                    else -> CollageField(controller, items, darkTheme)
                }

                if (controller.showToolbar && !controller.loading && controller.error == null && controller.tracks.isNotEmpty()) {
                    BravaisToolbar(
                        controller = controller,
                        itemCount = items.size,
                        darkTheme = darkTheme,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 14.dp, end = 18.dp)
                            .zIndex(200f)
                    )
                }

                if (fullscreen) {
                    FullscreenPlaybackDock(
                        controller = controller,
                        darkTheme = darkTheme,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .zIndex(210f)
                    )
                }
            }

            if (selectedAlbum != null) {
                AlbumSeamPanel(
                    album = selectedAlbum,
                    controller = controller,
                    darkTheme = darkTheme,
                    bottomInset = safeBottomInset,
                    modifier = Modifier.width(seamWidth)
                )
            }
        }
    }
}

/**
 * Compact floating playback control pill shown only in immersive fullscreen so the user
 * can play/pause, skip tracks, or jump straight into SPW's native full playback interface.
 */
@Composable
private fun FullscreenPlaybackDock(
    controller: BravaisController,
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val barBg = if (darkTheme) Color(0xE0181715) else Color(0xEBFAF8F3)
    val border = if (darkTheme) Color(0x30FFFFFF) else Color(0x26000000)
    val ink = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1A1816)
    val subInk = if (darkTheme) Color(0x9EF5F2EC) else Color(0x9E1A1816)
    val pillBg = if (darkTheme) Color(0x22FFFFFF) else Color(0x14000000)
    val accentBg = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1A1816)
    val accentInk = if (darkTheme) Color(0xFF141210) else Color(0xFFFAF8F4)

    val track = controller.currentTrack
    val cover = track?.let { rememberCover(it.id, 96) }
    val shape = remember { RoundedCornerShape(6.dp) }
    val outline = remember { ClipOutline() }

    Row(
        modifier = modifier
            .drawBehind {
                val r = 24.dp.toPx()
                drawRoundRect(color = barBg, cornerRadius = CornerRadius(r))
                drawRoundRect(
                    color = border,
                    topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                    size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                    cornerRadius = CornerRadius(r),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mini cover + song info; clicking opens SPW's native playback sheet.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .clickable { controller.openNativePlayer() }
                .padding(end = 4.dp)
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clipToShape(shape, outline, rounded = true)
                    .background(if (track != null) fallbackBrush(track.id) else Brush.linearGradient(listOf(pillBg, pillBg))),
                contentAlignment = Alignment.Center
            ) {
                if (cover != null) {
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    BasicText("♪", style = TextStyle(color = subInk, fontSize = 14.sp))
                }
            }
            Column(Modifier.widthIn(min = 90.dp, max = 220.dp)) {
                BasicText(
                    text = track?.title?.ifBlank { "未知歌曲" } ?: "未在播放",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
                BasicText(
                    text = track?.artist?.ifBlank { "未知艺术家" } ?: "点击进入 SPW 播放界面",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = subInk, fontSize = 11.sp)
                )
            }
        }

        DockIconPill("⏮", pillBg, ink) { controller.previousTrack() }
        DockIconPill(
            text = if (controller.isPlaying) "⏸" else "▶",
            bg = accentBg,
            ink = accentInk
        ) { controller.togglePlayPause() }
        DockIconPill("⏭", pillBg, ink) { controller.nextTrack() }

        Box(
            Modifier
                .background(pillBg, RoundedCornerShape(14.dp))
                .clickable { controller.openNativePlayer() }
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            BasicText(
                text = "播放控制 ↗",
                style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            )
        }

        Box(
            Modifier
                .background(pillBg, RoundedCornerShape(14.dp))
                .clickable { controller.exitFullscreen() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            BasicText(
                text = "退出全屏",
                style = TextStyle(color = subInk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}

@Composable
private fun DockIconPill(text: String, bg: Color, ink: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .background(bg, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun CenteredText(text: String, darkTheme: Boolean) {
    BasicText(
        text = text,
        style = TextStyle(
            color = if (darkTheme) Color(0xB3FFFFFF) else Color(0xB31C1917),
            fontSize = 15.sp
        )
    )
}

@Composable
private fun CollageField(
    controller: BravaisController,
    rawItems: List<WallItem>,
    darkTheme: Boolean
) {
    val items = remember(rawItems) { ItemSet(rawItems) }
    val blockCount = CollageLayout.blockCount(items.size)
    val pan = rememberWallPanState()

    BoxWithConstraints(Modifier.fillMaxSize().clipToViewport()) {
        val density = LocalDensity.current
        val gap = with(density) { TileGap.roundToPx() }
        val viewportWidth = with(density) { maxWidth.roundToPx() }
        val viewportHeight = with(density) { maxHeight.roundToPx() }
        val verticalOnly = controller.verticalOnly

        val columns = if (verticalOnly) 1 else minOf(PanColumns, blockCount.coerceAtLeast(1))
        val rows = ((blockCount + columns - 1) / columns).coerceAtLeast(1)
        val metrics = remember(verticalOnly, viewportWidth, gap) {
            if (verticalOnly) {
                WallMetrics.forWidth(viewportWidth, gap)
            } else {
                val cell = with(density) { (maxWidth / 14).coerceIn(72.dp, 112.dp).roundToPx() }
                WallMetrics.forCell(cell, gap)
            }
        }
        val coverBudget = remember(metrics) { CoverDecode.budgetFor(metrics) }
        val textMeasurer = rememberTextMeasurer(cacheSize = 512)

        val stepX = metrics.stepX
        val stepY = metrics.stepY
        val contentWidth = stepX * columns
        val contentHeight = stepY * rows
        val repeatX = columns > 1 && contentWidth >= viewportWidth
        val repeatY = contentHeight >= viewportHeight
        val loop = repeatY

        LaunchedEffect(contentWidth, contentHeight, viewportWidth, viewportHeight, repeatX, repeatY) {
            pan.bounds(
                contentWidth = contentWidth.toFloat(),
                contentHeight = contentHeight.toFloat(),
                viewportWidth = viewportWidth.toFloat(),
                viewportHeight = viewportHeight.toFloat(),
                repeatX = repeatX,
                repeatY = repeatY
            )
        }

        // Locate Now Playing: smoothly pan to the playing track/album and expand it.
        LaunchedEffect(controller.locateRequest) {
            if (controller.locateRequest == 0) return@LaunchedEffect
            val idx = controller.playingItemIndex
            if (idx < 0 || columns <= 0 || rows <= 0 || blockCount <= 0) return@LaunchedEffect
            val targetBlock = idx / CollageLayout.SLOTS_PER_BLOCK
            val targetSlot = idx % CollageLayout.SLOTS_PER_BLOCK
            val targetRow = targetBlock / columns
            val targetCol = targetBlock % columns
            val rect = CollageLayout.layout(targetBlock, targetSlot)[targetSlot]
            val cardW = metrics.span(rect.cols.toFloat()).toFloat()
            val cardH = metrics.span(rect.rows.toFloat()).toFloat()
            val worldX = targetCol * stepX + metrics.startX(rect.x.toFloat())
            val worldY = targetRow * stepY + metrics.startY(rect.y.toFloat())
            val targetX = worldX - (viewportWidth - cardW) / 2f
            val targetY = worldY - (viewportHeight - cardH) / 2f
            controller.expandedKey = "$targetRow:$targetCol:$targetSlot"
            animatePanTo(pan, targetX, targetY, horizontal = columns > 1)
        }

        val columnRange by remember(stepX, columns, repeatX, viewportWidth) {
            derivedStateOf { visibleBlocks(pan.x, stepX, columns, viewportWidth, repeatX) }
        }
        val rowRange by remember(stepY, rows, repeatY, viewportHeight) {
            derivedStateOf { visibleBlocks(pan.y, stepY, rows, viewportHeight, repeatY) }
        }

        ExpandFollow(
            controller = controller,
            pan = pan,
            metrics = metrics,
            columns = columns,
            rows = rows,
            blockCount = blockCount,
            loop = loop,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            margin = with(density) { 20.dp.roundToPx() }
        )

        Box(Modifier.fillMaxSize().wallPan(pan, horizontal = columns > 1)) {
            for ((row, column) in rowRange.flatMap { r -> columnRange.map { c -> r to c } }) {
                key(row, column) {
                    val seat = Math.floorMod(row, rows) * columns + Math.floorMod(column, columns)
                    val blockIndex = if (loop) Math.floorMod(seat, blockCount) else seat
                    if (blockIndex >= blockCount) continue
                    Box(
                        Modifier
                            .offset {
                                IntOffset(
                                    (column * stepX - pan.x).roundToInt(),
                                    (row * stepY - pan.y).roundToInt()
                                )
                            }
                            .width(with(density) { stepX.toDp() })
                            .height(with(density) { stepY.toDp() })
                    ) {
                        CollageBlock(
                            blockIndex = blockIndex,
                            posKey = "$row:$column",
                            items = items,
                            metrics = metrics,
                            controller = controller,
                            darkTheme = darkTheme,
                            coverBudget = coverBudget,
                            textMeasurer = textMeasurer,
                            loop = loop
                        )
                    }
                }
            }
        }
    }
}

private suspend fun animatePanTo(
    pan: WallPanState,
    targetX: Float,
    targetY: Float,
    horizontal: Boolean
) {
    val startX = pan.x
    val startY = pan.y
    var firstFrame = -1L
    while (true) {
        val now = withFrameNanos { it }
        if (firstFrame < 0L) firstFrame = now
        val fraction = ((now - firstFrame) / 320_000_000f).coerceIn(0f, 1f)
        val eased = FastOutSlowInEasing.transform(fraction)
        pan.moveTo(
            startX + (targetX - startX) * eased,
            startY + (targetY - startY) * eased,
            horizontal = horizontal
        )
        if (fraction >= 1f) return
    }
}

@Composable
private fun ExpandFollow(
    controller: BravaisController,
    pan: WallPanState,
    metrics: WallMetrics,
    columns: Int,
    rows: Int,
    blockCount: Int,
    loop: Boolean,
    viewportWidth: Int,
    viewportHeight: Int,
    margin: Int
) {
    val expandedKey = controller.expandedKey
    LaunchedEffect(expandedKey, metrics, columns, rows, blockCount, loop) {
        val key = expandedKey ?: return@LaunchedEffect
        val parts = key.split(':')
        if (parts.size != 3) return@LaunchedEffect
        val row = parts[0].toIntOrNull() ?: return@LaunchedEffect
        val column = parts[1].toIntOrNull() ?: return@LaunchedEffect
        val slot = parts[2].toIntOrNull() ?: return@LaunchedEffect
        if (columns <= 0 || rows <= 0 || blockCount <= 0) return@LaunchedEffect
        if (slot !in 0 until CollageLayout.SLOTS_PER_BLOCK) return@LaunchedEffect

        val seat = Math.floorMod(row, rows) * columns + Math.floorMod(column, columns)
        val blockIndex = if (loop) Math.floorMod(seat, blockCount) else seat
        if (blockIndex !in 0 until blockCount) return@LaunchedEffect

        val rect = CollageLayout.layout(blockIndex, slot)[slot]
        val cardWidth = metrics.span(rect.cols.toFloat()).toFloat()
        val cardHeight = metrics.span(rect.rows.toFloat()).toFloat()
        val left = column * metrics.stepX - pan.x + metrics.startX(rect.x.toFloat())
        val top = row * metrics.stepY - pan.y + metrics.startY(rect.y.toFloat())

        val shiftX = bringIntoViewShift(left, cardWidth, viewportWidth, margin)
            .takeIf { abs(it) >= MinFollowShift } ?: 0f
        val shiftY = bringIntoViewShift(top, cardHeight, viewportHeight, margin)
            .takeIf { abs(it) >= MinFollowShift } ?: 0f
        if (shiftX == 0f && shiftY == 0f) return@LaunchedEffect

        val startX = pan.x
        val startY = pan.y
        val targetX = startX + shiftX
        val targetY = startY + shiftY
        var firstFrame = -1L
        while (true) {
            val now = withFrameNanos { it }
            if (firstFrame < 0L) firstFrame = now
            val fraction = ((now - firstFrame) / FollowDurationNanos).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(fraction)
            val nextX = startX + (targetX - startX) * eased
            val nextY = startY + (targetY - startY) * eased
            pan.moveTo(nextX, nextY, horizontal = true)
            if (abs(pan.x - nextX) > 1f || abs(pan.y - nextY) > 1f) return@LaunchedEffect
            if (fraction >= 1f) return@LaunchedEffect
        }
    }
}

private const val FollowDurationNanos = 240_000_000f
private const val MinFollowShift = 16f

internal fun bringIntoViewShift(start: Float, size: Float, viewport: Int, margin: Int): Float {
    if (viewport <= 0) return 0f
    val roomy = size + margin * 2f <= viewport
    if (!roomy) return start - (viewport - size) / 2f
    if (start < margin) return start - margin
    val end = start + size
    val limit = viewport - margin
    if (end > limit) return end - limit
    return 0f
}

@Composable
private fun CollageBlock(
    blockIndex: Int,
    posKey: String,
    items: ItemSet,
    metrics: WallMetrics,
    controller: BravaisController,
    darkTheme: Boolean,
    coverBudget: Int,
    textMeasurer: TextMeasurer,
    loop: Boolean
) {
    val start = blockIndex * CollageLayout.SLOTS_PER_BLOCK
    val remaining = items.size - start
    val slotCount = when {
        remaining >= CollageLayout.SLOTS_PER_BLOCK -> CollageLayout.SLOTS_PER_BLOCK
        loop && items.isNotEmpty -> CollageLayout.SLOTS_PER_BLOCK
        else -> remaining.coerceAtLeast(0)
    }
    val keyPrefix = "$posKey:"

    val expandedSlot by remember(keyPrefix) {
        derivedStateOf {
            val key = controller.expandedKey ?: return@derivedStateOf -1
            if (!key.startsWith(keyPrefix)) return@derivedStateOf -1
            key.substring(keyPrefix.length).toIntOrNull()?.takeIf { it in 0 until slotCount } ?: -1
        }
    }
    val idle = remember(blockIndex) { CollageLayout.layout(blockIndex, null) }
    val target = remember(blockIndex, expandedSlot) {
        if (expandedSlot < 0) idle else CollageLayout.layout(blockIndex, expandedSlot)
    }
    val targetFrames = remember(target, expandedSlot) {
        target.rects.mapIndexed { slot, rect -> rect.frame(if (slot == expandedSlot) 1f else 0f) }
    }

    var fromFrames by remember(keyPrefix) { mutableStateOf(targetFrames) }
    var toFrames by remember(keyPrefix) { mutableStateOf(targetFrames) }
    val progress = remember(keyPrefix) { Animatable(1f) }
    LaunchedEffect(target) {
        if (targetFrames == toFrames) return@LaunchedEffect
        val shown = progress.value
        fromFrames = fromFrames.mapIndexed { index, frame ->
            frame.towards(toFrames[index], shown)
        }
        toFrames = targetFrames
        progress.snapTo(0f)
        progress.animateTo(1f, tween(if (expandedSlot >= 0) 360 else 280))
    }
    val fraction = progress.asState()

    val density = LocalDensity.current
    val cell = with(density) { metrics.cell.toDp() }

    Box(Modifier.fillMaxSize()) {
        for (slot in 0 until slotCount) {
            val item = items[(start + slot) % items.size]
            val focused = slot == expandedSlot
            WallTile(
                item = item,
                expanded = focused,
                cell = cell,
                corner = controller.cornerRadius.dp,
                showStackEdges = controller.stackEdges && item.isStack,
                darkTheme = darkTheme,
                from = fromFrames[slot],
                to = toFrames[slot],
                fraction = fraction,
                controller = controller,
                coverBudget = coverBudget,
                textMeasurer = textMeasurer,
                modifier = Modifier.tileGeometry(fromFrames[slot], toFrames[slot], metrics, fraction),
                onClick = { controller.toggleExpanded(keyPrefix + slot) },
                onDoubleClick = { controller.openAndPlay(keyPrefix + slot, item) }
            )
        }
    }
}

private fun Modifier.tileGeometry(
    from: GridFrame,
    to: GridFrame,
    metrics: WallMetrics,
    fraction: State<Float>
): Modifier = layout { measurable, _ ->
    val frame = from.towards(to, fraction.value)
    val width = metrics.span(frame.cols)
    val height = metrics.span(frame.rows)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) {
        placeable.place(metrics.startX(frame.x), metrics.startY(frame.y))
    }
}

internal class ClipOutline {
    var width = -1f
    var height = -1f
    var path: Path? = null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WallTile(
    item: WallItem,
    expanded: Boolean,
    cell: Dp,
    corner: Dp,
    showStackEdges: Boolean,
    darkTheme: Boolean,
    from: GridFrame,
    to: GridFrame,
    fraction: State<Float>,
    controller: BravaisController,
    coverBudget: Int,
    textMeasurer: TextMeasurer,
    modifier: Modifier,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit
) {
    val cover = rememberCover(item.coverTrackId, coverBudget)
    val fallback = remember(item.coverTrackId) { fallbackBrush(item.coverTrackId) }
    val shape = remember(corner) { RoundedCornerShape(corner) }
    val outline = remember(corner) { ClipOutline() }
    val rounded = corner > 0.dp
    val playing by remember(item.key) { derivedStateOf { item.containsTrack(controller.playingId) } }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val liftStep = remember(cell, from, to) {
        val longest = maxOf(maxOf(from.cols, to.cols), maxOf(from.rows, to.rows)) * cell.value
        if (longest <= 0f) LiftMax
        else minOf(LiftMax, 1f + 2f * LiftGapShare * TileGap.value / longest)
    }
    val lift = animateFloatAsState(
        targetValue = if (hovered && !expanded) liftStep else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tile-lift"
    )
    val scrim = animateFloatAsState(
        targetValue = if (playing || hovered || expanded) 0f else 1f,
        animationSpec = tween(if (hovered) 170 else 320),
        label = "tile-scrim"
    )
    // Folia Bravais §7.7: stack edges tuck smoothly back under the tile on hover or focus.
    val stackAmount by animateFloatAsState(
        targetValue = if (showStackEdges && !hovered && !expanded) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "tile-stack"
    )

    Box(
        modifier
            .zIndex(if (expanded) 20f else if (hovered) 8f else 0f)
            .hoverable(interaction)
            .hoverLift(lift)
            .drawBehind {
                if (stackAmount > 0.01f) {
                    val r = corner.toPx()
                    val near = 3.dp.toPx() * stackAmount
                    val far = 6.dp.toPx() * stackAmount
                    val nearColor = if (darkTheme) Color(0xFF474440) else Color(0xFFC8C2B8)
                    val farColor = if (darkTheme) Color(0xFF2D2B28) else Color(0xFFDAD5CC)
                    val lineColor = if (darkTheme) Color(0xFF141312) else Color(0xFF8C857B)
                    drawRoundRect(
                        color = farColor,
                        topLeft = Offset(far, far),
                        size = size,
                        cornerRadius = CornerRadius(r)
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(far, far),
                        size = size,
                        cornerRadius = CornerRadius(r),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawRoundRect(
                        color = nearColor,
                        topLeft = Offset(near, near),
                        size = size,
                        cornerRadius = CornerRadius(r)
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(near, near),
                        size = size,
                        cornerRadius = CornerRadius(r),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
            .clipToShape(shape, outline, rounded)
            .background(fallback)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
    ) {
        val veils = Modifier.drawWithContent {
            drawContent()
            drawRect(TileShade)
            drawRect(Color.Black, alpha = TileDimAlpha * scrim.value)
        }
        val art = cover
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().then(veils),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(Modifier.fillMaxSize().then(veils))
        }

        // Top-left track-count badge for merged multi-track albums.
        val badge = item.badgeText
        if (badge != null) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color(0xA6141210), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                BasicText(
                    text = badge,
                    style = TextStyle(
                        color = Color(0xFFF5F2EC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        // Quick action pills on expanded card (inspired by Folia's BravaisFocusCardBody).
        if (expanded) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .background(Color(0xE6F5F2EC), RoundedCornerShape(14.dp))
                        .clickable { controller.playItem(item) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    BasicText(
                        text = if (item is WallItem.AlbumGroup) "▶ 播放专辑" else "▶ 播放",
                        style = TextStyle(
                            color = Color(0xFF141210),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                if (item is WallItem.AlbumGroup) {
                    val opened = controller.selectedAlbum?.key == item.key
                    Box(
                        Modifier
                            .background(Color(0xB8141210), RoundedCornerShape(14.dp))
                            .clickable {
                                if (opened) controller.closeAlbum() else controller.openAlbum(item)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        BasicText(
                            text = if (opened) "收起曲目" else "曲目",
                            style = TextStyle(
                                color = Color(0xFFF5F2EC),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        TileText(
            item = item,
            expanded = expanded,
            cell = cell,
            from = from,
            to = to,
            fraction = fraction,
            lift = lift,
            measurer = textMeasurer
        )

        if (expanded || playing) {
            val stroke = with(LocalDensity.current) { NowPlayingRing.toPx() }
            val ringRadius = with(LocalDensity.current) {
                (corner - NowPlayingRing).coerceAtLeast(0.dp).toPx()
            }
            val ringColor = if (expanded) Color.White else Color(0xCCFFFFFF)
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRoundRect(
                            color = ringColor,
                            topLeft = Offset(stroke, stroke),
                            size = Size(
                                (size.width - 2 * stroke).coerceAtLeast(0f),
                                (size.height - 2 * stroke).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(ringRadius),
                            style = Stroke(width = stroke)
                        )
                    }
            )
        }
    }
}

@Composable
private fun TileText(
    item: WallItem,
    expanded: Boolean,
    cell: Dp,
    from: GridFrame,
    to: GridFrame,
    fraction: State<Float>,
    lift: State<Float>,
    measurer: TextMeasurer
) {
    val focus by remember(from, to) {
        derivedStateOf {
            val shown = fraction.value
            from.focus + (to.focus - from.focus) * shown
        }
    }
    val scale = lift.value
    val titleSize = (CardType.title(cell.value, focus) * scale).sp
    val artistSize = (CardType.artist(cell.value, focus) * scale).sp
    val inset = CardType.inset(cell.value, focus).dp * scale
    val letterSpacing = CardType.letterSpacing(focus).sp
    val titleStyle = remember(titleSize, letterSpacing) {
        TextStyle(
            color = Color(0xFFF7F4EE),
            fontSize = titleSize,
            fontWeight = FontWeight.SemiBold,
            lineHeight = titleSize * 1.06f,
            letterSpacing = letterSpacing
        )
    }
    val artistStyle = remember(artistSize) {
        TextStyle(
            color = Color(0xC7F7F4EE),
            fontSize = artistSize,
            fontWeight = FontWeight.Medium
        )
    }

    val title = item.title
    val subtitle = if (item is WallItem.AlbumGroup && item.year > 0) {
        "${item.subtitle} · ${item.year}"
    } else {
        item.subtitle
    }
    val maxLines = if (expanded) 3 else 2

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val insetPx = inset.toPx()
                val constraints = Constraints(
                    maxWidth = (size.width - 2 * insetPx).roundToInt().coerceAtLeast(1)
                )
                val titleLayout = measurer.measure(
                    text = title,
                    style = titleStyle,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = maxLines,
                    constraints = constraints
                )
                val artistLayout = measurer.measure(
                    text = subtitle,
                    style = artistStyle,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    constraints = constraints
                )
                val gap = CardType.ArtistGap.dp.toPx() * scale
                val block = titleLayout.size.height + gap + artistLayout.size.height
                val top = size.height - insetPx - block
                drawText(titleLayout, topLeft = Offset(insetPx, top))
                drawText(artistLayout, topLeft = Offset(insetPx, top + titleLayout.size.height + gap))
            }
    )
}

private fun Modifier.hoverLift(scale: State<Float>): Modifier = layout { measurable, constraints ->
    val factor = scale.value
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    if (factor == 1f || width <= 0 || height <= 0) {
        val placeable = measurable.measure(constraints)
        layout(width, height) { placeable.place(0, 0) }
    } else {
        val placeable = measurable.measure(
            Constraints.fixed((width * factor).roundToInt(), (height * factor).roundToInt())
        )
        layout(width, height) {
            placeable.place(
                -(placeable.width - width) / 2,
                -(placeable.height - height) / 2
            )
        }
    }
}

internal fun Modifier.clipToShape(shape: Shape, cache: ClipOutline, rounded: Boolean): Modifier =
    if (!rounded) {
        drawWithContent { clipRect { this@drawWithContent.drawContent() } }
    } else {
        drawWithContent {
            val path = cache.path?.takeIf {
                cache.width == size.width && cache.height == size.height
            } ?: Path().apply {
                addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent))
                cache.width = size.width
                cache.height = size.height
                cache.path = this
            }
            clipPath(path) { this@drawWithContent.drawContent() }
        }
    }

internal fun Modifier.clipToViewport(): Modifier = drawWithContent {
    clipRect { this@drawWithContent.drawContent() }
}

internal fun fallbackBrush(id: String): Brush {
    val hue = Math.floorMod(id.fold(0) { acc, char -> acc + char.code }, 360)
    val start = hslColor(hue, 0.52f, 0.52f)
    val end = hslColor((hue + 52) % 360, 0.48f, 0.18f)
    return Brush.linearGradient(listOf(start, end))
}

private fun hslColor(hue: Int, saturation: Float, lightness: Float): Color {
    val c = (1f - abs(2f * lightness - 1f)) * saturation
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = lightness - c / 2f
    val (r, g, b) = when ((hue / 60) % 6) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m)
}
