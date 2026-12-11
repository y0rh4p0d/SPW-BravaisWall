package dev.spw.bravais.ui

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.spw.bravais.BravaisController
import dev.spw.bravais.WallItem
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val HoverCaptionShade = Brush.verticalGradient(
    0f to Color.Transparent,
    0.45f to Color(0x28000000),
    1f to Color(0xDC000000)
)

/**
 * iOS 8-style flat tiled Coverflow wall:
 *
 * Pure, full-bleed square album covers tiled seamlessly across 2–4 horizontal rows
 * (default 3 rows, like iOS 7/8 landscape Music), scrolling horizontally via mouse wheel
 * or drag+fling. At rest covers stay completely clean; hovering reveals title/artist and a
 * quick play control; clicking an album opens the right-side Folia tracklist panel.
 */
@Composable
internal fun CoverflowView(
    controller: BravaisController,
    items: List<WallItem>,
    darkTheme: Boolean,
    topInset: Dp,
    bottomInset: Dp,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val scope = rememberCoroutineScope()
    val rows = controller.coverflowRows.coerceIn(2, 4)
    val corner = controller.cornerRadius.dp
    var scrollX by remember { mutableFloatStateOf(0f) }
    var glideJob by remember { mutableStateOf<Job?>(null) }

    fun stopGlide() {
        glideJob?.cancel()
        glideJob = null
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToViewport()
    ) {
        val density = LocalDensity.current
        val viewportWidth = with(density) { maxWidth.roundToPx() }
        val viewportHeight = with(density) { maxHeight.roundToPx() }
        val topPx = with(density) { topInset.roundToPx() }
        val bottomPx = with(density) { bottomInset.roundToPx() }
        val edgePad = with(density) { 10.dp.roundToPx() }
        val gap = with(density) { (if (corner > 0.dp) 6.dp else 3.dp).roundToPx() }

        val stageHeight = (viewportHeight - topPx - bottomPx).coerceAtLeast(160)
        val tilePx = CoverflowGeometry.tileSize(stageHeight, rows, gap)
        val tileDp = with(density) { tilePx.toDp() }
        val stepX = CoverflowGeometry.stepX(tilePx, gap)
        val stepY = tilePx + gap
        val columns = CoverflowGeometry.columnCount(items.size, rows)
        val contentWidth = CoverflowGeometry.contentWidth(columns, tilePx, gap) + edgePad * 2
        val maxScroll = CoverflowGeometry.maxScrollX(contentWidth, viewportWidth)

        // Vertically center the tiled band inside the safe stage.
        val bandHeight = rows * tilePx + (rows - 1) * gap
        val originY = topPx + ((stageHeight - bandHeight) / 2).coerceAtLeast(0)
        // Horizontally center if the whole library fits inside one screen.
        val originX = if (contentWidth < viewportWidth) (viewportWidth - contentWidth) / 2 + edgePad else edgePad

        val coverBudget = remember(tilePx) {
            val needed = (tilePx * 1.1f).roundToInt()
            ((needed + 63) and -64).coerceAtLeast(192)
        }

        // Clamp scrollX whenever catalog size, rows, or window size changes.
        LaunchedEffect(maxScroll) {
            if (scrollX > maxScroll) scrollX = maxScroll
            if (scrollX < 0f) scrollX = 0f
        }

        // Locate Now Playing: smoothly glide horizontally to center the playing album/track.
        LaunchedEffect(controller.locateRequest) {
            if (controller.locateRequest == 0) return@LaunchedEffect
            val idx = controller.playingItemIndex
            if (idx !in items.indices) return@LaunchedEffect
            stopGlide()
            val target = CoverflowGeometry.scrollXToCenter(
                index = idx,
                rows = rows,
                tileSize = tilePx,
                gap = gap,
                viewportWidth = viewportWidth,
                columns = columns
            ).coerceIn(0f, maxScroll)
            val start = scrollX
            var firstFrame = -1L
            while (true) {
                val now = withFrameNanos { it }
                if (firstFrame < 0L) firstFrame = now
                val f = ((now - firstFrame) / 320_000_000f).coerceIn(0f, 1f)
                val eased = FastOutSlowInEasing.transform(f)
                scrollX = (start + (target - start) * eased).coerceIn(0f, maxScroll)
                if (f >= 1f) break
            }
        }

        val visibleCols by remember(stepX, columns, viewportWidth, originX) {
            derivedStateOf {
                CoverflowGeometry.visibleColumns(
                    scrollX = (scrollX - originX).coerceAtLeast(0f),
                    stepX = stepX,
                    columns = columns,
                    viewportWidth = viewportWidth
                )
            }
        }

        val wheelStepPx = with(density) { 108.dp.toPx() }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(maxScroll, wheelStepPx, topPx) {
                    val tracker = VelocityTracker()
                    var dragging = false
                    var lastX = 0f
                    var travelled = 0f
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            when (event.type) {
                                PointerEventType.Scroll -> {
                                    val dx = event.changes.fold(0f) { acc, c -> acc + c.scrollDelta.x }
                                    val dy = event.changes.fold(0f) { acc, c -> acc + c.scrollDelta.y }
                                    // Both vertical and horizontal wheel scroll horizontally along the iOS 8 wall.
                                    val delta = if (abs(dx) > abs(dy)) dx else dy
                                    if (delta != 0f && maxScroll > 0f) {
                                        stopGlide()
                                        scrollX = (scrollX + delta * wheelStepPx).coerceIn(0f, maxScroll)
                                        event.changes.forEach { it.consume() }
                                    }
                                }

                                PointerEventType.Press -> {
                                    stopGlide()
                                    dragging = false
                                    travelled = 0f
                                    tracker.resetTracking()
                                    event.changes.firstOrNull()?.let { c ->
                                        lastX = c.position.x
                                        tracker.addPosition(c.uptimeMillis, c.position)
                                    }
                                }

                                PointerEventType.Move -> {
                                    val change = event.changes.firstOrNull() ?: continue
                                    if (!change.pressed) continue
                                    val dx = change.position.x - lastX
                                    lastX = change.position.x
                                    travelled += abs(dx)
                                    if (!dragging && travelled > viewConfiguration.touchSlop) dragging = true
                                    if (dragging && maxScroll > 0f) {
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        scrollX = (scrollX - dx).coerceIn(0f, maxScroll)
                                        event.changes.forEach { it.consume() }
                                    }
                                }

                                PointerEventType.Release -> {
                                    if (dragging && maxScroll > 0f) {
                                        val vx = -tracker.calculateVelocity().x
                                        if (abs(vx) > 220f) {
                                            glideJob = scope.launch {
                                                var speed = vx
                                                var prevFrame = 0L
                                                while (abs(speed) > 28f) {
                                                    withFrameNanos { now ->
                                                        if (prevFrame != 0L) {
                                                            val dt = (now - prevFrame) / 1_000_000_000f
                                                            speed *= exp(-4.2f * dt)
                                                            val before = scrollX
                                                            scrollX = (scrollX + speed * dt).coerceIn(0f, maxScroll)
                                                            if (scrollX == before) speed = 0f
                                                        }
                                                        prevFrame = now
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    dragging = false
                                    travelled = 0f
                                }
                            }
                        }
                    }
                }
        ) {
            for (col in visibleCols) {
                for (row in 0 until rows) {
                    val idx = CoverflowGeometry.itemIndex(col, row, rows)
                    if (idx !in items.indices) continue
                    val item = items[idx]
                    key(col, row) {
                        val x = (originX + col * stepX - scrollX).roundToInt()
                        val y = originY + row * stepY
                        val selected = controller.selectedAlbum?.key == item.key
                        val playing = item.containsTrack(controller.playingId)
                        IosCoverTile(
                            item = item,
                            sizeDp = tileDp,
                            corner = corner,
                            selected = selected,
                            playing = playing,
                            coverBudget = coverBudget,
                            modifier = Modifier.offset { IntOffset(x, y) },
                            onClick = {
                                when (item) {
                                    is WallItem.AlbumGroup -> {
                                        if (controller.selectedAlbum?.key == item.key) {
                                            controller.closeAlbum()
                                        } else {
                                            controller.openAlbum(item)
                                        }
                                    }
                                    is WallItem.SingleTrack -> controller.playItem(item)
                                }
                            },
                            onDoubleClick = { controller.playItem(item) },
                            onQuickPlay = { controller.playItem(item) }
                        )
                    }
                }
            }

            // Sleek horizontal scrollbar at the top-left (strictly clear of SPW's bottom mini-player).
            if (maxScroll > 0f) {
                val trackInk = if (darkTheme) Color(0x88F5F2EC) else Color(0x881A1816)
                val trackBg = if (darkTheme) Color(0x22FFFFFF) else Color(0x18000000)
                val thumbFrac = (viewportWidth.toFloat() / contentWidth.coerceAtLeast(1)).coerceIn(0.08f, 1f)
                val progress = (scrollX / maxScroll).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = if (controller.showToolbar) 26.dp else 10.dp)
                        .fillMaxWidth(0.24f)
                        .height(12.dp)
                        .zIndex(150f)
                        .pointerInput(maxScroll) {
                            awaitPointerEventScope {
                                while (true) {
                                    val e = awaitPointerEvent()
                                    if (e.type == PointerEventType.Press ||
                                        (e.type == PointerEventType.Move && e.changes.any { it.pressed })
                                    ) {
                                        val px = e.changes.firstOrNull()?.position?.x ?: continue
                                        val f = (px / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        stopGlide()
                                        scrollX = f * maxScroll
                                        e.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .drawBehind {
                            val h = 4.dp.toPx()
                            val y = (size.height - h) / 2f
                            drawRoundRect(
                                color = trackBg,
                                topLeft = Offset(0f, y),
                                size = Size(size.width, h),
                                cornerRadius = CornerRadius(h / 2f)
                            )
                            val thumbW = size.width * thumbFrac
                            val thumbX = (size.width - thumbW) * progress
                            drawRoundRect(
                                color = trackInk,
                                topLeft = Offset(thumbX, y),
                                size = Size(thumbW, h),
                                cornerRadius = CornerRadius(h / 2f)
                            )
                        }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosCoverTile(
    item: WallItem,
    sizeDp: Dp,
    corner: Dp,
    selected: Boolean,
    playing: Boolean,
    coverBudget: Int,
    modifier: Modifier,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val cover = rememberCover(item.coverTrackId, coverBudget)
    val fallback = remember(item.coverTrackId) { fallbackBrush(item.coverTrackId) }
    val shape = remember(corner) { RoundedCornerShape(corner) }
    val outline = remember(corner) { ClipOutline() }
    val rounded = corner > 0.dp
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val lift = animateFloatAsState(
        targetValue = if (hovered) 1.045f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "ios-cover-lift"
    )

    Box(
        modifier
            .zIndex(if (hovered) 12f else if (selected || playing) 4f else 0f)
            .size(sizeDp)
            .hoverable(interaction)
            .layout { measurable, constraints ->
                val factor = lift.value
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                if (factor == 1f || w <= 0 || h <= 0) {
                    val p = measurable.measure(constraints)
                    layout(w, h) { p.place(0, 0) }
                } else {
                    val p = measurable.measure(
                        Constraints.fixed((w * factor).roundToInt(), (h * factor).roundToInt())
                    )
                    layout(w, h) {
                        p.place(-(p.width - w) / 2, -(p.height - h) / 2)
                    }
                }
            }
            .drawBehind {
                if (hovered) {
                    val pad = 8.dp.toPx()
                    val r = corner.toPx()
                    drawRoundRect(
                        color = Color(0x44000000),
                        topLeft = Offset(-pad * 0.3f, pad * 0.35f),
                        size = Size(size.width + pad * 0.6f, size.height + pad * 0.45f),
                        cornerRadius = CornerRadius(r + 4.dp.toPx())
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
        val art = cover
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        // Playing badge in top-left corner.
        if (playing) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color(0xD9141210), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                BasicText(
                    text = "▶",
                    style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        // Pure artwork at rest (iOS 8 look); clean metadata + quick play appear on hover.
        if (hovered) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawRect(HoverCaptionShade)
                        drawContent()
                    }
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .background(Color(0xEBF5F2EC), RoundedCornerShape(14.dp))
                        .clickable(onClick = onQuickPlay)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    BasicText(
                        text = "▶",
                        style = TextStyle(
                            color = Color(0xFF141210),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 8.dp)
                ) {
                    BasicText(
                        text = item.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = Color(0xFFF7F4EE),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 15.sp
                        )
                    )
                    val sub = if (item is WallItem.AlbumGroup && item.tracks.size > 1) {
                        "${item.subtitle} · ${item.tracks.size} 首"
                    } else {
                        item.subtitle
                    }
                    BasicText(
                        text = sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = Color(0xCCF7F4EE),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }

        // Crisp border when selected, hovered, or currently playing.
        if (playing || selected || hovered) {
            val stroke = with(LocalDensity.current) { (if (playing || selected) 2.5.dp else 1.5.dp).toPx() }
            val r = with(LocalDensity.current) { (corner - 1.dp).coerceAtLeast(0.dp).toPx() }
            val color = if (playing || selected) Color.White else Color(0xBBFFFFFF)
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(
                                (size.width - stroke).coerceAtLeast(0f),
                                (size.height - stroke).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(r),
                            style = Stroke(width = stroke)
                        )
                    }
            )
        }
    }
}
