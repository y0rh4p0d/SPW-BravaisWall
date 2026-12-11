package dev.spw.bravais

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WallCatalogTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String = "",
        albumArtist: String = "",
        path: String = "D:\\Music\\$id.flac",
        year: Int = 0,
        genre: String = "",
        number: Int = 0,
        duration: Long = 180_000L
    ) = MediaItem(
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        path = path,
        id = id,
        year = year,
        genre = genre,
        number = number,
        duration = duration
    )

    @Test
    fun `merges tracks with same album and albumArtist in disc and track order`() {
        val tracks = listOf(
            track("t3", "Track 2-01", artist = "Band", album = "Epic", albumArtist = "Band", number = 2001, year = 2024, genre = "Rock", duration = 200_000),
            track("t1", "Track 1-02", artist = "Band", album = "Epic", albumArtist = "Band", number = 1002, year = 2024, duration = 210_000),
            track("t2", "Track 1-01", artist = "Band", album = "Epic", albumArtist = "Band", number = 1001, year = 2024, duration = 190_000)
        )

        val items = WallCatalog.build(tracks, mergeAlbums = true)
        assertEquals(1, items.size)
        val group = items.single() as WallItem.AlbumGroup
        assertEquals("Epic", group.title)
        assertEquals("Band", group.subtitle)
        assertEquals(2024, group.year)
        assertEquals("Rock", group.genre)
        assertEquals(600_000L, group.totalDurationMs)
        assertTrue(group.isStack)
        assertEquals("3 首", group.badgeText)
        assertEquals(listOf("t2", "t1", "t3"), group.tracks.map { it.id })
        assertTrue(group.containsTrack("t1"))
        assertFalse(group.containsTrack("unknown"))
    }

    @Test
    fun `keeps blank-album tracks as standalone singles instead of merging them`() {
        val tracks = listOf(
            track("s1", "Demo A", artist = "Alice", album = ""),
            track("s2", "Demo B", artist = "Bob", album = "   ")
        )

        val items = WallCatalog.build(tracks, mergeAlbums = true)
        assertEquals(2, items.size)
        assertTrue(items.all { it is WallItem.SingleTrack })
        assertTrue(items.none { it.isStack })
    }

    @Test
    fun `merges compilation tracks in same folder when albumArtist is blank`() {
        val tracks = listOf(
            track("c1", "Song 1", artist = "Singer A", album = "OST Vol.1", path = "D:\\Music\\OST\\01.flac", number = 1),
            track("c2", "Song 2", artist = "Singer B", album = "OST Vol.1", path = "D:\\Music\\OST\\02.flac", number = 2),
            track("other", "Song X", artist = "Singer C", album = "OST Vol.1", path = "D:\\Music\\Other\\01.flac", number = 1)
        )

        val items = WallCatalog.build(tracks, mergeAlbums = true)
        assertEquals(2, items.size)
        val ost = items[0] as WallItem.AlbumGroup
        assertEquals(2, ost.tracks.size)
        assertEquals("多位艺术家", ost.subtitle)
        val other = items[1] as WallItem.AlbumGroup
        assertEquals(1, other.tracks.size)
        assertFalse(other.isStack)
    }

    @Test
    fun `unmerged mode exposes every track individually`() {
        val tracks = listOf(
            track("t1", "One", album = "Same"),
            track("t2", "Two", album = "Same")
        )
        val items = WallCatalog.build(tracks, mergeAlbums = false)
        assertEquals(2, items.size)
        assertTrue(items.all { it is WallItem.SingleTrack })
    }

    @Test
    fun `search query matches album title, artist, year, or inner song title`() {
        val tracks = listOf(
            track("t1", "Hidden Gem", artist = "Alice", album = "Sunrise", albumArtist = "Alice", year = 2023),
            track("t2", "Moonlight", artist = "Bob", album = "Nocturne", albumArtist = "Bob", year = 2019)
        )

        assertEquals(listOf("Sunrise"), WallCatalog.build(tracks, mergeAlbums = true, query = "hidden").map { it.title })
        assertEquals(listOf("Nocturne"), WallCatalog.build(tracks, mergeAlbums = true, query = "2019").map { it.title })
        assertEquals(listOf("Sunrise"), WallCatalog.build(tracks, mergeAlbums = true, query = "alice").map { it.title })
    }

    @Test
    fun `supports title, artist, year descending, and deterministic shuffle sorting`() {
        val tracks = listOf(
            track("1", "A", artist = "Zed", album = "Beta", albumArtist = "Zed", year = 2020),
            track("2", "B", artist = "Amy", album = "Alpha", albumArtist = "Amy", year = 2024),
            track("3", "C", artist = "Mid", album = "Gamma", albumArtist = "Mid", year = 0)
        )

        assertEquals(listOf("Alpha", "Beta", "Gamma"), WallCatalog.build(tracks, true, sort = WallSort.TITLE).map { it.title })
        assertEquals(listOf("Alpha", "Gamma", "Beta"), WallCatalog.build(tracks, true, sort = WallSort.ARTIST).map { it.title })
        assertEquals(listOf("Alpha", "Beta", "Gamma"), WallCatalog.build(tracks, true, sort = WallSort.YEAR_DESC).map { it.title })
        assertEquals(
            WallCatalog.build(tracks, true, sort = WallSort.SHUFFLE, shuffleSeed = 42).map { it.key },
            WallCatalog.build(tracks, true, sort = WallSort.SHUFFLE, shuffleSeed = 42).map { it.key }
        )
    }

    @Test
    fun `formats durations and disc-track numbers cleanly`() {
        assertEquals("", WallCatalog.formatDuration(0))
        assertEquals("3:05", WallCatalog.formatDuration(185_000))
        assertEquals("1:02:09", WallCatalog.formatDuration(3_729_000))
        assertEquals("04", WallCatalog.formatTrackNumber(4, 0))
        assertEquals("2-07", WallCatalog.formatTrackNumber(2007, 0))
        assertEquals("03", WallCatalog.formatTrackNumber(0, 2))
    }
}
