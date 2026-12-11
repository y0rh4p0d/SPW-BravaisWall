package dev.spw.bravais.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.tanh

/**
 * Pure 2D flat Coverflow geometry — unit-testable without Compose.
 *
 * Uses smooth analytic scaling and overlapping fan spacing on a flat 2D plane so the host's
 * Skia backend renders crisp covers with zero offscreen-layer artifacts.
 */
internal object CoverflowGeometry {
    /** Hero (centered) square cover side in pixels. */
    fun heroSize(viewportWidth: Float, viewportHeight: Float): Float {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return 220f
        return minOf(viewportHeight * 0.50f, viewportWidth * 0.36f).coerceIn(160f, 440f)
    }

    /** Continuous scale factor relative to [heroSize] for a signed slot distance. */
    fun scaleFor(distance: Float): Float {
        val d = abs(distance)
        return 0.48f + 0.52f / (1f + 0.72f * d.pow(1.15f))
    }

    /**
     * Horizontal center offset from the deck center in pixels.
     *
     * `0.34 * d + 0.30 * tanh(1.4 * d)` gives the centered sleeve generous breathing room
     * while fanning outer sleeves into a tight, overlapping record-crate cadence with C∞ smoothness.
     */
    fun offsetXFor(distance: Float, heroSize: Float): Float {
        val d = abs(distance)
        val normalized = 0.34f * d + 0.30f * tanh(1.4f * d)
        return distance.sign * normalized * heroSize
    }

    /** Subtle vertical drop for outer sleeves so the centered sleeve feels subtly elevated. */
    fun offsetYFor(distance: Float, heroSize: Float): Float {
        val d = abs(distance).coerceAtMost(4f)
        return d * heroSize * 0.014f
    }

    /** Atmospheric veil alpha darkening flanking covers by depth. */
    fun dimAlphaFor(distance: Float): Float = (abs(distance) * 0.16f).coerceIn(0f, 0.56f)

    /** Layering order: centered sleeve sits on top, outer sleeves recede symmetrically. */
    fun zIndexFor(distance: Float): Float = 100f - abs(distance) * 10f

    /** Only cards touching the viewport plus one margin sleeve are composed. */
    fun visibleRange(
        focusPosition: Float,
        count: Int,
        viewportWidth: Float,
        heroSize: Float
    ): IntRange {
        if (count <= 0) return IntRange.EMPTY
        val halfSpan = viewportWidth / 2f + heroSize
        // Approximate inverse of offsetXFor for culling (conservative over-estimate).
        val maxSteps = ceil((halfSpan / (heroSize * 0.34f).coerceAtLeast(1f)) + 1f).toInt().coerceAtLeast(3)
        val center = focusPosition.toInt()
        val start = (center - maxSteps).coerceAtLeast(0)
        val end = (center + maxSteps + 1).coerceAtMost(count - 1)
        return start..end
    }

    /** Maps a drag delta in pixels to a continuous slot delta. */
    fun dragDeltaToSlots(dxPixels: Float, heroSize: Float): Float {
        val unit = (heroSize * 0.56f).coerceAtLeast(64f)
        return -dxPixels / unit
    }

    /** Target snapped slot index after a release with horizontal slot velocity. */
    fun snapTarget(position: Float, slotVelocity: Float, count: Int): Int {
        if (count <= 0) return 0
        val projected = position + (slotVelocity * 0.22f).coerceIn(-6f, 6f)
        return floor(projected + 0.5f).toInt().coerceIn(0, count - 1)
    }
}
