package com.weibotest.app.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageViewerPanBoundsTest {

    @Test
    fun `landscape 16_9 image stays vertically centered until scaled past viewport height`() {
        val vw = 1080f
        val vh = 2400f
        val natW = 1920f
        val natH = 1080f

        val b1 = computePanBounds(1f, false, vw, vh, 607.5f, natW, natH)
        assertEquals(0f, b1.maxX, 0.01f)
        assertEquals(0f, b1.minY, 0.01f)
        assertEquals(0f, b1.maxY, 0.01f)

        val bDoubleTap = computePanBounds(2.4f, false, vw, vh, 607.5f, natW, natH)
        assertEquals(756f, bDoubleTap.maxX, 0.01f)
        assertEquals(0f, bDoubleTap.minY, 0.01f)
        assertEquals(0f, bDoubleTap.maxY, 0.01f)

        val bNearFill = computePanBounds(3.9f, false, vw, vh, 607.5f, natW, natH)
        assertEquals(0f, bNearFill.minY, 0.01f)
        assertEquals(0f, bNearFill.maxY, 0.01f)

        val bPastFill = computePanBounds(4.5f, false, vw, vh, 607.5f, natW, natH)
        assertEquals(-166.875f, bPastFill.minY, 0.01f)
        assertEquals(166.875f, bPastFill.maxY, 0.01f)
    }

    @Test
    fun `tall non-long image stays horizontally centered until scaled past viewport width`() {
        val vw = 1080f
        val vh = 2000f
        val natW = 900f
        val natH = 1800f

        // Fitted size is 1000 x 2000
        val bSmall = computePanBounds(1.05f, false, vw, vh, 2160f, natW, natH)
        assertEquals(0f, bSmall.maxX, 0.01f)
        assertEquals(-50f, bSmall.minY, 0.01f)
        assertEquals(50f, bSmall.maxY, 0.01f)

        val bWider = computePanBounds(1.2f, false, vw, vh, 2160f, natW, natH)
        assertEquals(60f, bWider.maxX, 0.01f)
        assertEquals(-200f, bWider.minY, 0.01f)
        assertEquals(200f, bWider.maxY, 0.01f)
    }

    @Test
    fun `long image preserves top-anchored vertical scroll bounds`() {
        val vw = 1080f
        val vh = 2400f
        val fittedH = 4000f

        val b = computePanBounds(2f, true, vw, vh, fittedH, 1080f, 4000f)
        assertEquals(540f, b.maxX, 0.01f)
        assertEquals(-5600f, b.minY, 0.01f)
        assertEquals(0f, b.maxY, 0.01f)
    }

    @Test
    fun `unknown natural dimensions fall back to viewport size`() {
        val b = computePanBounds(2f, false, 1080f, 2400f, 0f, 0f, 0f)
        assertEquals(540f, b.maxX, 0.01f)
        assertEquals(-1200f, b.minY, 0.01f)
        assertEquals(1200f, b.maxY, 0.01f)
    }

    @Test
    fun `computeMaxZoomScale scales up for wide images on tall screens`() {
        assertEquals(4f, computeMaxZoomScale(false, 1080f, 2400f, 1080f, 1440f), 0.01f)
        assertEquals(4f, computeMaxZoomScale(true, 1080f, 2400f, 1080f, 4000f), 0.01f)

        val max16_9 = computeMaxZoomScale(false, 1080f, 2400f, 1920f, 1080f)
        assertTrue(max16_9 > 4f && max16_9 <= 8f)

        val max21_9 = computeMaxZoomScale(false, 1080f, 2400f, 2520f, 1080f)
        assertTrue(max21_9 > max16_9 && max21_9 <= 8f)
    }
}
