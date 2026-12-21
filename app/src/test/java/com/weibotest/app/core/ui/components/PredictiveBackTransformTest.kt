package com.weibotest.app.core.ui.components

import androidx.activity.BackEventCompat
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictiveBackTransformTest {

    @Test
    fun zeroProgressReturnsIdentityTransform() {
        val result = computePredictiveBackTransform(
            progress = 0f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 120f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )

        assertEquals(1f, result.scale, 1e-5f)
        assertEquals(0f, result.translationX, 1e-5f)
        assertEquals(0f, result.translationY, 1e-5f)
        assertEquals(0f, result.cornerRadiusPx, 1e-5f)
        assertEquals(0f, result.shadowElevationPx, 1e-5f)
    }

    @Test
    fun rightEdgeSwipeShiftsLeftAndStaysInsideEdgeGap() {
        val widthPx = 1080f
        val minEdgeGapPx = 18f
        val result = computePredictiveBackTransform(
            progress = 0.6f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 0f,
            widthPx = widthPx,
            heightPx = 2400f,
            minEdgeGapPx = minEdgeGapPx,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )

        assertTrue(result.scale >= PREDICTIVE_BACK_MIN_SCALE && result.scale < 1f)
        assertTrue(result.translationX < 0f)
        val halfMargin = widthPx * (1f - result.scale) * 0.5f
        val leftEdge = halfMargin + result.translationX
        assertTrue(leftEdge >= minEdgeGapPx * 0.5f)
    }

    @Test
    fun leftEdgeSwipeShiftsRightWithSymmetricMagnitude() {
        val widthPx = 1080f
        val minEdgeGapPx = 18f
        val rightEdge = computePredictiveBackTransform(
            progress = 0.7f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 0f,
            widthPx = widthPx,
            heightPx = 2400f,
            minEdgeGapPx = minEdgeGapPx,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )
        val leftEdge = computePredictiveBackTransform(
            progress = 0.7f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchDeltaY = 0f,
            widthPx = widthPx,
            heightPx = 2400f,
            minEdgeGapPx = minEdgeGapPx,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )

        assertTrue(leftEdge.translationX > 0f)
        assertEquals(abs(rightEdge.translationX), abs(leftEdge.translationX), 1e-4f)
        val rightVisualEdge = widthPx - widthPx * (1f - leftEdge.scale) * 0.5f + leftEdge.translationX
        assertTrue(rightVisualEdge <= widthPx - minEdgeGapPx * 0.5f)
    }

    @Test
    fun verticalTouchDeltaTracksSubtleDirectionAndClamps() {
        val maxVerticalShiftPx = 54f
        val down = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchDeltaY = 5000f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = maxVerticalShiftPx,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )
        val up = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchDeltaY = -5000f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = maxVerticalShiftPx,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )

        assertTrue(down.translationY > 0f)
        assertTrue(up.translationY < 0f)
        assertEquals(maxVerticalShiftPx, down.translationY, 1e-4f)
        assertEquals(-maxVerticalShiftPx, up.translationY, 1e-4f)
    }

    @Test
    fun outOfRangeProgressClampsSafely() {
        val negative = computePredictiveBackTransform(
            progress = -0.5f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 100f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )
        val overOne = computePredictiveBackTransform(
            progress = 1.5f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 0f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )
        val atOne = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 0f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )

        assertEquals(1f, negative.scale, 1e-5f)
        assertEquals(0f, negative.translationX, 1e-5f)
        assertEquals(atOne, overOne)
        assertEquals(PREDICTIVE_BACK_MIN_SCALE, atOne.scale, 1e-5f)
        assertEquals(84f, atOne.cornerRadiusPx, 1e-4f)
        assertEquals(30f, atOne.shadowElevationPx, 1e-4f)
    }

    @Test
    fun postSharedBoundsKeyDistinguishesMainRetweetOwnerAndMode() {
        val mainA = postSharedBoundsKey(
            ownerPostId = "A",
            targetPostId = "A",
            isDetailMode = false,
            isRetweeted = false,
        )
        val retweetAInB = postSharedBoundsKey(
            ownerPostId = "B",
            targetPostId = "A",
            isDetailMode = false,
            isRetweeted = true,
        )
        val retweetAInC = postSharedBoundsKey(
            ownerPostId = "C",
            targetPostId = "A",
            isDetailMode = false,
            isRetweeted = true,
        )
        val detailRetweetAInB = postSharedBoundsKey(
            ownerPostId = "B",
            targetPostId = "A",
            isDetailMode = true,
            isRetweeted = true,
        )

        assertNotEquals(mainA, retweetAInB)
        assertNotEquals(retweetAInB, retweetAInC)
        assertNotEquals(retweetAInB, detailRetweetAInB)
        assertTrue(mainA.endsWith("_A"))
        assertTrue(retweetAInB.endsWith("_A"))
        assertTrue(retweetAInC.endsWith("_A"))
        assertTrue(detailRetweetAInB.endsWith("_A"))
    }

    @Test
    fun articleSharedBoundsKeyDistinguishesContextAndRetweetState() {
        val listMain = articleSharedBoundsKey(
            ownerPostId = "p1",
            isDetailMode = false,
            isRetweeted = false,
            articleId = "a1",
        )
        val listRetweet = articleSharedBoundsKey(
            ownerPostId = "p1",
            isDetailMode = false,
            isRetweeted = true,
            articleId = "a1",
        )
        val detailMain = articleSharedBoundsKey(
            ownerPostId = "p1",
            isDetailMode = true,
            isRetweeted = false,
            articleId = "a1",
        )

        assertNotEquals(listMain, listRetweet)
        assertNotEquals(listMain, detailMain)
        assertNotEquals(listRetweet, detailMain)
    }

    @Test
    fun enterTranslationStartsFlushAndSettlesAtZero() {
        val statusBarTopPx = 120f
        assertEquals(-120f, computeDetailEnterTranslationY(0f, statusBarTopPx), 1e-4f)
        assertEquals(-60f, computeDetailEnterTranslationY(0.5f, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeDetailEnterTranslationY(1f, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeDetailEnterTranslationY(0.2f, 0f), 1e-4f)
    }

    @Test
    fun exitTopInsetTranslationStartsAtStatusBarAndUnwindsToZero() {
        val statusBarTopPx = 120f
        assertEquals(120f, computeCardExitTopInsetTranslationY(1f, statusBarTopPx), 1e-4f)
        assertEquals(60f, computeCardExitTopInsetTranslationY(0.5f, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeCardExitTopInsetTranslationY(0f, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeCardExitTopInsetTranslationY(0.8f, 0f), 1e-4f)
    }

    @Test
    fun visibleTopInsetFractionTracksEnterAndScrollOffset() {
        val statusBarTopPx = 100f
        assertEquals(0f, computeVisibleDetailTopInsetFraction(0f, 0, 0, statusBarTopPx), 1e-4f)
        assertEquals(1f, computeVisibleDetailTopInsetFraction(1f, 0, 0, statusBarTopPx), 1e-4f)
        assertEquals(0.4f, computeVisibleDetailTopInsetFraction(1f, 0, 60, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeVisibleDetailTopInsetFraction(1f, 0, 140, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeVisibleDetailTopInsetFraction(1f, 1, 0, statusBarTopPx), 1e-4f)
        assertEquals(0.2f, computeVisibleDetailTopInsetFraction(0.5f, 0, 30, statusBarTopPx), 1e-4f)
    }

    @Test
    fun topAlignedPredictiveBackTranslationMatchesCenterOriginGeometry() {
        val hostHeightPx = 2400f
        val transform = computePredictiveBackTransform(
            progress = 0.7f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 120f,
            widthPx = 1080f,
            heightPx = hostHeightPx,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )
        val expectedTopEdge = (1f - transform.scale) * hostHeightPx * 0.5f + transform.translationY
        assertEquals(
            expectedTopEdge,
            computeTopAlignedPredictiveBackTranslationY(transform, hostHeightPx),
            1e-4f,
        )
    }

    @Test
    fun detailExitTranslationTracksTopInsetDeltaAndClampsSafely() {
        val statusBarTopPx = 120f
        assertEquals(0f, computeDetailExitTranslationY(1f, 1f, statusBarTopPx), 1e-4f)
        assertEquals(-60f, computeDetailExitTranslationY(1f, 0.5f, statusBarTopPx), 1e-4f)
        assertEquals(-120f, computeDetailExitTranslationY(1f, 0f, statusBarTopPx), 1e-4f)
        assertEquals(-36f, computeDetailExitTranslationY(0.6f, 0.3f, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeDetailExitTranslationY(0.5f, 0.8f, statusBarTopPx), 1e-4f)
        assertEquals(0f, computeDetailExitTranslationY(1f, 0f, 0f), 1e-4f)
    }

    @Test
    fun customMinScaleAppliesSymmetricallyForImagePredictiveBack() {
        val right = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 0f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 24f,
            maxVerticalShiftPx = 84f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 0f,
            minScale = 0.86f,
        )
        val left = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchDeltaY = 0f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 24f,
            maxVerticalShiftPx = 84f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 0f,
            minScale = 0.86f,
        )

        assertEquals(0.86f, right.scale, 1e-5f)
        assertEquals(0.86f, left.scale, 1e-5f)
        assertTrue(right.translationX < 0f)
        assertTrue(left.translationX > 0f)
        assertEquals(abs(right.translationX), abs(left.translationX), 1e-4f)
        assertEquals(0f, right.shadowElevationPx, 1e-4f)
    }

    @Test
    fun commentSharedBoundsKeyDistinguishesPostAndCommentIds() {
        val k1 = commentSharedBoundsKey("post1", "cmt1")
        val k2 = commentSharedBoundsKey("post1", "cmt2")
        val k3 = commentSharedBoundsKey("post2", "cmt1")
        assertNotEquals(k1, k2)
        assertNotEquals(k1, k3)
        assertNotEquals(k2, k3)
    }

    @Test
    fun sharedAxisPredictiveExitAtZeroPreservesBaseAndOpaqueAlpha() {
        val base = computePredictiveBackTransform(
            progress = 0.65f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 48f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )
        val result = computeSharedAxisPredictiveExit(
            base = base,
            commitProgress = 0f,
        )

        assertEquals(base.scale, result.scale, 1e-5f)
        assertEquals(base.translationX, result.translationX, 1e-5f)
        assertEquals(base.translationY, result.translationY, 1e-5f)
        assertEquals(base.cornerRadiusPx, result.cornerRadiusPx, 1e-5f)
        assertEquals(base.shadowElevationPx, result.shadowElevationPx, 1e-5f)
        assertEquals(1f, result.alpha, 1e-5f)
    }

    @Test
    fun sharedAxisPredictiveExitZoomsOutWithoutHorizontalDrift() {
        val base = computePredictiveBackTransform(
            progress = 0.6f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchDeltaY = 32f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
        )

        val midExit = computeSharedAxisPredictiveExit(base = base, commitProgress = 0.5f)

        assertEquals(base.translationX, midExit.translationX, 1e-5f)
        assertEquals(base.translationY, midExit.translationY, 1e-5f)
        assertTrue(midExit.scale < base.scale)
        assertTrue(midExit.alpha > 0f && midExit.alpha < 1f)
    }

    @Test
    fun sharedAxisPredictiveExitAtOneFadesOutClearsShadowAndClampsScale() {
        val base = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchDeltaY = 0f,
            widthPx = 1080f,
            heightPx = 2400f,
            minEdgeGapPx = 18f,
            maxVerticalShiftPx = 54f,
            maxCornerRadiusPx = 84f,
            maxShadowElevationPx = 30f,
            minScale = 0.85f,
        )
        val result = computeSharedAxisPredictiveExit(
            base = base,
            commitProgress = 1.5f,
        )

        assertEquals(0f, result.alpha, 1e-5f)
        assertEquals(0f, result.shadowElevationPx, 1e-5f)
        assertEquals(base.cornerRadiusPx, result.cornerRadiusPx, 1e-5f)
        assertEquals(SHARED_AXIS_Z_PREDICTIVE_EXIT_MIN_SCALE, result.scale, 1e-5f)
    }

    @Test
    fun transitionBoundsRegistryTracksAndClearsPredictiveBackCommit() {
        val registry = TransitionBoundsRegistry()
        assertFalse(registry.isPredictiveBackCommit("entry-1"))

        registry.markPredictiveBackCommit("entry-1")
        assertTrue(registry.isPredictiveBackCommit("entry-1"))
        assertFalse(registry.isPredictiveBackCommit("entry-2"))

        registry.markPredictiveBackCommit("entry-2")
        assertFalse(registry.isPredictiveBackCommit("entry-1"))
        assertTrue(registry.isPredictiveBackCommit("entry-2"))

        registry.clearExitHandOff()
        assertFalse(registry.isPredictiveBackCommit("entry-2"))
    }
}
