package app.ploop.core

import kotlin.test.Test
import kotlin.test.assertEquals

class HrZonesTest {
    @Test
    fun boundariesMatchTheTimeInZoneBuckets() {
        val max = 180.0
        assertEquals(0, HrZones.index(89.0, max))
        assertEquals(1, HrZones.index(90.0, max))
        assertEquals(1, HrZones.index(107.0, max))
        assertEquals(2, HrZones.index(108.0, max))
        assertEquals(3, HrZones.index(126.0, max))
        assertEquals(4, HrZones.index(144.0, max))
        assertEquals(5, HrZones.index(162.0, max))
        assertEquals(5, HrZones.index(180.0, max))
    }

    @Test
    fun namesStayShortEnoughForAChartReadout() {
        assertEquals("Zone 4", HrZones.name(150.0, 180.0))
        assertEquals("Below zone 1", HrZones.name(70.0, 190.0))
    }
}
