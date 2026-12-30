package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.CollageAspectRatio
import com.aex.gekka.domain.model.CollageLayoutType
import com.aex.gekka.domain.model.CollageSlotOffset
import com.aex.gekka.domain.model.CollageSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollageLayoutCalculatorTest {

    @Test
    fun `computes exact output dimensions for 4x5, 1x1, and 9x16 canvases`() {
        assertEquals(1920 to 2400, CollageLayoutCalculator.computeDimensions(CollageAspectRatio.FEED_4_5, 2400))
        assertEquals(2400 to 2400, CollageLayoutCalculator.computeDimensions(CollageAspectRatio.SQUARE_1_1, 2400))
        assertEquals(1350 to 2400, CollageLayoutCalculator.computeDimensions(CollageAspectRatio.STORY_9_16, 2400))
    }

    @Test
    fun `all 4 layouts produce exact slot counts inside canvas bounds without overlap`() {
        for (layout in CollageLayoutType.entries) {
            val plan = CollageLayoutCalculator.computePlan(
                canvasWidth = 1920,
                canvasHeight = 2400,
                layout = layout,
                spacing = CollageSpacing.AIRY,
                showFooterStamp = true
            )
            assertEquals(layout.slotCount, plan.slotRects.size)
            assertTrue(plan.footerHeight > 0f)
            for (rect in plan.slotRects) {
                assertTrue(rect.left >= 0f && rect.top >= 0f)
                assertTrue(rect.right <= plan.canvasWidth)
                assertTrue(rect.bottom <= plan.footerTopY + 0.5f)
                assertTrue(rect.width > 100f && rect.height > 100f)
            }
            for (i in plan.slotRects.indices) {
                for (j in i + 1 until plan.slotRects.size) {
                    val a = plan.slotRects[i]
                    val b = plan.slotRects[j]
                    val separated = a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top
                    assertTrue("Slots $i and $j overlap in $layout", separated)
                }
            }
        }
    }

    @Test
    fun `center crop pan shifts along overflow axis and stays clamped inside bitmap bounds`() {
        val centered = CollageLayoutCalculator.computeCropSourceRect(
            bitmapWidth = 4000,
            bitmapHeight = 3000,
            slotWidth = 1000f,
            slotHeight = 1000f,
            offset = CollageSlotOffset.CENTER
        )
        assertEquals(500f, centered.left, 0.5f)
        assertEquals(3500f, centered.right, 0.5f)

        val pannedRight = CollageLayoutCalculator.computeCropSourceRect(
            bitmapWidth = 4000,
            bitmapHeight = 3000,
            slotWidth = 1000f,
            slotHeight = 1000f,
            offset = CollageSlotOffset(offsetX = 1.5f, offsetY = 0f)
        )
        assertEquals(0f, pannedRight.left, 0.5f)
        assertEquals(3000f, pannedRight.right, 0.5f)

        val pannedLeft = CollageLayoutCalculator.computeCropSourceRect(
            bitmapWidth = 4000,
            bitmapHeight = 3000,
            slotWidth = 1000f,
            slotHeight = 1000f,
            offset = CollageSlotOffset(offsetX = -1.5f, offsetY = 0f)
        )
        assertEquals(1000f, pannedLeft.left, 0.5f)
        assertEquals(4000f, pannedLeft.right, 0.5f)
    }
}
