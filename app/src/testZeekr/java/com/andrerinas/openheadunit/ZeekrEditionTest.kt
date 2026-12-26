package com.andrerinas.openheadunit

import org.junit.Assert.assertEquals
import org.junit.Test

class ZeekrEditionTest {
    @Test fun buildsTheSelectedEdition() {
        assertEquals(true, BuildConfig.IS_ZEEKR)
        assertEquals("ZeeAuto", Edition.PRODUCT_NAME)
    }
}
