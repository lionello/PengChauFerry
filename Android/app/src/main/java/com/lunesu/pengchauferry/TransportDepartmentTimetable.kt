package com.lunesu.pengchauferry

import com.lunesu.pengchauferry.FerryPier.*
import org.apache.commons.csv.CSVFormat
import org.joda.time.Duration
import org.joda.time.LocalTime
import java.util.EnumSet
import java.util.Locale

internal enum class TransportDepartmentTimetable(
    resource: String,
    private val minimumRows: Int,
    vararg val piers: FerryPier
) {
    Central("central_pc", 80, FerryPier.Central, PengChau, HeiLingChau),
    DiscoveryPengChau("db_pc_tm", 50, DiscoveryBay, PengChau, TrappistMonastery),
    DiscoveryMuiWo("db_mw", 12, DiscoveryBay, MuiWo),
    InterIslands("pc_mw_cmw_cc", 20, PengChau, MuiWo, ChiMaWan, CheungChau);

    val url = "https://www.td.gov.hk/datagovhk_td/ferry-tt-ft/resources/en/ferry_${resource}_timetable_eng.csv"

    fun parse(body: ByteArray): List<Ferry> {
        return CSVFormat.DEFAULT.parse(body.toString(Charsets.UTF_8).removePrefix("\uFEFF").reader()).use { csv ->
            val rows = csv.iterator()
            require(rows.hasNext())
            val header = rows.next()
            val columns = listOf("Direction", "Service Date", "Service Hour", "Remark")
            require(header.size() == columns.size && columns.indices.all { header[it] == columns[it] })
            val ferries = rows.asSequence().flatMap { row ->
                require(row.size() == 4)
                if (this == DiscoveryMuiWo && row[1].trim() == "Mondays to Fridays (School Days only)") {
                    // The published timetable does not include a school calendar.
                    return@flatMap emptySequence()
                }
                val endpoints = row[0].split(" to ")
                require(endpoints.size == 2)
                val from = pier(endpoints[0])
                val to = pier(endpoints[1])
                require(from != to && from in piers && to in piers)
                val days = when (row[1].trim()) {
                    "Mondays to Saturdays except public holidays", "Mondays to Saturdays (except public holidays)" ->
                        FerryDay.MondayToSaturday
                    "Sundays and public holidays", "Sundays & public holidays" -> FerryDay.SundayAndHolidays
                    "Saturdays, Sundays and public holidays" -> EnumSet.of(FerryDay.Saturday, FerryDay.Sunday, FerryDay.Holiday)
                    "Daily" -> FerryDay.EVERYDAY
                    else -> error("Unknown service days: ${row[1]}")
                }
                val remarks = row[3].split(',').map { it.trim().removeSuffix(".0") }.filter(String::isNotEmpty).toSet()
                sailings(from, to, parseTime(row[2]), days, remarks).asSequence()
            }.distinct().toList()
            require(ferries.size >= minimumRows && piers.all { pier -> ferries.any { it.from == pier } })
            ferries
        }
    }

    private fun sailings(from: FerryPier, to: FerryPier, time: LocalTime, days: FerryDays, remarks: Set<String>): List<Ferry> {
        fun ferry(minutes: Long, fare: String, serviceDays: FerryDays = days,
                  via: FerryPier? = null, nextDay: Boolean = false): Ferry =
            Ferry(time, from, to, Duration.standardMinutes(minutes), serviceDays, fare, via, nextDay)

        val saturday = EnumSet.of(FerryDay.Saturday)
        return when (this) {
            Central -> {
                require(remarks.all { it == "1" })
                val central = from == FerryPier.Central || to == FerryPier.Central
                val fare = if (!central) "21.0" else if (days == FerryDay.SundayAndHolidays) "46.6" else "31.9"
                listOf(ferry(if (central) 27 else 7, fare, nextDay = "1" in remarks))
            }
            DiscoveryPengChau -> {
                require(remarks.all { it in setOf("1", "2", "3") })
                val via = if ("1" in remarks) TrappistMonastery else null
                listOf(ferry(if (via == null) 10 else 15, if ("3" in remarks) "45.0" else "9.0",
                    if ("2" in remarks) saturday else days, via))
            }
            DiscoveryMuiWo -> {
                require(remarks.all { it in setOf("1", "2") })
                buildList {
                    if ("2" !in remarks) add(ferry(25, "12.0", saturday))
                    if ("1" !in remarks) add(ferry(25, "15.0", FerryDay.SundayAndHolidays))
                }
            }
            InterIslands -> {
                require(remarks.all { it in setOf("1", "2", "3") })
                val minutes = when (setOf(from, to)) {
                    setOf(PengChau, MuiWo), setOf(CheungChau, ChiMaWan) -> 20L
                    setOf(MuiWo, ChiMaWan) -> 15L
                    setOf(MuiWo, CheungChau) -> 35L
                    else -> error("Unknown Inter-Islands segment")
                }
                listOf(ferry(minutes, "16.3"))
            }
        }
    }

    private companion object {
        val clock = Regex("""^(\d{1,2})(?:[.:](\d{2}))?\s+(a\.?m\.?|p\.?m\.?|noon)$""")

        fun pier(name: String): FerryPier {
            val key = name.filterNot(Char::isWhitespace)
            return if (key == "ChueungChau") CheungChau else FerryPier.valueOf(key)
        }

        fun parseTime(text: String): LocalTime {
            val match = requireNotNull(clock.matchEntire(text.trim().lowercase(Locale.ROOT)))
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
            val marker = match.groupValues[3].replace(".", "")
            require(hour in 1..12 && (marker != "noon" || hour == 12))
            return LocalTime(hour % 12 + if (marker == "am") 0 else 12, minute)
        }
    }
}
