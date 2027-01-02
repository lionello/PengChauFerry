package com.lunesu.pengchauferry

import org.joda.time.LocalDate
import org.joda.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicTimetableTest {
    private val timetable = PublicTimetable.parse(
        checkNotNull(javaClass.getResourceAsStream("/" + PublicTimetable.FILE))
            .bufferedReader().use { it.readText() }
    )

    private fun departures(from: FerryPier, date: String, nextDay: Boolean = false, holiday: Boolean = false): List<Ferry> {
        val serviceDate = LocalDate.parse(date)
        val day = if (holiday) FerryDay.Holiday else FerryDay.fromDate(serviceDate)
        return timetable.departures(from, serviceDate, day, nextDay)
    }

    @Test
    fun destinationsFollowActualStops() {
        val trappist = departures(FerryPier.TrappistMonastery, "2027-01-04")
        assertEquals(FerryPier.DiscoveryBay, trappist.single { it.time == LocalTime(11, 30) }.to)
        assertEquals(FerryPier.PengChauPublic, trappist.single { it.time == LocalTime(8, 10) }.to)
        val through = departures(FerryPier.CheungChau, "2027-01-04")
        assertTrue(through.any { it.time == LocalTime(6, 0) && it.to == FerryPier.PengChau })
        assertFalse(through.any { it.time == LocalTime(6, 0) && it.to == FerryPier.ChiMaWan })
        assertFalse(departures(FerryPier.MuiWo, "2027-01-04").any {
            it.time == LocalTime(17, 20) && it.to == FerryPier.PengChau
        })
    }

    @Test
    fun dateRulesApplyToTheServiceDay() {
        assertTrue(departures(FerryPier.MuiWoLanding, "2027-01-04").any {
            it.to == FerryPier.PengChauPublic && it.note == "school_days_only"
        })
        assertTrue(departures(FerryPier.MuiWoLanding, "2027-01-04", holiday = true).isEmpty())
        assertTrue(departures(FerryPier.MuiWoLanding, "2026-12-29").isEmpty())
        assertTrue(departures(FerryPier.ChiMaWan, "2026-12-28").none { it.time == LocalTime(11, 10) })
        assertTrue(departures(FerryPier.ChiMaWan, "2026-12-29").any {
            it.time == LocalTime(11, 10) && it.to == FerryPier.PengChau
        })
        assertTrue(departures(FerryPier.MuiWo, "2026-10-25").any { it.time == LocalTime(9, 25) })
        assertTrue(departures(FerryPier.MuiWo, "2026-10-26").any { it.time == LocalTime(9, 20) })
        assertTrue(departures(FerryPier.PengChau, "2027-01-04").any {
            it.time == LocalTime(23, 45) && it.endTime == LocalTime(0, 5)
        })
        assertTrue(departures(FerryPier.MuiWo, "2027-01-04", nextDay = true).isEmpty())
    }
}
