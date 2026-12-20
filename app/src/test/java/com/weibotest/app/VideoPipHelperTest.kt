package com.weibotest.app

import androidx.compose.ui.geometry.Rect
import androidx.media3.common.Player
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.ui.components.clampPipAspectRatio
import com.weibotest.app.core.ui.components.computeCropDrawRect
import com.weibotest.app.core.ui.components.computeFullscreenFitRects
import com.weibotest.app.core.ui.components.imageBoundsKey
import com.weibotest.app.core.ui.components.lerpRect
import com.weibotest.app.core.ui.components.resolveEffectiveInsetPx
import com.weibotest.app.core.ui.components.shouldSeekToStartBeforePlay
import com.weibotest.app.core.ui.components.snapMiniPlayerXFraction
import com.weibotest.app.core.ui.components.videoCoverMemoryKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPipHelperTest {

    @Test
    fun `clampPipAspectRatio keeps all orientations strictly inside Android PiP rational bounds`() {
        val cases = listOf(
            Triple(1920, 1080, false), // 16:9 landscape
            Triple(3000, 1000, false), // 3:1 ultra-wide
            Triple(1080, 1920, true),  // 9:16 portrait
            Triple(900, 2400, true),   // 9:24 ultra-tall
            Triple(0, 0, false),       // unknown landscape fallback
            Triple(0, 0, true),        // unknown portrait fallback
        )
        for ((w, h, vertical) in cases) {
            val (rw, rh) = clampPipAspectRatio(width = w, height = h, isVertical = vertical)
            val ratio = rw.toDouble() / rh.toDouble()
            assertTrue("Ratio $ratio below PiP lower bound for ($w,$h,$vertical)", ratio >= 100.0 / 239.0)
            assertTrue("Ratio $ratio above PiP upper bound for ($w,$h,$vertical)", ratio <= 239.0 / 100.0)
        }
    }

    @Test
    fun `snapMiniPlayerXFraction snaps to left or right edge based on center position`() {
        assertEquals(0f, snapMiniPlayerXFraction(centerX = 200f, viewportWidth = 1080f), 0.0001f)
        assertEquals(1f, snapMiniPlayerXFraction(centerX = 600f, viewportWidth = 1080f), 0.0001f)
        assertEquals(1f, snapMiniPlayerXFraction(centerX = 0f, viewportWidth = 0f), 0.0001f)
    }

    @Test
    fun `imageBoundsKey falls back from picId to thumbUrl and largeUrl`() {
        assertEquals(
            "pid123",
            imageBoundsKey(WeiboImage("pid123", "https://t", "https://l", 0, 0)),
        )
        assertEquals(
            "https://t",
            imageBoundsKey(WeiboImage("", "https://t", "https://l", 0, 0)),
        )
        assertEquals(
            "https://l",
            imageBoundsKey(WeiboImage("", "", "https://l", 0, 0)),
        )
    }

    @Test
    fun `computeCropDrawRect fills container preserving aspect ratio`() {
        val square = Rect(100f, 200f, 400f, 500f) // 300x300
        val wideDraw = computeCropDrawRect(square, mediaAspect = 2f)
        assertEquals(300f, wideDraw.height, 0.01f)
        assertEquals(600f, wideDraw.width, 0.01f)
        assertEquals(250f, wideDraw.center.x, 0.01f)
        assertEquals(350f, wideDraw.center.y, 0.01f)

        val tallDraw = computeCropDrawRect(square, mediaAspect = 0.5f)
        assertEquals(300f, tallDraw.width, 0.01f)
        assertEquals(600f, tallDraw.height, 0.01f)
        assertEquals(250f, tallDraw.center.x, 0.01f)
        assertEquals(350f, tallDraw.center.y, 0.01f)
    }

    @Test
    fun `computeFullscreenFitRects centers standard media and top-aligns tall images`() {
        val (fitClip, fitDraw) = computeFullscreenFitRects(
            viewportW = 1080f,
            viewportH = 2400f,
            mediaAspect = 16f / 9f,
            allowLongImage = true,
        )
        assertEquals(fitClip, fitDraw)
        assertEquals(1080f, fitDraw.width, 0.5f)
        assertEquals(1200f, fitDraw.center.y, 0.5f)

        val (longClip, longDraw) = computeFullscreenFitRects(
            viewportW = 1080f,
            viewportH = 2400f,
            mediaAspect = 0.25f, // 1080 x 4320
            allowLongImage = true,
        )
        assertEquals(Rect(0f, 0f, 1080f, 2400f), longClip)
        assertEquals(0f, longDraw.top, 0.5f)
        assertEquals(4320f, longDraw.height, 0.5f)
    }

    @Test
    fun `lerpRect and video cover key helpers work cleanly`() {
        val start = Rect(0f, 100f, 200f, 300f)
        val stop = Rect(100f, 0f, 500f, 700f)
        val mid = lerpRect(start, stop, 0.5f)
        assertEquals(Rect(50f, 50f, 350f, 500f), mid)

        assertEquals(
            "vcover_https://sinaimg.cn/orj480/abc.jpg",
            videoCoverMemoryKey("https://wx3.sinaimg.cn/orj480/abc.jpg?foo=1"),
        )
    }

    @Test
    fun `shouldSeekToStartBeforePlay returns true only when ended`() {
        assertEquals(true, shouldSeekToStartBeforePlay(Player.STATE_ENDED))
        assertEquals(false, shouldSeekToStartBeforePlay(Player.STATE_READY))
        assertEquals(false, shouldSeekToStartBeforePlay(Player.STATE_BUFFERING))
        assertEquals(false, shouldSeekToStartBeforePlay(Player.STATE_IDLE))
    }

    @Test
    fun `resolveEffectiveInsetPx preserves last non-pip inset across transient zero`() {
        assertEquals(120f, resolveEffectiveInsetPx(currentInsetPx = 120f, lastKnownNonPipInsetPx = 100f, isInPipMode = false), 1e-4f)
        assertEquals(100f, resolveEffectiveInsetPx(currentInsetPx = 0f, lastKnownNonPipInsetPx = 100f, isInPipMode = false), 1e-4f)
        assertEquals(0f, resolveEffectiveInsetPx(currentInsetPx = 120f, lastKnownNonPipInsetPx = 100f, isInPipMode = true), 1e-4f)
        assertEquals(0f, resolveEffectiveInsetPx(currentInsetPx = 0f, lastKnownNonPipInsetPx = 0f, isInPipMode = false), 1e-4f)
    }
}
