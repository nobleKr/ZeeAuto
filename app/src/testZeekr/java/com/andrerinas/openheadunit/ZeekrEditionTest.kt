package com.andrerinas.openheadunit

import com.andrerinas.openheadunit.contract.HeadUnit
import com.andrerinas.openheadunit.contract.NavigationUpdateIntent
import org.junit.Assert.assertEquals
import org.junit.Test

class ZeekrEditionTest {
    @Test fun buildsTheSelectedEdition() {
        assertEquals(true, BuildConfig.IS_ZEEKR)
        assertEquals("ZeeAuto", Edition.PRODUCT_NAME)
    }

    /** Debug and release are one app, and no name ends like the BYD test builds. */
    @Test fun hasOnePackageName() {
        assertEquals("io.github.noblekr.zeeauto", BuildConfig.APPLICATION_ID)
        assertEquals(BuildConfig.APPLICATION_ID, HeadUnit.packageName)
        assertEquals("io.github.noblekr.zeeauto.permission.NAVIGATION_UPDATE", NavigationUpdateIntent.BROADCAST_PERMISSION)
    }
}
