package com.andrerinas.openheadunit.vehicle

import android.app.UiModeManager
import org.junit.Assert.assertEquals
import org.junit.Test

class ZeekrNightTest {
    @Test fun followsOnlyANamedTheme() {
        assertEquals(true, ZeekrNight.named(UiModeManager.MODE_NIGHT_YES))
        assertEquals(false, ZeekrNight.named(UiModeManager.MODE_NIGHT_NO))
        assertEquals(null, ZeekrNight.named(UiModeManager.MODE_NIGHT_AUTO))
        assertEquals(null, ZeekrNight.named(-1))
    }
}
