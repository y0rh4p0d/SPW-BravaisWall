@file:OptIn(com.xuncorp.spw.workshop.api.UnstableSpwWorkshopApi::class)

package dev.spw.bravais

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem
import com.xuncorp.spw.workshop.api.WorkshopApi
import com.xuncorp.spw.workshop.api.config.ConfigHelper
import java.awt.EventQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Shared state and host-action coordinator for both the Bravais collage wall and
 * the flat Coverflow deck.
 */
@Stable
class BravaisController {
    private val playback = HostPlayback()
    private var worker = newWorker()

    var tracks by mutableStateOf<List<MediaItem>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set
    var active by mutableStateOf(false); private set

    /** Opened card in Collage mode, keyed by `row:column:slot`. */
    var expandedKey by mutableStateOf<String?>(null)

    /** Currently inspected album in the Folia-style tracklist drawer (works in both views). */
    var selectedAlbum by mutableStateOf<WallItem.AlbumGroup?>(null)

    /** Active playback snapshot from SPW. */
    var playingId by mutableStateOf<String?>(null); private set
    var currentTrack by mutableStateOf<MediaItem?>(null); private set
    var isPlaying by mutableStateOf(false); private set

    /** True when the wall is expanded into edge-to-edge immersive fullscreen. */
    var fullscreen by mutableStateOf(false); private set

    /** Row count for iOS 8 flat tiled Coverflow (2..4, default 3). */
    var coverflowRows by mutableIntStateOf(3); private set

    /** Hook provided by [HostUiIntegration] to expand SPW's native playback control sheet. */
    @Volatile
    internal var onOpenNativePlayer: (() -> Boolean)? = null

    /** Module settings (synced bidirectionally with preference_config.json). */
    var coverflowMode by mutableStateOf(false); private set
    var mergeAlbums by mutableStateOf(true); private set
    var verticalOnly by mutableStateOf(false); private set
    var stackEdges by mutableStateOf(true); private set
    var cornerRadius by mutableStateOf(0f); private set
    var showToolbar by mutableStateOf(true); private set

    /** In-wall browsing controls. */
    var searchOpen by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var sort by mutableStateOf(WallSort.DEFAULT); private set
    private var shuffleSeed by mutableIntStateOf(1)

    /** Incremented when the user clicks "Locate Now Playing"; views react by gliding to it. */
    var locateRequest by mutableIntStateOf(0); private set

    /** Projected catalog of albums or tracks, memoized via Compose snapshot derivedStateOf. */
    val items: List<WallItem> by derivedStateOf {
        WallCatalog.build(
            tracks = tracks,
            mergeAlbums = mergeAlbums,
            query = searchQuery,
            sort = sort,
            shuffleSeed = shuffleSeed
        )
    }

    /** Index of the item currently playing (or containing the currently playing track), or -1. */
    val playingItemIndex: Int by derivedStateOf {
        val current = playingId ?: return@derivedStateOf -1
        items.indexOfFirst { it.containsTrack(current) }
    }

    private var nowPlaying: Thread? = null
    private var preferencesWired = false
    private val configHelperRef = AtomicReference<ConfigHelper?>(null)

    @Volatile
    private var closed = false

    fun start() {
        closed = false
        if (worker.isShutdown) worker = newWorker()
        ActiveInstance.set(this)
        readPreferences()
        startNowPlayingWatch()
        refresh()
    }

    fun open() {
        expandedKey = null
        active = true
        readNowPlaying()
    }

    fun close() {
        fullscreen = false
        active = false
        expandedKey = null
        selectedAlbum = null
        searchOpen = false
    }

    /**
     * Folia-style layered back/Escape ladder:
     * 1. Close album tracklist drawer
     * 2. Close/clear search bar
     * 3. Collapse expanded collage card
     * 4. Exit immersive fullscreen back to docked wall
     * 5. Otherwise let host navigation close the wall
     */
    fun consumeBack(): Boolean {
        if (selectedAlbum != null) {
            selectedAlbum = null
            return true
        }
        if (searchOpen || searchQuery.isNotEmpty()) {
            searchQuery = ""
            searchOpen = false
            return true
        }
        if (expandedKey != null) {
            expandedKey = null
            return true
        }
        if (fullscreen) {
            fullscreen = false
            return true
        }
        return false
    }

    fun toggleFullscreen() {
        fullscreen = !fullscreen
    }

    fun exitFullscreen() {
        fullscreen = false
    }

    fun cycleCoverflowRows() {
        coverflowRows = when (coverflowRows) {
            2 -> 3
            3 -> 4
            else -> 2
        }
    }

    /**
     * Leaves immersive fullscreen (if active) and opens SPW's native full playback control sheet
     * so users always keep one-click access to lyrics, queue, and audio controls.
     */
    fun openNativePlayer() {
        fullscreen = false
        EventQueue.invokeLater {
            if (closed) return@invokeLater
            val opened = runCatching { onOpenNativePlayer?.invoke() == true }.getOrDefault(false)
            if (!opened) {
                WorkshopApi.ui.toast("当前无法展开播放控制页", WorkshopApi.Ui.ToastType.Warning)
            }
        }
    }

    fun toggleExpanded(key: String) {
        expandedKey = if (expandedKey == key) null else key
    }

    fun openAlbum(album: WallItem.AlbumGroup) {
        selectedAlbum = album
    }

    fun closeAlbum() {
        selectedAlbum = null
    }

    fun toggleCoverflowMode() {
        val next = !coverflowMode
        coverflowMode = next
        expandedKey = null
        persistPreference(PREF_COVERFLOW, next)
    }

    fun toggleMergeAlbums() {
        val next = !mergeAlbums
        mergeAlbums = next
        expandedKey = null
        if (!next) selectedAlbum = null
        persistPreference(PREF_MERGE_ALBUMS, next)
    }

    fun cycleSort() {
        val next = sort.next()
        if (next == WallSort.SHUFFLE) {
            shuffleSeed = (System.nanoTime() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        }
        sort = next
        expandedKey = null
    }

    fun reshuffle() {
        shuffleSeed = (System.nanoTime() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        sort = WallSort.SHUFFLE
        expandedKey = null
    }

    fun toggleSearch() {
        if (searchOpen) {
            searchQuery = ""
            searchOpen = false
        } else {
            searchOpen = true
        }
    }

    fun updateSearch(query: String) {
        searchQuery = query
        expandedKey = null
    }

    fun requestLocatePlaying() {
        readNowPlaying()
        if (playingItemIndex < 0) {
            WorkshopApi.ui.toast("当前没有正在播放的曲目，或已被筛选隐藏", WorkshopApi.Ui.ToastType.Warning)
            return
        }
        locateRequest++
    }

    fun openAndPlay(key: String?, item: WallItem) {
        if (key != null) expandedKey = key
        playItem(item)
    }

    fun playItem(item: WallItem) {
        when (item) {
            is WallItem.AlbumGroup -> {
                val first = item.tracks.firstOrNull() ?: return
                playingId = first.id
                isPlaying = true
                runHostAction("无法播放这张专辑") {
                    playback.play(item.tracks, first)
                }
            }
            is WallItem.SingleTrack -> {
                val track = item.track
                playingId = track.id
                isPlaying = true
                runHostAction("无法播放这首歌曲") {
                    playback.play(tracks, track)
                }
            }
        }
    }

    fun playAlbumTrack(album: WallItem.AlbumGroup, track: MediaItem) {
        playingId = track.id
        isPlaying = true
        runHostAction("无法播放这首歌曲") {
            playback.play(album.tracks, track)
        }
    }

    fun togglePlayPause() {
        runHostAction("无法切换播放状态") {
            val currentlyPlaying = runCatching { WorkshopApi.playback.isPlaying() }.getOrDefault(isPlaying)
            if (currentlyPlaying) WorkshopApi.playback.pause() else WorkshopApi.playback.play()
        }
    }

    fun previousTrack() {
        runHostAction("无法切换上一首") {
            WorkshopApi.playback.previous()
        }
    }

    fun nextTrack() {
        runHostAction("无法切换下一首") {
            WorkshopApi.playback.next()
        }
    }

    internal fun onHostPlaybackChanged(playing: Boolean?) {
        if (closed) return
        if (playing != null) {
            EventQueue.invokeLater {
                if (!closed) isPlaying = playing
            }
        }
        worker.execute { readNowPlaying() }
    }

    private fun readPreferences() {
        runCatching {
            val manager = WorkshopApi.manager.createConfigManager()
            val helper = manager.getConfig()
            configHelperRef.set(helper)
            runCatching { helper.reload() }
            applyPreferences { key, fallback -> helper.get(key, fallback) }
            if (preferencesWired) return@runCatching
            preferencesWired = true
            manager.addConfigChangeListener { changed ->
                configHelperRef.set(changed)
                EventQueue.invokeLater {
                    if (closed) return@invokeLater
                    applyPreferences { key, fallback ->
                        runCatching { changed.get(key, fallback) }.getOrDefault(fallback)
                    }
                }
            }
        }.onFailure { BravaisLog.error("Reading module preferences failed", it) }
    }

    private fun persistPreference(key: String, value: Any) {
        if (closed) return
        worker.execute {
            runCatching {
                val helper = configHelperRef.get()
                    ?: WorkshopApi.manager.createConfigManager().getConfig().also { configHelperRef.set(it) }
                helper.set(key, value)
                helper.save()
            }.onFailure { BravaisLog.error("Persisting preference $key failed", it) }
        }
    }

    private fun applyPreferences(read: (String, Any) -> Any) {
        val nextCoverflow = read(PREF_COVERFLOW, false) as? Boolean ?: false
        val nextMerge = read(PREF_MERGE_ALBUMS, true) as? Boolean ?: true
        if (nextCoverflow != coverflowMode || nextMerge != mergeAlbums) {
            expandedKey = null
            if (!nextMerge) selectedAlbum = null
        }
        coverflowMode = nextCoverflow
        mergeAlbums = nextMerge
        verticalOnly = read(PREF_VERTICAL_ONLY, false) as? Boolean ?: false
        stackEdges = read(PREF_STACK_EDGES, true) as? Boolean ?: true
        showToolbar = read(PREF_SHOW_TOOLBAR, true) as? Boolean ?: true
        val radius = when (val raw = read(PREF_CORNER_RADIUS, 0.0)) {
            is Number -> raw.toDouble()
            else -> 0.0
        }
        cornerRadius = radius.toFloat().coerceIn(0f, MAX_CORNER_RADIUS)
    }

    private fun startNowPlayingWatch() {
        if (nowPlaying?.isAlive == true) return
        nowPlaying = Thread({
            while (!closed) {
                try {
                    if (active) readNowPlaying()
                    Thread.sleep(NOW_PLAYING_POLL_MILLIS)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    // Best-effort sync.
                }
            }
        }, "spw-bravais-now-playing").apply {
            isDaemon = true
            start()
        }
    }

    private fun readNowPlaying() {
        val item = runCatching { WorkshopApi.playback.getCurrentMediaItem() }.getOrNull()
        val id = item?.id.orEmpty()
        val playing = runCatching { WorkshopApi.playback.isPlaying() }
            .getOrDefault(isPlaying)
        if (id == playingId && playing == isPlaying && item == currentTrack) return
        EventQueue.invokeLater {
            if (!closed) {
                playingId = id.ifBlank { null }
                currentTrack = item
                isPlaying = playing
            }
        }
    }

    fun refresh() {
        loading = true
        error = null
        WorkshopApi.library.getAllTracks().whenComplete { result, failure ->
            EventQueue.invokeLater {
                if (closed) return@invokeLater
                if (failure != null) {
                    error = failure.cause?.message ?: failure.message ?: "曲库读取失败"
                    loading = false
                } else {
                    tracks = result.orEmpty()
                    loading = false
                }
            }
        }
    }

    private fun runHostAction(message: String, action: () -> Unit) {
        if (closed) return
        worker.execute {
            try {
                action()
            } catch (failure: Throwable) {
                EventQueue.invokeLater {
                    if (!closed) WorkshopApi.ui.toast(
                        "$message：${failure.cause?.message ?: failure.message}",
                        WorkshopApi.Ui.ToastType.Error
                    )
                }
            }
        }
    }

    private fun newWorker() = Executors.newSingleThreadExecutor { task ->
        Thread(task, "spw-bravais-actions").apply { isDaemon = true }
    }

    fun closeResources() {
        closed = true
        ActiveInstance.compareAndSet(this, null)
        close()
        nowPlaying?.interrupt()
        worker.shutdownNow()
        try {
            worker.awaitTermination(500, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        internal val ActiveInstance = AtomicReference<BravaisController?>(null)

        private const val NOW_PLAYING_POLL_MILLIS = 1200L
        const val PREF_COVERFLOW = "view.coverflow"
        const val PREF_MERGE_ALBUMS = "album.merge"
        const val PREF_VERTICAL_ONLY = "scroll.vertical_only"
        const val PREF_STACK_EDGES = "card.stack_edges"
        const val PREF_CORNER_RADIUS = "card.corner_radius"
        const val PREF_SHOW_TOOLBAR = "wall.show_toolbar"
        const val MAX_CORNER_RADIUS = 32f
    }
}
