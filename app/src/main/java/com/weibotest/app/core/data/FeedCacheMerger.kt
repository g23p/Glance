package com.weibotest.app.core.data

import com.weibotest.app.core.model.FeedGap
import com.weibotest.app.core.model.WeiboPost

data class RefreshMergeResult(
    val posts: List<WeiboPost>,
    val gaps: List<FeedGap>,
    val nextCursor: String,
    val hasMore: Boolean,
    val page: Int,
    val newCount: Int,
)

data class GapFillResult(
    val posts: List<WeiboPost>,
    val gaps: List<FeedGap>,
)

object FeedCacheMerger {
    const val MAX_IN_MEMORY_POSTS = 300
    const val MAX_GAPS = 2

    fun mergePost(existing: WeiboPost, incoming: WeiboPost): WeiboPost {
        val mergedRetweeted = when {
            existing.retweetedPost != null &&
                incoming.retweetedPost != null &&
                existing.retweetedPost.id == incoming.retweetedPost.id ->
                mergePost(existing.retweetedPost, incoming.retweetedPost)
            else -> incoming.retweetedPost ?: existing.retweetedPost
        }
        val preserveLongText = existing.isLongTextLoaded &&
            !incoming.isLongTextLoaded &&
            incoming.editCount <= existing.editCount

        val merged = if (preserveLongText) {
            incoming.copy(
                segments = existing.segments,
                rawText = existing.rawText,
                isLongText = existing.isLongText,
                isLongTextLoaded = true,
                retweetedPost = mergedRetweeted,
            )
        } else {
            incoming.copy(
                retweetedPost = mergedRetweeted,
            )
        }
        return if (merged == existing) existing else merged
    }

    fun mergeRefresh(
        existingPosts: List<WeiboPost>,
        existingGaps: List<FeedGap>,
        existingCursor: String,
        existingHasMore: Boolean,
        existingPage: Int,
        freshPosts: List<WeiboPost>,
        freshCursor: String,
        freshHasMore: Boolean,
        preserveOlderTail: Boolean,
    ): RefreshMergeResult {
        if (freshPosts.isEmpty()) {
            return RefreshMergeResult(
                posts = existingPosts,
                gaps = existingGaps,
                nextCursor = existingCursor,
                hasMore = existingHasMore,
                page = existingPage,
                newCount = 0,
            )
        }
        val existingById = existingPosts.associateBy { it.id }
        val newCount = freshPosts.count { it.id !in existingById }
        val mergedFresh = freshPosts
            .distinctBy { it.id }
            .map { incoming ->
                existingById[incoming.id]?.let { existing -> mergePost(existing, incoming) } ?: incoming
            }

        if (existingPosts.isEmpty() || !preserveOlderTail) {
            return RefreshMergeResult(
                posts = mergedFresh,
                gaps = emptyList(),
                nextCursor = freshCursor,
                hasMore = freshHasMore,
                page = 1,
                newCount = newCount,
            )
        }

        val freshIdSet = mergedFresh.mapTo(HashSet(mergedFresh.size)) { it.id }
        val firstOverlapIdx = existingPosts.indexOfFirst { it.id in freshIdSet }
        return if (firstOverlapIdx >= 0) {
            val olderTail = existingPosts
                .subList(firstOverlapIdx, existingPosts.size)
                .filterNot { it.id in freshIdSet }
            val combined = (mergedFresh + olderTail).take(MAX_IN_MEMORY_POSTS)
            val olderTailIds = olderTail.mapTo(HashSet(olderTail.size)) { it.id }
            val survivingGaps = pruneGaps(
                gaps = existingGaps.filter { it.afterPostId in olderTailIds },
                posts = combined,
            )
            val useOlderCursor = olderTail.isNotEmpty()
            RefreshMergeResult(
                posts = combined,
                gaps = survivingGaps,
                nextCursor = if (useOlderCursor) existingCursor.ifBlank { freshCursor } else freshCursor,
                hasMore = if (useOlderCursor) existingHasMore else freshHasMore,
                page = if (useOlderCursor) existingPage else 1,
                newCount = newCount,
            )
        } else {
            val combined = (mergedFresh + existingPosts).take(MAX_IN_MEMORY_POSTS)
            val newGap = if (freshCursor.isNotBlank() && freshHasMore) {
                FeedGap(afterPostId = mergedFresh.last().id, cursor = freshCursor)
            } else {
                null
            }
            val combinedGaps = pruneGaps(
                gaps = (listOfNotNull(newGap) + existingGaps).take(MAX_GAPS),
                posts = combined,
            )
            RefreshMergeResult(
                posts = combined,
                gaps = combinedGaps,
                nextCursor = existingCursor.ifBlank { freshCursor },
                hasMore = existingHasMore,
                page = existingPage,
                newCount = newCount,
            )
        }
    }

    fun mergeGapFill(
        currentPosts: List<WeiboPost>,
        currentGaps: List<FeedGap>,
        gap: FeedGap,
        filledPosts: List<WeiboPost>,
        filledNextCursor: String,
        filledHasMore: Boolean,
    ): GapFillResult {
        val anchorIdx = currentPosts.indexOfFirst { it.id == gap.afterPostId }
        if (anchorIdx < 0) {
            return GapFillResult(
                posts = currentPosts,
                gaps = pruneGaps(currentGaps.filterNot { it.afterPostId == gap.afterPostId }, currentPosts),
            )
        }
        val before = currentPosts.subList(0, anchorIdx + 1)
        val after = currentPosts.subList(anchorIdx + 1, currentPosts.size)
        val beforeIds = before.mapTo(HashSet(before.size)) { it.id }
        val afterById = after.associateBy { it.id }

        val cleanedFilled = filledPosts
            .distinctBy { it.id }
            .filterNot { it.id in beforeIds }
            .map { incoming ->
                afterById[incoming.id]?.let { existing -> mergePost(existing, incoming) } ?: incoming
            }

        val filledIds = cleanedFilled.mapTo(HashSet(cleanedFilled.size)) { it.id }
        val firstAfterOverlap = after.indexOfFirst { it.id in filledIds }
        val touchesAfter = firstAfterOverlap >= 0
        val afterTail = if (touchesAfter) {
            after.subList(firstAfterOverlap, after.size).filterNot { it.id in filledIds }
        } else {
            after
        }

        val combined = (before + cleanedFilled + afterTail).take(MAX_IN_MEMORY_POSTS)
        val updatedGaps = currentGaps.flatMap { existingGap ->
            if (existingGap.afterPostId != gap.afterPostId) {
                listOf(existingGap)
            } else if (
                !touchesAfter &&
                filledHasMore &&
                cleanedFilled.isNotEmpty() &&
                filledNextCursor.isNotBlank() &&
                filledNextCursor != gap.cursor
            ) {
                listOf(FeedGap(afterPostId = cleanedFilled.last().id, cursor = filledNextCursor))
            } else {
                emptyList()
            }
        }
        return GapFillResult(
            posts = combined,
            gaps = pruneGaps(updatedGaps, combined),
        )
    }

    fun overlayBackgroundSync(
        currentPosts: List<WeiboPost>,
        serverPosts: List<WeiboPost>,
    ): Pair<List<WeiboPost>, Int> {
        if (currentPosts.isEmpty() || serverPosts.isEmpty()) return currentPosts to 0
        val serverById = serverPosts.associateBy { it.id }
        var changedCount = 0
        val updatedList = currentPosts.map { existing ->
            val incoming = serverById[existing.id]
            if (incoming == null) {
                existing
            } else {
                val merged = mergePost(existing, incoming)
                if (merged !== existing && merged != existing) {
                    changedCount++
                    merged
                } else {
                    existing
                }
            }
        }
        return if (changedCount == 0) currentPosts to 0 else updatedList to changedCount
    }

    private fun pruneGaps(gaps: List<FeedGap>, posts: List<WeiboPost>): List<FeedGap> {
        if (gaps.isEmpty() || posts.size < 2) return emptyList()
        val lastId = posts.last().id
        val postIds = posts.mapTo(HashSet(posts.size)) { it.id }
        return gaps
            .filter { it.afterPostId != lastId && it.afterPostId in postIds }
            .distinctBy { it.afterPostId }
    }
}
