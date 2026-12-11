package dev.spw.bravais.ui

import kotlin.math.floor

/**
 * Pure geometry for the iOS 8-style flat tiled Coverflow wall:
 * an edge-to-edge horizontal scrolling grid of square album covers arranged column-major.
 */
internal object CoverflowGeometry {
    /** Square tile side in pixels so [rows] rows fit cleanly inside [availableHeight]. */
    fun tileSize(availableHeight: Int, rows: Int, gap: Int): Int {
        val safeRows = rows.coerceIn(1, 6)
        if (availableHeight <= 0) return 160
        return ((availableHeight - gap * (safeRows - 1)) / safeRows).coerceAtLeast(64)
    }

    /** Number of vertical columns required to hold [itemCount] items across [rows] rows. */
    fun columnCount(itemCount: Int, rows: Int): Int {
        val safeRows = rows.coerceIn(1, 6)
        if (itemCount <= 0) return 0
        return (itemCount + safeRows - 1) / safeRows
    }

    /** Horizontal pitch from one column to the next. */
    fun stepX(tileSize: Int, gap: Int): Int = tileSize + gap

    /** Total scrollable content width in pixels. */
    fun contentWidth(columns: Int, tileSize: Int, gap: Int): Int {
        if (columns <= 0) return 0
        return columns * (tileSize + gap) - gap
    }

    /** Upper bound for horizontal scroll offset. */
    fun maxScrollX(contentWidth: Int, viewportWidth: Int): Float =
        (contentWidth - viewportWidth).coerceAtLeast(0).toFloat()

    /** Column-major linear index into the catalog list. */
    fun itemIndex(column: Int, row: Int, rows: Int): Int = column * rows + row

    /** Visible column range with one-column overscan on each side for silky panning. */
    fun visibleColumns(
        scrollX: Float,
        stepX: Int,
        columns: Int,
        viewportWidth: Int
    ): IntRange {
        if (columns <= 0 || stepX <= 0) return IntRange.EMPTY
        val start = (floor(scrollX / stepX).toInt() - 1).coerceIn(0, columns - 1)
        val end = (floor((scrollX + viewportWidth) / stepX).toInt() + 1).coerceIn(0, columns - 1)
        return start..end
    }

    /** Target clamped horizontal scroll offset that centers the column containing [index]. */
    fun scrollXToCenter(
        index: Int,
        rows: Int,
        tileSize: Int,
        gap: Int,
        viewportWidth: Int,
        columns: Int
    ): Float {
        if (columns <= 0 || index < 0) return 0f
        val safeRows = rows.coerceIn(1, 6)
        val col = (index / safeRows).coerceIn(0, columns - 1)
        val step = stepX(tileSize, gap)
        val center = col * step + tileSize / 2f
        val total = contentWidth(columns, tileSize, gap)
        return (center - viewportWidth / 2f).coerceIn(0f, maxScrollX(total, viewportWidth))
    }
}
