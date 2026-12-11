package com.napplock.app.security

import org.junit.Assert.assertEquals
import org.junit.Test

class PatternSequencePolicyTest {
    @Test fun diagonalSwipeInsertsCenterNode() {
        assertEquals(listOf(1, 5, 9), PatternSequencePolicy.append(listOf(1), 9))
    }

    @Test fun horizontalSwipeInsertsMiddleNode() {
        assertEquals(listOf(1, 2, 3), PatternSequencePolicy.append(listOf(1), 3))
    }

    @Test fun verticalSwipeInsertsMiddleNode() {
        assertEquals(listOf(1, 4, 7), PatternSequencePolicy.append(listOf(1), 7))
    }

    @Test fun doesNotAppendDuplicateNodes() {
        assertEquals(listOf(1, 5, 9), PatternSequencePolicy.append(listOf(1, 5, 9), 5))
    }

    @Test fun doesNotAppendOutsideGridOrAfterNineNodes() {
        val full = (1..9).toList()
        assertEquals(full, PatternSequencePolicy.append(full, 10))
        assertEquals(emptyList<Int>(), PatternSequencePolicy.append(emptyList(), 0))
    }

    @Test fun insertsOnlyUnselectedIntermediateNodes() {
        assertEquals(listOf(1, 5, 9, 6, 3), PatternSequencePolicy.append(listOf(1, 5, 9), 3))
    }
}
