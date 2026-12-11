package dev.spw.bravais

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint
import org.pf4j.Extension

/**
 * Lightweight PF4J playback extension so the wall updates its now-playing indicator
 * immediately when SPW starts, pauses, or switches tracks.
 */
@Extension
class PlaybackSyncExtension : PlaybackExtensionPoint {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
        BravaisController.ActiveInstance.get()?.onHostPlaybackChanged(isPlaying)
    }

    override fun onStateChanged(state: PlaybackExtensionPoint.State) {
        BravaisController.ActiveInstance.get()?.onHostPlaybackChanged(null)
    }
}
