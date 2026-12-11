package dev.spw.bravais.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverflowGeometryTest {

    @Test
    fun `hero size scales with viewport and stays within readable bounds`() {
        assertEquals(160f, CoverflowGeometry.heroSize(300f, 200f))
        assertEquals(440f, CoverflowGeometry.heroSize(3840f, 2160f))
        val mid = CoverflowGeometry.heroSize(1280f, 800f)
        assertTrue(mid in 160f..440f, "mid=$mid")
    }

    @Test
    fun `scale peaks at center and decays monotonically outward`() {
        assertEquals(1f, CoverflowGeometry.scaleFor(0f), 0.0001f)
        val s1 = CoverflowGeometry.scaleFor(1f)
        val s2 = CoverflowGeometry.scaleFor(2f)
        val s3 = CoverflowGeometry.scaleFor(3f)
        assertTrue(1f > s1 && s1 > s2 && s2 > s3 && s3 > 0.48f)
        assertEquals(s1, CoverflowGeometry.scaleFor(-1f), 0.0001f)
    }

    @Test
    fun `horizontal offsets are symmetric and fan sleeves in an overlapping cadence`() {
        val hero = 300f
        assertEquals(0f, CoverflowGeometry.offsetXFor(0f, hero), 0.0001f)
        val x1 = CoverflowGeometry.offsetXFor(1f, hero)
        val x2 = CoverflowGeometry.offsetXFor(2f, hero)
        val x3 = CoverflowGeometry.offsetXFor(3f, hero)
        assertEquals(-x1, CoverflowGeometry.offsetXFor(-1f, hero), 0.001f)
        // Step from center to sleeve 1 is wider than outer sleeve cadence (overlapping fan).
        assertTrue(x1 > (x2 - x1), "first gap ($x1) should exceed second gap (${x2 - x1})")
        assertTrue((x2 - x1) >= (x3 - x2) - 1f)
        // Adjacent sleeves overlap slightly: half(hero) + half(s1 * hero) > x1.
        val halfSum = hero / 2f + hero * CoverflowGeometry.scaleFor(1f) / 2f
        assertTrue(x1 < halfSum, "adjacent sleeve should overlap hero slightly")
    }

    @Test
    fun `zIndex and dim alpha focus cleanly on the center sleeve`() {
        assertTrue(CoverflowGeometry.zIndexFor(0f) > CoverflowGeometry.zIndexFor(1f))
        assertTrue(CoverflowGeometry.zIndexFor(1f) > CoverflowGeometry.zIndexFor(2f))
        assertEquals(0f, CoverflowGeometry.dimAlphaFor(0f), 0.0001f)
        assertTrue(CoverflowGeometry.dimAlphaFor(2f) > CoverflowGeometry.dimAlphaFor(1f))
        assertTrue(CoverflowGeometry.dimAlphaFor(10f) <= 0.56f)
    }

    @Test
    fun `visible range culls large libraries to the sleeves near the viewport`() {
        val range = CoverflowGeometry.visibleRange(50f, count = 500, viewportWidth = 1280f, heroSize = 300f)
        assertTrue(50 in range)
        assertTrue(range.count() < 25, "expected culled window, got ${range.count()}")
        assertEquals(IntRange.EMPTY, CoverflowGeometry.visibleRange(0f, count = 0, viewportWidth = 1280f, heroSize = 300f))
    }

    @Test
    fun `snap target projects fling velocity and clamps inside bounds`() {
        assertEquals(0, CoverflowGeometry.snapTarget(0.2f, -5f, 10))
        assertEquals(9, CoverflowGeometry.snapTarget(8.8f, 5f, 10))
        assertEquals(5, CoverflowGeometry.snapTarget(3.0f, 10f, 10))
        assertEquals(3, CoverflowGeometry.snapTarget(3.1f, 0f, 10))
    }
}
