package com.weibotest.app.core.ui.components

import androidx.activity.BackEventCompat
import com.weibotest.app.core.model.WeiboImage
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
    fun avatarSharedBoundsKeyDistinguishesEntryOwnerAndUser() {
        val feedPost = avatarSharedBoundsKey("entry-feed", "p_100", "u1")
        val profilePost = avatarSharedBoundsKey("entry-profile", "p_100", "u1")
        val otherPost = avatarSharedBoundsKey("entry-feed", "p_200", "u1")
        val otherUser = avatarSharedBoundsKey("entry-feed", "p_100", "u2")

        assertNotEquals(feedPost, profilePost)
        assertNotEquals(feedPost, otherPost)
        assertNotEquals(feedPost, otherUser)
        assertTrue(feedPost.endsWith("_u1"))
        assertTrue(profilePost.endsWith("_u1"))
        assertTrue(otherPost.endsWith("_u1"))
        assertTrue(otherUser.endsWith("_u2"))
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

    @Test
    fun computeProfileHeaderAvatarRectHandlesLtrAndRtl() {
        val ltr = computeProfileHeaderAvatarRect(
            rootWidthPx = 1080f,
            statusBarTopPx = 100f,
            topAppBarHeightPx = 192f,
            horizontalPaddingPx = 60f,
            topPaddingPx = 36f,
            avatarSizePx = 216f,
            isRtl = false,
        )
        assertEquals(60f, ltr.left, 1e-4f)
        assertEquals(328f, ltr.top, 1e-4f)
        assertEquals(276f, ltr.right, 1e-4f)
        assertEquals(544f, ltr.bottom, 1e-4f)

        val rtl = computeProfileHeaderAvatarRect(
            rootWidthPx = 1080f,
            statusBarTopPx = 100f,
            topAppBarHeightPx = 192f,
            horizontalPaddingPx = 60f,
            topPaddingPx = 36f,
            avatarSizePx = 216f,
            isRtl = true,
        )
        assertEquals(804f, rtl.left, 1e-4f)
        assertEquals(328f, rtl.top, 1e-4f)
        assertEquals(1020f, rtl.right, 1e-4f)
        assertEquals(544f, rtl.bottom, 1e-4f)
    }

    @Test
    fun transitionBoundsRegistryTracksPrunesAndHidesAvatarBounds() {
        val registry = TransitionBoundsRegistry()
        val rect1 = androidx.compose.ui.geometry.Rect(10f, 20f, 110f, 120f)
        val rect2 = androidx.compose.ui.geometry.Rect(30f, 40f, 130f, 140f)
        registry.registerAvatarBounds("src_1", "entry-1", rect1)
        registry.registerAvatarBounds("src_2", "entry-2", rect2)

        assertEquals(rect1, registry.getAvatarBounds("src_1"))
        assertEquals(rect2, registry.getAvatarBounds("src_2"))

        registry.pruneAvatarBounds(setOf("entry-1"))
        assertEquals(rect1, registry.getAvatarBounds("src_1"))
        assertEquals(null, registry.getAvatarBounds("src_2"))

        registry.setAvatarFlightHidden("src_1", "profile_target_src_1")
        assertTrue(registry.isAvatarHidden("src_1"))
        assertTrue(registry.isAvatarHidden("profile_target_src_1"))
        assertFalse(registry.isAvatarHidden("other"))

        registry.clearAvatarFlightHidden()
        assertFalse(registry.isAvatarHidden("src_1"))
        assertFalse(registry.isAvatarHidden("profile_target_src_1"))
    }

    @Test
    fun frozenAvatarOriginIgnoresScaledLiveOverwriteAndRespectsWidthChange() {
        val registry = TransitionBoundsRegistry()
        val restingRect = androidx.compose.ui.geometry.Rect(48f, 300f, 174f, 426f)
        val scaledRect = androidx.compose.ui.geometry.Rect(33f, 280f, 163f, 410f)
        registry.registerAvatarBounds("src_1", "entry-feed", restingRect)
        registry.saveFrozenAvatarOrigin(
            targetKey = "profile_target_src_1",
            sourceEntryId = "entry-feed",
            rect = restingRect,
            rootWidthPx = 1080f,
        )

        // Simulate exitTransition scaling the departing screen to 1.03x and overwriting live bounds
        registry.registerAvatarBounds("src_1", "entry-feed", scaledRect)
        assertEquals(scaledRect, registry.getAvatarBounds("src_1"))
        assertEquals(restingRect, registry.getFrozenAvatarOrigin("profile_target_src_1", 1080f))

        // Width change (e.g., rotation) invalidates frozen origin
        assertEquals(null, registry.getFrozenAvatarOrigin("profile_target_src_1", 2400f))

        // Pruning removes frozen origin once source entry leaves backstack
        registry.pruneAvatarBounds(setOf("entry-other"))
        assertEquals(null, registry.getFrozenAvatarOrigin("profile_target_src_1", 1080f))
    }

    @Test
    fun scopedImageBoundsKeyDisambiguatesDuplicateAndRetweetedImages() {
        val img = WeiboImage(
            picId = "pic_123",
            thumbUrl = "https://example.com/thumb.jpg",
            largeUrl = "https://example.com/large.jpg",
            width = 800,
            height = 600,
        )
        val blankImg = WeiboImage(picId = "", thumbUrl = "", largeUrl = "", width = 0, height = 0)

        assertEquals("pic_123", scopedImageBoundsKey(img, ""))
        assertEquals("", scopedImageBoundsKey(blankImg, "entry-1_rt_b_a"))

        val rt1 = scopedImageBoundsKey(img, "entry-1_rt_b_a")
        val rt2 = scopedImageBoundsKey(img, "entry-1_rt_c_a")
        val main = scopedImageBoundsKey(img, "entry-1_m_a")

        assertNotEquals(rt1, rt2)
        assertNotEquals(rt1, main)
        assertNotEquals(rt2, main)

        val registry = TransitionBoundsRegistry()
        registry.activeImageBoundsScope = "entry-1_rt_b_a"
        assertEquals("entry-1_rt_b_a", registry.consumeActiveImageBoundsScope())
        assertEquals("", registry.consumeActiveImageBoundsScope())
    }

    @Test
    fun backdropCaptureWithoutAwaitSharedKeyConsumesImmediatelyOnce() {
        val registry = TransitionBoundsRegistry()
        registry.requestBackdropCapture(entryId = "entry-feed")

        assertTrue(registry.consumePendingCapture("entry-feed"))
        assertFalse(registry.consumePendingCapture("entry-feed"))
    }

    @Test
    fun backdropCaptureWithAwaitSharedKeyWaitsForSourceMatchFound() {
        val registry = TransitionBoundsRegistry()
        val postKey = "post_container_l_m_100_100"
        val commentKey = "comment_container_100_200"
        val articleKey = "article_container_l_m_100_300"

        // Post card: waits while unregistered and while isMatchFound == false
        var postMatched = false
        val postToken = Any()
        registry.activeSharedPostKey = postKey
        registry.requestBackdropCapture(entryId = "entry-feed", awaitSharedKey = postKey)
        assertFalse(registry.consumePendingCapture("entry-feed"))
        registry.registerSourceSharedMatchProvider(postKey, postToken) { postMatched }
        assertFalse(registry.consumePendingCapture("entry-feed"))
        postMatched = true
        assertTrue(registry.consumePendingCapture("entry-feed"))
        assertFalse(registry.consumePendingCapture("entry-feed"))

        // Comment row: waits until matched
        var commentMatched = false
        val commentToken = Any()
        registry.activeSharedPostKey = null
        registry.activeSharedCommentKey = commentKey
        registry.registerSourceSharedMatchProvider(commentKey, commentToken) { commentMatched }
        registry.requestBackdropCapture(entryId = "entry-detail", awaitSharedKey = commentKey)
        assertFalse(registry.consumePendingCapture("entry-detail"))
        commentMatched = true
        assertTrue(registry.consumePendingCapture("entry-detail"))
        assertFalse(registry.consumePendingCapture("entry-detail"))

        // Article card: waits until matched
        var articleMatched = false
        val articleToken = Any()
        registry.activeSharedCommentKey = null
        registry.activeSharedArticleKey = articleKey
        registry.registerSourceSharedMatchProvider(articleKey, articleToken) { articleMatched }
        registry.requestBackdropCapture(entryId = "entry-feed", awaitSharedKey = articleKey)
        assertFalse(registry.consumePendingCapture("entry-feed"))
        articleMatched = true
        assertTrue(registry.consumePendingCapture("entry-feed"))
        assertFalse(registry.consumePendingCapture("entry-feed"))
    }

    @Test
    fun backdropCaptureWithAwaitSharedKeyFallsBackWhenNoScopeOrKeyCleared() {
        val registry = TransitionBoundsRegistry()
        val postKey = "post_container_l_m_100_100"
        registry.activeSharedPostKey = postKey
        registry.requestBackdropCapture(entryId = "entry-feed", awaitSharedKey = postKey)

        // No SharedTransitionScope available -> consumes immediately
        assertTrue(registry.consumePendingCapture("entry-feed", hasSharedScope = false))
        assertFalse(registry.consumePendingCapture("entry-feed", hasSharedScope = false))

        // Shared key cleared/aborted -> consumes immediately instead of hanging
        registry.requestBackdropCapture(entryId = "entry-feed", awaitSharedKey = postKey)
        assertFalse(registry.consumePendingCapture("entry-feed", hasSharedScope = true))
        registry.activeSharedPostKey = null
        assertTrue(registry.consumePendingCapture("entry-feed", hasSharedScope = true))
        assertFalse(registry.consumePendingCapture("entry-feed", hasSharedScope = true))
    }

    @Test
    fun unregisterSourceSharedMatchProviderIgnoresStaleToken() {
        val registry = TransitionBoundsRegistry()
        val postKey = "post_container_l_m_100_100"
        val oldToken = Any()
        val newToken = Any()

        registry.activeSharedPostKey = postKey
        registry.registerSourceSharedMatchProvider(postKey, oldToken) { false }
        registry.registerSourceSharedMatchProvider(postKey, newToken) { false }

        // Stale unregister must NOT remove the newer token's provider
        registry.unregisterSourceSharedMatchProvider(postKey, oldToken)
        registry.requestBackdropCapture(entryId = "entry-feed", awaitSharedKey = postKey)
        assertFalse(registry.consumePendingCapture("entry-feed"))

        // Matching token removes it; without provider it stays pending until cleared or replaced
        registry.unregisterSourceSharedMatchProvider(postKey, newToken)
        assertFalse(registry.consumePendingCapture("entry-feed"))
        registry.registerSourceSharedMatchProvider(postKey, Any()) { true }
        assertTrue(registry.consumePendingCapture("entry-feed"))
    }
}
