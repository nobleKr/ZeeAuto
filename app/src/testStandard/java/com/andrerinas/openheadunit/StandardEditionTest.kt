package com.andrerinas.openheadunit

import com.andrerinas.openheadunit.connection.CarHotspot
import com.andrerinas.openheadunit.contract.HeadUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StandardEditionTest {
    @Test fun buildsTheSelectedEdition() {
        assertEquals(false, BuildConfig.IS_ZEEKR)
        assertEquals("DiAuto", Edition.PRODUCT_NAME)
        assertEquals("com.andrerinas.headunitrevived", HeadUnit.packageName)
    }

    /** DiAuto's own hotspot code stays in charge: nothing of the Zeekr's applies here. */
    @Test fun leavesTheHotspotToDiAuto() {
        assertFalse(CarHotspot.MANAGED)
        assertTrue(CarHotspot.OTHER_INTERFACES.isEmpty())
        assertNull(CarHotspot.describe())
    }
}
