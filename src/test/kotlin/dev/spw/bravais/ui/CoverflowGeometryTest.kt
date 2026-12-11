package dev.spw.bravais.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverflowGeometryTest {

    @Test
    fun `tile size divides stage height evenly across requested rows`() {
        // 3 rows with 4px gap across 608px -> (608 - 8) / 3 = 200px square tiles.
        assertEquals(200, CoverflowGeometry.tileSize(availableHeight = 608, rows = 3, gap = 4))
        assertEquals(64, CoverflowGeometry.tileSize(availableHeight = 100, rows = 4, gap = 4))
    }

    @Test
    fun `column count and column-major indexing cover every item without holes`() {
        assertEquals(0, CoverflowGeometry.columnCount(0, 3))
        assertEquals(1, CoverflowGeometry.columnCount(1, 3))
        assertEquals(1, CoverflowGeometry.columnCount(3, 3))
        assertEquals(2, CoverflowGeometry.columnCount(4, 3))
        assertEquals(0, CoverflowGeometry.itemIndex(column = 0, row = 0, rows = 3))
        assertEquals(2, CoverflowGeometry.itemIndex(column = 0, row = 2, rows = 3))
        assertEquals(3, CoverflowGeometry.itemIndex(column = 1, row = 0, rows = 3))
    }

    @Test
    fun `visible columns cull large horizontal catalogs with one-column overscan`() {
        val range = CoverflowGeometry.visibleColumns(
            scrollX = 2000f,
            stepX = 204,
            columns = 100,
            viewportWidth = 1000
        )
        assertTrue(9 in range && 14 in range)
        assertTrue(range.count() <= 10, "expected culled column window, got ${range.count()}")
        assertEquals(IntRange.EMPTY, CoverflowGeometry.visibleColumns(0f, 200, 0, 1000))
    }

    @Test
    fun `scrollXToCenter centers target column and clamps at edges`() {
        // 20 columns * 200px (0 gap) = 4000px total width, viewport = 1000px -> maxScroll = 3000px.
        assertEquals(0f, CoverflowGeometry.scrollXToCenter(index = 0, rows = 3, tileSize = 200, gap = 0, viewportWidth = 1000, columns = 20))
        assertEquals(3000f, CoverflowGeometry.scrollXToCenter(index = 59, rows = 3, tileSize = 200, gap = 0, viewportWidth = 1000, columns = 20))
        // index 30 -> col 10 -> center at 10*200 + 100 = 2100 -> scrollX = 2100 - 500 = 1600.
        assertEquals(1600f, CoverflowGeometry.scrollXToCenter(index = 30, rows = 3, tileSize = 200, gap = 0, viewportWidth = 1000, columns = 20))
    }
}
