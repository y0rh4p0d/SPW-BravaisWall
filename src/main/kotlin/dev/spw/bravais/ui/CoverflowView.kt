package dev.spw.bravais.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.spw.bravais.BravaisController
import dev.spw.bravais.WallCatalog
import dev.spw.bravais.WallItem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 2D Flat Coverflow view supporting both merged albums and single tracks.
 *
 * Strictly avoids offscreen `graphicsLayer` around artwork so SPW's Skia backend
 * renders covers cleanly at 60 fps.
 */
@Composable
internal fun CoverflowView(
    controller: BravaisController,
    items: List<WallItem>,
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val scope = rememberCoroutineScope()
    val focus = remember { Animatable(0f) }
    var wheelSnapJob by remember { mutableStateOf<Job?>(null) }

    // Keep focus inside bounds when filtering or toggling album merge.
    LaunchedEffect(items.size) {
        val clamped = focus.value.coerceIn(0f, (items.size - 1).toFloat())
        if (clamped != focus.value) focus.snapTo(clamped)
    }

    // Respond to "Locate Now Playing" button in the toolbar.
    LaunchedEffect(controller.locateRequest) {
        if (controller.locateRequest == 0) return@LaunchedEffect
        val target = controller.playingItemIndex
        if (target in items.indices) {
            focus.animateTo(
                targetValue = target.toFloat(),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    fun glideTo(index: Int) {
        val clamped = index.coerceIn(0, items.lastIndex)
        wheelSnapJob?.cancel()
        scope.launch {
            focus.animateTo(
                targetValue = clamped.toFloat(),
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val centeredIndex by remember(items.size) {
        derivedStateOf { focus.value.roundToInt().coerceIn(0, items.lastIndex) }
    }
    val centeredItem = items[centeredIndex]
    val corner = controller.cornerRadius.dp
    val ink = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1C1917)
    val subInk = if (darkTheme) Color(0xA6F5F2EC) else Color(0xA61C1917)
    val pillBg = if (darkTheme) Color(0x22FFFFFF) else Color(0x16000000)
    val accentBg = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1C1917)
    val accentInk = if (darkTheme) Color(0xFF141210) else Color(0xFFFAF8F4)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToViewport()
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val heroPx = CoverflowGeometry.heroSize(widthPx, heightPx)
        val coverBudget = remember(heroPx) {
            val needed = (heroPx * 1.15f).roundToInt()
            ((needed + 63) and -64).coerceAtLeast(256)
        }
        val deckCenterY = heightPx * 0.45f

        val visibleRange by remember(items.size, widthPx, heroPx) {
            derivedStateOf { CoverflowGeometry.visibleRange(focus.value, items.size, widthPx, heroPx) }
        }

        // Interactive deck area: handles horizontal drag + fling and mouse wheel (vertical or horizontal).
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(items.size, heroPx) {
                    val tracker = VelocityTracker()
                    var dragging = false
                    var lastX = 0f
                    var travelled = 0f
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            when (event.type) {
                                PointerEventType.Scroll -> {
                                    // Don't hijack scroll events over the bottom scrub/action bar or toolbar.
                                    val pos = event.changes.firstOrNull()?.position
                                    if (pos != null && (pos.y < 64f || pos.y > heightPx - 140f)) continue
                                    val dx = event.changes.fold(0f) { acc, c -> acc + c.scrollDelta.x }
                                    val dy = event.changes.fold(0f) { acc, c -> acc + c.scrollDelta.y }
                                    val delta = if (abs(dx) > abs(dy)) dx else dy
                                    if (delta != 0f) {
                                        event.changes.forEach { it.consume() }
                                        val next = (focus.value + delta * 0.72f)
                                            .coerceIn(0f, items.lastIndex.toFloat())
                                        wheelSnapJob?.cancel()
                                        scope.launch { focus.snapTo(next) }
                                        wheelSnapJob = scope.launch {
                                            delay(150)
                                            val snapped = focus.value.roundToInt().coerceIn(0, items.lastIndex)
                                            focus.animateTo(
                                                snapped.toFloat(),
                                                spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                    }
                                }

                                PointerEventType.Press -> {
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
                                    if (change.position.y < 64f || change.position.y > heightPx - 140f) continue
                                    val dx = change.position.x - lastX
                                    lastX = change.position.x
                                    travelled += abs(dx)
                                    if (!dragging && travelled > viewConfiguration.touchSlop) {
                                        dragging = true
                                        wheelSnapJob?.cancel()
                                    }
                                    if (dragging) {
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        val next = (focus.value + CoverflowGeometry.dragDeltaToSlots(dx, heroPx))
                                            .coerceIn(0f, items.lastIndex.toFloat())
                                        scope.launch { focus.snapTo(next) }
                                        event.changes.forEach { it.consume() }
                                    }
                                }

                                PointerEventType.Release -> {
                                    if (dragging) {
                                        val vx = tracker.calculateVelocity().x
                                        val slotVel = CoverflowGeometry.dragDeltaToSlots(vx, heroPx)
                                        val target = CoverflowGeometry.snapTarget(focus.value, slotVel, items.size)
                                        glideTo(target)
                                    }
                                    dragging = false
                                    travelled = 0f
                                }
                            }
                        }
                    }
                }
        ) {
            // Render visible sleeves ordered by index; zIndex handles symmetric overlap toward center.
            for (index in visibleRange) {
                val item = items[index]
                key(item.key) {
                    val distance = index - focus.value
                    val scale = CoverflowGeometry.scaleFor(distance)
                    val cardPx = (heroPx * scale).roundToInt().coerceAtLeast(48)
                    val offsetX = CoverflowGeometry.offsetXFor(distance, heroPx)
                    val offsetY = CoverflowGeometry.offsetYFor(distance, heroPx)
                    val dimAlpha = CoverflowGeometry.dimAlphaFor(distance)
                    val z = CoverflowGeometry.zIndexFor(distance)
                    val isCenter = index == centeredIndex

                    CoverflowSleeve(
                        item = item,
                        distance = distance,
                        isCenter = isCenter,
                        isPlaying = item.containsTrack(controller.playingId),
                        showStackEdges = controller.stackEdges && item.isStack,
                        darkTheme = darkTheme,
                        sizeDp = with(density) { cardPx.toDp() },
                        corner = corner,
                        dimAlpha = dimAlpha,
                        coverBudget = coverBudget,
                        modifier = Modifier
                            .zIndex(z)
                            .offset {
                                IntOffset(
                                    (widthPx / 2f + offsetX - cardPx / 2f).roundToInt(),
                                    (deckCenterY + offsetY - cardPx / 2f).roundToInt()
                                )
                            },
                        onClick = {
                            if (!isCenter) {
                                glideTo(index)
                            } else if (item is WallItem.AlbumGroup) {
                                if (controller.selectedAlbum?.key == item.key) {
                                    controller.closeAlbum()
                                } else {
                                    controller.openAlbum(item)
                                }
                            } else {
                                controller.playItem(item)
                            }
                        },
                        onDoubleClick = {
                            if (!isCenter) glideTo(index)
                            controller.playItem(item)
                        }
                    )
                }
            }

            // Left / Right subtle step buttons for mouse users.
            if (centeredIndex > 0) {
                DeckStepButton(
                    label = "‹",
                    ink = ink,
                    bg = pillBg,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 18.dp)
                        .zIndex(120f),
                    onClick = { glideTo(centeredIndex - 1) }
                )
            }
            if (centeredIndex < items.lastIndex) {
                DeckStepButton(
                    label = "›",
                    ink = ink,
                    bg = pillBg,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 18.dp)
                        .zIndex(120f),
                    onClick = { glideTo(centeredIndex + 1) }
                )
            }

            // Bottom focus metadata, actions, and scrub rail.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 20.dp)
                    .zIndex(130f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BasicText(
                    text = centeredItem.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                )
                Spacer(Modifier.height(4.dp))
                val metaParts = buildList {
                    add(centeredItem.subtitle)
                    if (centeredItem.year > 0) add(centeredItem.year.toString())
                    if (centeredItem is WallItem.AlbumGroup) add("${centeredItem.tracks.size} 首")
                    val dur = WallCatalog.formatDuration(centeredItem.totalDurationMs)
                    if (dur.isNotEmpty()) add(dur)
                    if (centeredItem.genre.isNotBlank()) add(centeredItem.genre)
                }
                BasicText(
                    text = metaParts.joinToString(" · "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = subInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val centerPlaying = centeredItem.containsTrack(controller.playingId) && controller.isPlaying
                    ActionPill(
                        text = if (centerPlaying) {
                            "暂停"
                        } else if (centeredItem is WallItem.AlbumGroup) {
                            "▶ 播放专辑"
                        } else {
                            "▶ 播放歌曲"
                        },
                        bg = accentBg,
                        ink = accentInk,
                        onClick = {
                            if (centerPlaying) controller.togglePlayPause()
                            else controller.playItem(centeredItem)
                        }
                    )
                    if (centeredItem is WallItem.AlbumGroup) {
                        val open = controller.selectedAlbum?.key == centeredItem.key
                        ActionPill(
                            text = if (open) "收起曲目" else "曲目列表 (${centeredItem.tracks.size})",
                            bg = pillBg,
                            ink = ink,
                            onClick = {
                                if (open) controller.closeAlbum() else controller.openAlbum(centeredItem)
                            }
                        )
                    }
                }
                if (items.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    CoverflowScrubRail(
                        current = centeredIndex,
                        total = items.size,
                        ink = ink,
                        subInk = subInk,
                        onJump = ::glideTo
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverflowSleeve(
    item: WallItem,
    distance: Float,
    isCenter: Boolean,
    isPlaying: Boolean,
    showStackEdges: Boolean,
    darkTheme: Boolean,
    sizeDp: Dp,
    corner: Dp,
    dimAlpha: Float,
    coverBudget: Int,
    modifier: Modifier,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit
) {
    val cover by produceState(
        initialValue = CoverStore.cached(item.coverTrackId, coverBudget)
            ?: CoverStore.anyCached(item.coverTrackId),
        item.coverTrackId,
        coverBudget
    ) {
        if (CoverStore.cached(item.coverTrackId, coverBudget) == null) {
            CoverStore.load(item.coverTrackId, coverBudget) { value = it ?: value }
        }
    }
    val fallback = remember(item.coverTrackId) { fallbackBrush(item.coverTrackId) }
    val shape = remember(corner) { RoundedCornerShape(corner) }
    val outline = remember(corner) { ClipOutline() }
    val rounded = corner > 0.dp
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val hoverLift by animateFloatAsState(
        targetValue = if (hovered && !isCenter) -12f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "coverflow-hover"
    )
    val stackShift by animateFloatAsState(
        targetValue = if (showStackEdges && !hovered) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "coverflow-stack"
    )

    // Stack edges peek outward from the center so the deck reads like fanned record sleeves.
    val edgeDirX = when {
        distance < -0.25f -> -1f
        else -> 1f
    }

    Box(
        modifier
            .offset { IntOffset(0, hoverLift.roundToInt()) }
            .size(sizeDp)
            .hoverable(interaction)
            .drawBehind {
                val r = corner.toPx()
                // Soft layered drop shadow drawn directly on canvas (no offscreen layer).
                val shadowSpread = if (isCenter) 14.dp.toPx() else 6.dp.toPx()
                val shadowAlpha = if (isCenter) 0.24f else 0.14f
                for (step in 3 downTo 1) {
                    val pad = shadowSpread * (step / 3f)
                    val a = shadowAlpha * (1f - (step - 1) * 0.28f) / 2.2f
                    drawRoundRect(
                        color = Color.Black.copy(alpha = a),
                        topLeft = Offset(-pad * 0.35f, pad * 0.45f),
                        size = Size(size.width + pad * 0.7f, size.height + pad * 0.55f),
                        cornerRadius = CornerRadius(r + pad * 0.3f)
                    )
                }
                // Folia-style stepped record/sleeve stack edges for merged multi-track albums.
                if (stackShift > 0.01f) {
                    val near = (4.dp.toPx() * stackShift)
                    val far = (8.dp.toPx() * stackShift)
                    val nearColor = if (darkTheme) Color(0xFF474440) else Color(0xFFC8C2B8)
                    val farColor = if (darkTheme) Color(0xFF2D2B28) else Color(0xFFDAD5CC)
                    val lineColor = if (darkTheme) Color(0xFF141312) else Color(0xFF8C857B)
                    drawRoundRect(
                        color = farColor,
                        topLeft = Offset(far * edgeDirX, far * 0.65f),
                        size = size,
                        cornerRadius = CornerRadius(r)
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(far * edgeDirX, far * 0.65f),
                        size = size,
                        cornerRadius = CornerRadius(r),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawRoundRect(
                        color = nearColor,
                        topLeft = Offset(near * edgeDirX, near * 0.65f),
                        size = size,
                        cornerRadius = CornerRadius(r)
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(near * edgeDirX, near * 0.65f),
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
        val veil = Modifier.drawWithContent {
            drawContent()
            val effectiveDim = if (hovered) dimAlpha * 0.4f else dimAlpha
            if (effectiveDim > 0.005f) {
                drawRect(Color.Black, alpha = effectiveDim)
            }
        }
        val art = cover
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().then(veil),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(Modifier.fillMaxSize().then(veil))
        }

        // Top-left track-count badge for merged multi-track albums.
        val badge = item.badgeText
        if (badge != null && (isCenter || abs(distance) < 1.6f)) {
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

        // Subtle rim on center sleeve, or crisp white ring if playing.
        if (isCenter || isPlaying) {
            val stroke = with(LocalDensity.current) { (if (isPlaying) 2.5.dp else 1.dp).toPx() }
            val ringRadius = with(LocalDensity.current) {
                (corner - 1.dp).coerceAtLeast(0.dp).toPx()
            }
            val borderColor = if (isPlaying) Color.White else Color(0x55FFFFFF)
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(
                                (size.width - stroke).coerceAtLeast(0f),
                                (size.height - stroke).coerceAtLeast(0f)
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
private fun DeckStepButton(
    label: String,
    ink: Color,
    bg: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(38.dp)
            .background(bg, RoundedCornerShape(19.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = ink, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        )
    }
}

@Composable
private fun ActionPill(
    text: String,
    bg: Color,
    ink: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .background(bg, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

@Composable
private fun CoverflowScrubRail(
    current: Int,
    total: Int,
    ink: Color,
    subInk: Color,
    onJump: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.width(340.dp)
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(16.dp)
                .pointerInput(total) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press ||
                                (event.type == PointerEventType.Move && event.changes.any { it.pressed })
                            ) {
                                val x = event.changes.firstOrNull()?.position?.x ?: continue
                                val frac = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val idx = (frac * (total - 1)).roundToInt().coerceIn(0, total - 1)
                                onJump(idx)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .drawBehind {
                    val trackY = size.height / 2f
                    val trackH = 3.dp.toPx()
                    drawRoundRect(
                        color = subInk.copy(alpha = 0.25f),
                        topLeft = Offset(0f, trackY - trackH / 2f),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f)
                    )
                    val frac = if (total > 1) current.toFloat() / (total - 1) else 0f
                    val thumbX = frac * size.width
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(0f, trackY - trackH / 2f),
                        size = Size(thumbX.coerceAtLeast(trackH), trackH),
                        cornerRadius = CornerRadius(trackH / 2f)
                    )
                    drawCircle(
                        color = ink,
                        radius = 5.dp.toPx(),
                        center = Offset(thumbX, trackY)
                    )
                }
        )
        BasicText(
            text = "${current + 1} / $total",
            style = TextStyle(color = subInk, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
    }
}
