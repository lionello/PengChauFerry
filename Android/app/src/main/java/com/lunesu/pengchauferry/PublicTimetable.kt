package com.lunesu.pengchauferry

import android.content.Context
import org.joda.time.Duration
import org.joda.time.LocalDate
import org.joda.time.LocalTime
import org.json.JSONObject
import java.io.IOException

internal class PublicTimetable private constructor(private val trips: List<Trip>) {
    private data class Stop(val pier: FerryPier, val minute: Int)
    private data class Trip(
        val stops: List<Stop>,
        val days: FerryDays,
        val fare: String,
        val note: String?,
        val fromDate: LocalDate?,
        val throughDate: LocalDate?,
        val skipDates: Set<LocalDate>
    ) {
        fun runs(date: LocalDate, day: FerryDay): Boolean =
            day in days && (fromDate == null || date >= fromDate) &&
                (throughDate == null || date <= throughDate) && date !in skipDates
    }

    fun departures(from: FerryPier, date: LocalDate, day: FerryDay, nextDay: Boolean): List<Ferry> =
        trips.filter { it.runs(date, day) }.flatMap { trip ->
            val index = trip.stops.indexOfFirst { it.pier == from }
            if (index < 0) return@flatMap emptyList()
            val boarding = trip.stops[index]
            if ((boarding.minute >= 1440) != nextDay) return@flatMap emptyList()
            trip.stops.drop(index + 1).mapIndexed { offset, stop ->
                val minute = boarding.minute % 1440
                Ferry(
                    LocalTime(minute / 60, minute % 60), from, stop.pier,
                    Duration.standardMinutes((stop.minute - boarding.minute).toLong()),
                    trip.days, trip.fare, trip.stops.getOrNull(index + 1)?.pier?.takeIf { offset > 0 },
                    nextDay, trip.note
                )
            }
        }.sortedBy(Ferry::time)

    companion object {
        const val FILE = "public-timetable-v1.json"
        const val URL = "https://raw.githubusercontent.com/lionello/PengChauFerry/master/Timetable/public-timetable-v1.json"
        private val routes = setOf("tsui-wah", "peng-chau-kai-to", "sun-ferry")

        fun parse(body: String): PublicTimetable {
            val document = JSONObject(body)
            require(document.getInt("version") == 1)
            val publishedRoutes = document.getJSONObject("routes")
            require(publishedRoutes.keys().asSequence().toSet() == routes)
            val ids = mutableSetOf<String>()
            val trips = routes.flatMap { route ->
                val rows = publishedRoutes.getJSONArray(route)
                require(rows.length() >= 2)
                (0 until rows.length()).map { index ->
                    val row = rows.getJSONObject(index)
                    require(ids.add(row.getString("id")))
                    val calls = row.getJSONArray("stops")
                    require(calls.length() in 2..4)
                    val stops = (0 until calls.length()).map {
                        val call = calls.getJSONObject(it)
                        Stop(FerryPier.valueOf(call.getString("pier")), call.getInt("minute"))
                    }
                    require(stops.all { it.minute in 0 until 2880 })
                    require(stops.zipWithNext().all { (from, to) -> from.minute < to.minute })
                    require(stops.map(Stop::pier).distinct().size == stops.size)
                    val days = row.getInt("days")
                    require(days in 1..255)
                    val note = row.optString("note").ifEmpty { null }
                    require(note in setOf(null, "school_days_only", "confirm_evening"))
                    val start = row.optString("fromDate").takeIf(String::isNotEmpty)?.let(LocalDate::parse)
                    val end = row.optString("throughDate").takeIf(String::isNotEmpty)?.let(LocalDate::parse)
                    require(start == null || end == null || start <= end)
                    val excluded = row.optJSONArray("skipDates")
                    val skipDates = if (excluded == null) emptySet() else
                        (0 until excluded.length()).map { LocalDate.parse(excluded.getString(it)) }.toSet()
                    Trip(stops, FerryDay.intToDays(days), row.getString("fare"), note, start, end, skipDates)
                }
            }
            return PublicTimetable(trips)
        }
    }
}

// Store the accepted body and validators together. Invalid or failed updates retain the offline copy.
internal class PublicTimetableSource(context: Context) {
    private val prefs = context.getSharedPreferences("public-timetable-v1", Context.MODE_PRIVATE)
    private val saved = prefs.getString("body", null)?.let { runCatching { PublicTimetable.parse(it) }.getOrNull() }
    @Volatile
    var current = saved ?: context.assets.open(PublicTimetable.FILE).bufferedReader().use {
        PublicTimetable.parse(it.readText())
    }
        private set
    private var previous = if (saved == null) null else prefs.getString("digest", null)?.let {
        FerrySource(prefs.getString("etag", null), prefs.getString("modified", null), it)
    }

    suspend fun refresh() {
        val fetched = Utils.retry(2, 1000L) { fetchFerrySource(PublicTimetable.URL, previous) } ?: return
        val body = fetched.body?.toString(Charsets.UTF_8)
        val timetable = body?.let(PublicTimetable::parse)
        val updated = prefs.edit()
            .putString("digest", fetched.source.digest)
            .putString("etag", fetched.source.etag)
            .putString("modified", fetched.source.lastModified)
        if (body != null) updated.putString("body", body)
        if (!updated.commit()) throw IOException("Could not store the public timetable")
        previous = fetched.source
        if (timetable != null) current = timetable
    }
}
