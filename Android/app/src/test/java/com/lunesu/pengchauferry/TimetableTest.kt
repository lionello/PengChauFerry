package com.lunesu.pengchauferry

import org.joda.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableTest {
    @Test
    fun testCentralUsesExplicitDirectionsAndMidnightRemarks() {
        val header = "\uFEFFDirection,Service Date,Service Hour,Remark"
        val days = "Mondays to Saturdays except public holidays"
        val rows = listOf("Central to Peng Chau", "Peng Chau to Central", "Hei Ling Chau to Peng Chau").flatMap { direction ->
            (1..27).map { minute ->
                "$direction,$days,7:${minute.toString().padStart(2, '0')} a.m.,"
            }
        } + "Central to Peng Chau,$days,12:30 a.m.,1.0"
        val ferries = TransportDepartmentTimetable.Central.parse((listOf(header) + rows).joinToString("\r\n").toByteArray())

        val departure = ferries.single { it.from == FerryPier.Central && it.time == LocalTime(7, 10) }
        assertEquals(FerryPier.PengChau, departure.to)
        val midnight = ferries.single { it.time == LocalTime(0, 30) }
        assertTrue(midnight.nextDay)
        assertEquals(FerryDay.MondayToSaturday, midnight.days)
    }

    @Test
    fun testDiscoveryBayParsesNoMinuteTimesAndQuotedRemarks() {
        val rows = listOf("Discovery Bay to Peng Chau", "Peng Chau to Discovery Bay", "Trappist Monastery to Peng Chau")
            .flatMap { direction -> (10..27).map { minute -> "$direction,Sundays & public holidays,8.$minute a.m.," } }
            .plus("Discovery Bay to Peng Chau,Mondays to Saturdays (except public holidays),8 a.m.,\"1,2\"")
        val text = (listOf("Direction,Service Date,Service Hour,Remark") + rows).joinToString("\n")
        val ferry = TransportDepartmentTimetable.DiscoveryPengChau.parse(text.toByteArray()).single { it.time == LocalTime(8, 0) }
        assertEquals(FerryPier.PengChau, ferry.to)
        assertEquals(FerryPier.TrappistMonastery, ferry.via)
        assertEquals(setOf(FerryDay.Saturday), ferry.days)
    }
}
