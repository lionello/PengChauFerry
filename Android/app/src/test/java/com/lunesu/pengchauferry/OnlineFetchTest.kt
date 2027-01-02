package com.lunesu.pengchauferry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.joda.time.LocalTime

class OnlineFetchTest {
    @Test
    fun testOfficialFeeds() {
        assumeTrue("Live source checks are opt-in", System.getenv("PENGCHAU_LIVE_TESTS") == "1")
        val timetables = TransportDepartmentTimetable.entries.associateWith { route ->
            val response = checkNotNull(fetchFerrySource(route.url, null))
            assertEquals(null, fetchFerrySource(route.url, response.source)?.body)
            route.parse(checkNotNull(response.body))
        }
        val central = timetables.getValue(TransportDepartmentTimetable.Central)
        assertTrue(central.any { it.from == FerryPier.Central && it.to == FerryPier.PengChau && it.time == LocalTime(7, 10) })
        assertTrue(central.any { it.from == FerryPier.PengChau && it.to == FerryPier.Central && it.time == LocalTime(6, 15) })
        assertTrue(central.any { it.nextDay && it.time == LocalTime(0, 30) })
        val discovery = timetables.getValue(TransportDepartmentTimetable.DiscoveryPengChau)
        assertTrue(discovery.any { it.from == FerryPier.DiscoveryBay && it.to == FerryPier.PengChau })
        assertTrue(discovery.any { it.from == FerryPier.PengChau && it.to == FerryPier.DiscoveryBay })
        val response = checkNotNull(fetchFerrySource(HongKongHolidayFetcher.url, null))
        assertTrue(HongKongHolidayFetcher.parse(checkNotNull(response.body)).isNotEmpty())
    }
}
