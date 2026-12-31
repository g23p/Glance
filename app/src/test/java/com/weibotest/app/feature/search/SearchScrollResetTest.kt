package com.weibotest.app.feature.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchScrollResetTest {

    @Test
    fun doesNotResetScrollWhenSequenceAlreadyHandled() {
        assertFalse(shouldConsumeSearchScrollReset(currentSeq = 0, handledSeq = 0))
        assertFalse(shouldConsumeSearchScrollReset(currentSeq = 3, handledSeq = 3))
    }

    @Test
    fun resetsScrollWhenSequenceAdvances() {
        assertTrue(shouldConsumeSearchScrollReset(currentSeq = 1, handledSeq = 0))
        assertTrue(shouldConsumeSearchScrollReset(currentSeq = 4, handledSeq = 3))
    }
}
