package com.pixgo.app.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归：从历史页连点返回时，不得把起始目的地弹出（否则 NavHost 空白白屏）。
 * 这里用纯逻辑断言保护“有 previous 才允许 pop”的规则。
 */
class NavigationSafetyTest {

    @Test
    fun popAllowedOnlyWhenPreviousEntryExists() {
        assertTrue(canSafelyPopBackStack(hasPreviousEntry = true))
        assertFalse(canSafelyPopBackStack(hasPreviousEntry = false))
    }

    @Test
    fun alreadyOnRootHomeSkipsNavigate() {
        assertTrue(
            shouldSkipNavigateHome(
                currentRouteContainsHome = true,
                hasPreviousEntry = false
            )
        )
        assertFalse(
            shouldSkipNavigateHome(
                currentRouteContainsHome = true,
                hasPreviousEntry = true
            )
        )
        assertFalse(
            shouldSkipNavigateHome(
                currentRouteContainsHome = false,
                hasPreviousEntry = false
            )
        )
    }
}

internal fun canSafelyPopBackStack(hasPreviousEntry: Boolean): Boolean = hasPreviousEntry

internal fun shouldSkipNavigateHome(
    currentRouteContainsHome: Boolean,
    hasPreviousEntry: Boolean
): Boolean = currentRouteContainsHome && !hasPreviousEntry
