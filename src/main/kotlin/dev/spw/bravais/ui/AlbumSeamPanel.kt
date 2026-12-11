package dev.spw.bravais.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem
import dev.spw.bravais.BravaisController
import dev.spw.bravais.WallCatalog
import dev.spw.bravais.WallItem

/**
 * Folia Bravais-inspired editorial album seam panel docked on the right side of the wall.
 *
 * Works identically in both Collage Wall mode and Flat Coverflow mode: displays the album
 * poster header, metadata facts, "play album" CTA, and a scrollable disc/track-ordered list.
 */
@Composable
internal fun AlbumSeamPanel(
    album: WallItem.AlbumGroup,
    controller: BravaisController,
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val panelBg = if (darkTheme) Color(0xF5181715) else Color(0xF5F7F4EE)
    val headerBg = if (darkTheme) Color(0xFF22201D) else Color(0xFFEBE6DC)
    val border = if (darkTheme) Color(0x28FFFFFF) else Color(0x22000000)
    val ink = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1A1816)
    val subInk = if (darkTheme) Color(0x9EF5F2EC) else Color(0x9E1A1816)
    val accentBg = if (darkTheme) Color(0xFFF5F2EC) else Color(0xFF1A1816)
    val accentInk = if (darkTheme) Color(0xFF141210) else Color(0xFFFAF8F4)
    val hoverRow = if (darkTheme) Color(0x16FFFFFF) else Color(0x0E000000)
    val activeRow = if (darkTheme) Color(0x24FFFFFF) else Color(0x18000000)

    val cover by produceState(
        initialValue = CoverStore.cached(album.coverTrackId, 256)
            ?: CoverStore.anyCached(album.coverTrackId),
        album.coverTrackId
    ) {
        if (CoverStore.cached(album.coverTrackId, 256) == null) {
            CoverStore.load(album.coverTrackId, 256) { value = it ?: value }
        }
    }
    val fallback = remember(album.coverTrackId) { fallbackBrush(album.coverTrackId) }
    val shape = remember { RoundedCornerShape(4.dp) }
    val outline = remember { ClipOutline() }

    Column(
        modifier
            .fillMaxHeight()
            .background(panelBg)
            .drawBehind {
                // Crisp 1 dp vertical seam divider on the left edge.
                drawRect(
                    color = border,
                    topLeft = Offset.Zero,
                    size = Size(1.dp.toPx(), size.height)
                )
            }
    ) {
        // Editorial album poster header (inspired by Folia's BravaisSeamAlbumPoster).
        Column(
            Modifier
                .fillMaxWidth()
                .background(headerBg)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val kicker = if (album.year > 0) "ALBUM · ${album.year}" else "ALBUM"
                Box(
                    Modifier
                        .background(ink, RoundedCornerShape(2.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    BasicText(
                        text = kicker,
                        style = TextStyle(
                            color = accentInk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    )
                }
                Box(
                    Modifier
                        .background(hoverRow, RoundedCornerShape(12.dp))
                        .clickable { controller.closeAlbum() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    BasicText(
                        text = "关闭",
                        style = TextStyle(color = subInk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Hard offset shadow cover (Folia's printed poster motif).
                Box(
                    Modifier
                        .size(88.dp)
                        .drawBehind {
                            val d = 5.dp.toPx()
                            drawRect(
                                color = if (darkTheme) Color(0xAA000000) else Color(0x441A1816),
                                topLeft = Offset(d, d),
                                size = size
                            )
                        }
                        .clipToShape(shape, outline, rounded = true)
                        .background(fallback)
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
                }

                Spacer(Modifier.width(16.dp))

                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = album.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 22.sp
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        text = album.subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = subInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    val facts = buildList {
                        add("${album.tracks.size} 首")
                        val dur = WallCatalog.formatDuration(album.totalDurationMs)
                        if (dur.isNotEmpty()) add(dur)
                        if (album.genre.isNotBlank()) add(album.genre)
                    }.joinToString(" · ")
                    BasicText(
                        text = facts,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = subInk, fontSize = 12.sp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .background(accentBg, RoundedCornerShape(16.dp))
                        .clickable { controller.playItem(album) }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    BasicText(
                        text = "▶ 播放整张专辑",
                        style = TextStyle(
                            color = accentInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        // Scrollable tracklist.
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 6.dp)
        ) {
            itemsIndexed(
                items = album.tracks,
                key = { idx, t -> "${t.id}:$idx" }
            ) { index, track ->
                AlbumTrackRow(
                    index = index,
                    track = track,
                    albumArtist = album.subtitle,
                    playing = track.id == controller.playingId,
                    ink = ink,
                    subInk = subInk,
                    hoverBg = hoverRow,
                    activeBg = activeRow,
                    onClick = { controller.playAlbumTrack(album, track) }
                )
            }
        }
    }
}

@Composable
private fun AlbumTrackRow(
    index: Int,
    track: MediaItem,
    albumArtist: String,
    playing: Boolean,
    ink: Color,
    subInk: Color,
    hoverBg: Color,
    activeBg: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        playing -> activeBg
        hovered -> hoverBg
        else -> Color.Transparent
    }
    val numText = if (playing) "▶" else WallCatalog.formatTrackNumber(track.number, index)
    val duration = WallCatalog.formatDuration(track.duration)
    val showTrackArtist = track.artist.isNotBlank() &&
        !track.artist.trim().equals(albumArtist.trim(), ignoreCase = true)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .background(bg, RoundedCornerShape(6.dp))
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = numText,
            modifier = Modifier.width(34.dp),
            style = TextStyle(
                color = if (playing) ink else subInk,
                fontSize = 12.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium
            )
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = track.title.ifBlank { "未知歌曲" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = ink,
                    fontSize = 13.sp,
                    fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium
                )
            )
            if (showTrackArtist) {
                BasicText(
                    text = track.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = subInk, fontSize = 11.sp)
                )
            }
        }
        if (track.isFavorite) {
            BasicText(
                text = "♥",
                modifier = Modifier.padding(horizontal = 6.dp),
                style = TextStyle(color = Color(0xFFE05252), fontSize = 11.sp)
            )
        }
        if (duration.isNotEmpty()) {
            BasicText(
                text = duration,
                style = TextStyle(color = subInk, fontSize = 11.sp)
            )
        }
    }
}
