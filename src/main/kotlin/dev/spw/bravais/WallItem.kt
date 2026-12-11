package dev.spw.bravais

import androidx.compose.runtime.Immutable
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem
import java.util.Random

/** Sort order applied to the wall and Coverflow catalog. */
enum class WallSort(val label: String) {
    DEFAULT("默认"),
    TITLE("标题"),
    ARTIST("艺术家"),
    YEAR_DESC("年份"),
    SHUFFLE("随机");

    fun next(): WallSort {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * One item displayed on either the Bravais collage wall or the flat Coverflow deck.
 *
 * Marked [Immutable] so Compose can skip tiles whose item reference did not change.
 */
@Immutable
sealed interface WallItem {
    val key: String
    val coverTrackId: String
    val title: String
    val subtitle: String
    val tracks: List<MediaItem>
    val year: Int
    val genre: String
    val totalDurationMs: Long

    /** True for merged multi-track albums, which render Folia-style stepped stack edges. */
    val isStack: Boolean get() = tracks.size > 1

    /** Compact top-left count badge shown on multi-track album cards. */
    val badgeText: String? get() = if (tracks.size > 1) "${tracks.size} 首" else null

    fun containsTrack(trackId: String?): Boolean =
        !trackId.isNullOrBlank() && tracks.any { it.id == trackId }

    @Immutable
    data class SingleTrack(val track: MediaItem) : WallItem {
        override val key: String = "track:${track.id.ifBlank { track.path }}"
        override val coverTrackId: String = track.id
        override val title: String = track.title.ifBlank { "未知歌曲" }
        override val subtitle: String = track.artist.ifBlank { "未知艺术家" }
        override val tracks: List<MediaItem> = listOf(track)
        override val year: Int = track.year
        override val genre: String = track.genre
        override val totalDurationMs: Long = track.duration
    }

    @Immutable
    data class AlbumGroup(
        override val key: String,
        val albumName: String,
        val albumArtist: String,
        override val tracks: List<MediaItem>,
        override val coverTrackId: String,
        override val year: Int,
        override val genre: String,
        override val totalDurationMs: Long
    ) : WallItem {
        override val title: String = albumName.ifBlank { "未知专辑" }
        override val subtitle: String = albumArtist.ifBlank { "未知艺术家" }
    }
}

/**
 * Pure projection from SPW library tracks to wall items: album merging, disc/track sorting,
 * search filtering, and catalog ordering. Zero Compose runtime dependency for easy testing.
 */
object WallCatalog {
    fun build(
        tracks: List<MediaItem>,
        mergeAlbums: Boolean,
        query: String = "",
        sort: WallSort = WallSort.DEFAULT,
        shuffleSeed: Int = 0
    ): List<WallItem> {
        if (tracks.isEmpty()) return emptyList()
        val raw: List<WallItem> = if (mergeAlbums) groupByAlbum(tracks) else tracks.map(WallItem::SingleTrack)
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            raw
        } else {
            raw.filter { matchesQuery(it, trimmed) }
        }
        return sortItems(filtered, sort, shuffleSeed)
    }

    fun groupByAlbum(tracks: List<MediaItem>): List<WallItem> {
        // Preserve first-appearance order across both grouped albums and standalone singles.
        val buckets = LinkedHashMap<String, MutableList<Pair<Int, MediaItem>>>()
        val singles = HashMap<String, MediaItem>()

        tracks.forEachIndexed { index, track ->
            val album = track.album.trim()
            if (album.isEmpty()) {
                val singleKey = "single:$index:${track.id.ifBlank { track.path }}"
                singles[singleKey] = track
                buckets[singleKey] = mutableListOf(index to track)
            } else {
                val groupKey = albumKey(album, track)
                buckets.getOrPut(groupKey) { mutableListOf() }.add(index to track)
            }
        }

        return buckets.entries.map { (bucketKey, indexedTracks) ->
            val standalone = singles[bucketKey]
            if (standalone != null) {
                WallItem.SingleTrack(standalone)
            } else {
                val ordered = indexedTracks.sortedWith(
                    compareBy<Pair<Int, MediaItem>> { (_, t) ->
                        if (t.number > 0) t.number else Int.MAX_VALUE
                    }.thenBy { (idx, _) -> idx }
                ).map { it.second }

                val albumName = ordered.first().album.trim()
                val artist = resolveAlbumArtist(ordered)
                val coverTrackId = ordered.firstOrNull { it.id.isNotBlank() }?.id ?: ordered.first().id
                val year = ordered.asSequence().map { it.year }.filter { it > 0 }.minOrNull() ?: 0
                val genre = ordered.firstOrNull { it.genre.isNotBlank() }?.genre?.trim().orEmpty()
                val duration = ordered.sumOf { it.duration.coerceAtLeast(0L) }

                WallItem.AlbumGroup(
                    key = "album:$bucketKey",
                    albumName = albumName,
                    albumArtist = artist,
                    tracks = ordered,
                    coverTrackId = coverTrackId,
                    year = year,
                    genre = genre,
                    totalDurationMs = duration
                )
            }
        }
    }

    private fun albumKey(albumTrimmed: String, track: MediaItem): String {
        val normAlbum = albumTrimmed.lowercase()
        val albumArtist = track.albumArtist.trim()
        if (albumArtist.isNotEmpty()) {
            return "$normAlbum\u0000aa:${albumArtist.lowercase()}"
        }
        val parent = parentDirectory(track.path)
        if (parent.isNotEmpty()) {
            return "$normAlbum\u0000dir:${parent.lowercase()}"
        }
        return "$normAlbum\u0000ar:${track.artist.trim().lowercase()}"
    }

    internal fun parentDirectory(path: String): String {
        val cleaned = path.removePrefix("file:///").removePrefix("file://").trimEnd('/', '\\')
        val sep = maxOf(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'))
        return if (sep > 0) cleaned.substring(0, sep) else ""
    }

    private fun resolveAlbumArtist(tracks: List<MediaItem>): String {
        val explicit = tracks.firstOrNull { it.albumArtist.isNotBlank() }?.albumArtist?.trim()
        if (!explicit.isNullOrEmpty()) return explicit
        val distinctArtists = tracks.map { it.artist.trim() }.filter { it.isNotEmpty() }.distinct()
        return when (distinctArtists.size) {
            0 -> "未知艺术家"
            1 -> distinctArtists.first()
            else -> "多位艺术家"
        }
    }

    private fun matchesQuery(item: WallItem, query: String): Boolean {
        if (item.title.contains(query, ignoreCase = true)) return true
        if (item.subtitle.contains(query, ignoreCase = true)) return true
        if (item.genre.contains(query, ignoreCase = true)) return true
        if (item.year > 0 && item.year.toString().contains(query)) return true
        return item.tracks.any { track ->
            track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.album.contains(query, ignoreCase = true)
        }
    }

    private fun sortItems(items: List<WallItem>, sort: WallSort, shuffleSeed: Int): List<WallItem> = when (sort) {
        WallSort.DEFAULT -> items
        WallSort.TITLE -> items.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        WallSort.ARTIST -> items.sortedWith(
            compareBy<WallItem, String>(String.CASE_INSENSITIVE_ORDER) { it.subtitle }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        WallSort.YEAR_DESC -> items.sortedWith(
            compareByDescending<WallItem> { if (it.year > 0) it.year else Int.MIN_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        WallSort.SHUFFLE -> items.toMutableList().apply {
            shuffle(Random(shuffleSeed.toLong()))
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun formatTrackNumber(number: Int, fallbackIndex: Int): String {
        val track = if (number > 0) number % 1000 else fallbackIndex + 1
        val disc = if (number >= 1000) number / 1000 else 0
        return if (disc > 0) "$disc-${"%02d".format(track)}" else "%02d".format(track)
    }
}
