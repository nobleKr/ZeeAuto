package com.andrerinas.openheadunit

import com.andrerinas.openheadunit.contract.HeadUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class StandardEditionTest {
    @Test fun buildsTheSelectedEdition() {
        assertEquals(false, BuildConfig.IS_ZEEKR)
        assertEquals("DiAuto", Edition.PRODUCT_NAME)
        assertEquals("com.andrerinas.headunitrevived", HeadUnit.packageName)
    }
}
