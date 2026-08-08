package com.pixgo.app.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {

    @Test
    fun shortWindowIsMarkedAndDialogKeepsVisibleMargins() {
        val layout = resolvePixGoAdaptiveLayout(
            screenWidthDp = 360,
            screenHeightDp = 480
        )

        assertTrue(layout.isShortScreen)
        assertEquals(456.dp, layout.dialogMaxHeight())
    }

    @Test
    fun tallPhoneUsesWindowHeightForDialogSizing() {
        val layout = resolvePixGoAdaptiveLayout(
            screenWidthDp = 411,
            screenHeightDp = 1000
        )

        assertTrue(!layout.isShortScreen)
        assertEquals(880.dp, layout.dialogMaxHeight())
    }
}
