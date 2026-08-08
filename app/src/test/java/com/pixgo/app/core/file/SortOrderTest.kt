package com.pixgo.app.core.file

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SortOrderTest {

    @Test
    fun selectingSameSortTogglesDirection() {
        assertTrue(nextSortAscending(SortBy.TIME, SortBy.TIME, false))
        assertFalse(nextSortAscending(SortBy.TIME, SortBy.TIME, true))
    }

    @Test
    fun selectingDifferentSortStartsWithDefaultDescendingDirection() {
        assertFalse(nextSortAscending(SortBy.TIME, SortBy.NAME, true))
    }
}
