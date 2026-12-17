package org.dhis2.mobile.commons.reporting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppFlavorTest {
    @Test
    fun buildFlavorsMapToTheirMetricFlavor() {
        assertEquals(AppFlavor.DHIS2, AppFlavor.fromBuildFlavor("dhis2"))
        assertEquals(AppFlavor.PLAY_SERVICES, AppFlavor.fromBuildFlavor("dhis2PlayServices"))
        assertEquals(AppFlavor.TRAINING, AppFlavor.fromBuildFlavor("dhis2Training"))
    }

    @Test
    fun unknownBuildFlavorMapsToNull() {
        assertNull(AppFlavor.fromBuildFlavor(""))
        assertNull(AppFlavor.fromBuildFlavor("other"))
    }
}
