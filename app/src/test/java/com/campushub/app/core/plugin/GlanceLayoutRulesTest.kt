package com.campushub.app.core.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片槽位可见性规则与 [CardSpec] 尺寸约束单测（四档 × 大字号 + clampSize / supportsFullWidth）。
 *
 * 核心约束：四档差异化布局，宁可少显示一层信息，也不要裁字。
 */
class GlanceLayoutRulesTest {

    @Test
    fun `1x1 shows only sub and action slots`() {
        val slots = GlanceLayoutRules.visibleSlots(BentoCardSize.COMPACT_1X1, largeFont = false)

        assertEquals(setOf(GlanceSlot.SUB, GlanceSlot.ACTION), slots)
        assertFalse(GlanceSlot.CHIP in slots)
        assertFalse(GlanceSlot.SERVICE_LABEL in slots)
        assertFalse(GlanceSlot.DETAILS in slots)
        assertFalse(GlanceSlot.LINK in slots)
        assertFalse(GlanceSlot.HEADER_LINK in slots)
    }

    @Test
    fun `2x1 omits service label to keep single-line header`() {
        val slots = GlanceLayoutRules.visibleSlots(BentoCardSize.EXPANDED_2X1, largeFont = false)

        assertFalse(GlanceSlot.SERVICE_LABEL in slots)
        assertTrue(GlanceSlot.CHIP in slots)
        assertTrue(GlanceSlot.SUB in slots)
        assertTrue(GlanceSlot.DETAILS in slots)
        assertTrue(GlanceSlot.PROGRESS in slots)
        assertTrue(GlanceSlot.ACTION in slots)
        assertTrue(GlanceSlot.LINK in slots)
        assertTrue(GlanceSlot.HEADER_LINK in slots)
    }

    @Test
    fun `1x2 omits service label and header link to protect narrow title`() {
        val slots = GlanceLayoutRules.visibleSlots(BentoCardSize.TALL_1X2, largeFont = false)

        assertFalse(GlanceSlot.SERVICE_LABEL in slots)
        assertFalse(GlanceSlot.HEADER_LINK in slots)
        assertTrue(GlanceSlot.CHIP in slots)
        assertTrue(GlanceSlot.SUB in slots)
        assertTrue(GlanceSlot.DETAILS in slots)
        assertTrue(GlanceSlot.PROGRESS in slots)
        assertTrue(GlanceSlot.ACTION in slots)
        assertTrue(GlanceSlot.LINK in slots)
    }

    @Test
    fun `2x2 exposes all slots including service label and header link`() {
        val slots = GlanceLayoutRules.visibleSlots(BentoCardSize.HERO_2X2, largeFont = false)

        assertEquals(GlanceSlot.entries.toSet(), slots)
    }

    @Test
    fun `large font drops sub and service label at every tier`() {
        for (size in BentoCardSize.entries) {
            val slots = GlanceLayoutRules.visibleSlots(size, largeFont = true)
            assertFalse("$size 大字号不应显示副说明", GlanceSlot.SUB in slots)
            assertFalse("$size 大字号不应显示服务标签", GlanceSlot.SERVICE_LABEL in slots)
        }
    }

    @Test
    fun `large font keeps the action button so every tier stays operable`() {
        for (size in BentoCardSize.entries) {
            val slots = GlanceLayoutRules.visibleSlots(size, largeFont = true)
            assertTrue("$size 大字号应保留主动作按钮", GlanceSlot.ACTION in slots)
        }
    }

    @Test
    fun `detail budget grows with the tier`() {
        assertEquals(0, GlanceLayoutRules.maxDetails(BentoCardSize.COMPACT_1X1))
        assertEquals(2, GlanceLayoutRules.maxDetails(BentoCardSize.EXPANDED_2X1))
        assertEquals(4, GlanceLayoutRules.maxDetails(BentoCardSize.TALL_1X2))
        assertEquals(6, GlanceLayoutRules.maxDetails(BentoCardSize.HERO_2X2))
    }

    @Test
    fun `capacity ordering matches the tier ladder`() {
        assertTrue(BentoCardSize.COMPACT_1X1.capacity < BentoCardSize.EXPANDED_2X1.capacity)
        assertTrue(BentoCardSize.EXPANDED_2X1.capacity < BentoCardSize.TALL_1X2.capacity)
        assertTrue(BentoCardSize.TALL_1X2.capacity < BentoCardSize.HERO_2X2.capacity)
    }

    // ---- CardSpec invariants & helpers

    private fun spec(
        defaultSize: BentoCardSize,
        supported: Set<BentoCardSize>
    ) = CardSpec(
        id = "test",
        title = "测试卡",
        iconGlyph = "测",
        accent = PluginAccent.WATER,
        defaultSize = defaultSize,
        supportedSizes = supported
    )

    @Test(expected = IllegalArgumentException::class)
    fun `CardSpec rejects empty supportedSizes`() {
        spec(BentoCardSize.COMPACT_1X1, emptySet())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `CardSpec rejects defaultSize outside supportedSizes`() {
        spec(BentoCardSize.EXPANDED_2X1, setOf(BentoCardSize.COMPACT_1X1))
    }

    @Test
    fun `supportsFullWidth reflects whether any 2-col size is supported`() {
        assertFalse(spec(BentoCardSize.COMPACT_1X1, setOf(BentoCardSize.COMPACT_1X1)).supportsFullWidth)
        assertFalse(
            spec(
                BentoCardSize.COMPACT_1X1,
                setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.TALL_1X2)
            ).supportsFullWidth
        )
        assertTrue(
            spec(
                BentoCardSize.COMPACT_1X1,
                setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1)
            ).supportsFullWidth
        )
        assertTrue(
            spec(
                BentoCardSize.HERO_2X2,
                setOf(BentoCardSize.HERO_2X2)
            ).supportsFullWidth
        )
    }

    @Test
    fun `clampSize preserves supported sizes and smoothly downgrades removed sizes`() {
        // {1x1, 2x1} (e.g. lexiaotong / score / pocket_campus)
        val compactAndWide = spec(
            BentoCardSize.EXPANDED_2X1,
            setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1)
        )
        assertEquals(BentoCardSize.COMPACT_1X1, compactAndWide.clampSize(BentoCardSize.COMPACT_1X1))
        assertEquals(BentoCardSize.EXPANDED_2X1, compactAndWide.clampSize(BentoCardSize.EXPANDED_2X1))
        assertEquals(BentoCardSize.EXPANDED_2X1, compactAndWide.clampSize(BentoCardSize.HERO_2X2))
        assertEquals(BentoCardSize.COMPACT_1X1, compactAndWide.clampSize(BentoCardSize.TALL_1X2))

        // {1x1, 2x1, 2x2} (e.g. ilife — dropped 1x2)
        val noTall = spec(
            BentoCardSize.EXPANDED_2X1,
            setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1, BentoCardSize.HERO_2X2)
        )
        assertEquals(BentoCardSize.COMPACT_1X1, noTall.clampSize(BentoCardSize.TALL_1X2))
        assertEquals(BentoCardSize.HERO_2X2, noTall.clampSize(BentoCardSize.HERO_2X2))

        // {1x1} only (e.g. chaoxing_attendance)
        val compactOnly = spec(BentoCardSize.COMPACT_1X1, setOf(BentoCardSize.COMPACT_1X1))
        assertEquals(BentoCardSize.COMPACT_1X1, compactOnly.clampSize(BentoCardSize.HERO_2X2))
        assertEquals(BentoCardSize.COMPACT_1X1, compactOnly.clampSize(BentoCardSize.EXPANDED_2X1))
        assertEquals(BentoCardSize.COMPACT_1X1, compactOnly.clampSize(BentoCardSize.TALL_1X2))

        // {2x1, 2x2} only (wide-only card)
        val wideOnly = spec(
            BentoCardSize.EXPANDED_2X1,
            setOf(BentoCardSize.EXPANDED_2X1, BentoCardSize.HERO_2X2)
        )
        assertEquals(BentoCardSize.EXPANDED_2X1, wideOnly.clampSize(BentoCardSize.COMPACT_1X1))
        assertEquals(BentoCardSize.EXPANDED_2X1, wideOnly.clampSize(BentoCardSize.TALL_1X2))
    }
}
