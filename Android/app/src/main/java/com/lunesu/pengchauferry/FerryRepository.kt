package com.lunesu.pengchauferry

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import org.joda.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

open class FerryRepository(private val db: DbOpenHelper, context: Context? = null) {
    private companion object {
        const val TAG = "FerryRepository"
        val refreshLock = Mutex()
        val replacedRoutes = setOf(
            TransportDepartmentTimetable.DiscoveryPengChau, TransportDepartmentTimetable.InterIslands
        )
    }

    private val ferryDao = FerryDao(db)
    private val publicTimetable = context?.let(::PublicTimetableSource)

    init {
        if (context != null && ferryDao.isEmpty()) {
            ferryDao.save(JsonData.load(context).ferries.asList(), *FerryPier.ENUMS)
        }
    }

    open fun getFerries(from: FerryPier, dow: FerryDay): List<Ferry> = ferryDao.query(from, dow)

    fun getFerries(from: FerryPier, dow: FerryDay, previousDay: FerryDay): List<Ferry> =
        (getFerries(from, dow).filterNot(Ferry::nextDay) + getFerries(from, previousDay).filter(Ferry::nextDay))
            .sortedBy(Ferry::time)

    fun getFerries(from: FerryPier, date: LocalDate, day: FerryDay, previousDay: FerryDay): List<Ferry> {
        val departures = getFerries(from, day, previousDay)
        val schedule = publicTimetable?.current ?: return departures
        val base = departures.filterNot { ferry ->
            replacedRoutes.any { ferry.from in it.piers && ferry.to in it.piers }
        }.map { ferry ->
            if (setOf(ferry.from, ferry.to) == setOf(FerryPier.DiscoveryBay, FerryPier.MuiWo)) {
                ferry.copy(
                    from = if (ferry.from == FerryPier.MuiWo) FerryPier.MuiWoLanding else ferry.from,
                    to = if (ferry.to == FerryPier.MuiWo) FerryPier.MuiWoLanding else ferry.to
                )
            } else ferry
        }
        val direct = if (from == FerryPier.MuiWoLanding) {
            getFerries(FerryPier.MuiWo, day, previousDay).filter { it.to == FerryPier.DiscoveryBay }
                .map { it.copy(from = from) }
        } else base.filter { it.from == from }
        return (direct + schedule.departures(from, date, day, nextDay = false) +
            schedule.departures(from, date.minusDays(1), previousDay, nextDay = true))
            .sortedBy(Ferry::time)
    }

    open fun shouldRefresh(): Boolean = false

    open suspend fun refresh(): Unit = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            try {
                publicTimetable?.refresh()
            } catch (error: IOException) {
                Log.w(TAG, "Using cached public timetable", error)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Rejected invalid public timetable", error)
            } catch (error: org.json.JSONException) {
                Log.w(TAG, "Rejected invalid public timetable JSON", error)
            }
            for (route in TransportDepartmentTimetable.entries - replacedRoutes) {
                try {
                    db.refreshFerrySource(route.url, route::parse) { ferries -> ferryDao.save(ferries, *route.piers) }
                } catch (error: IOException) {
                    Log.w(TAG, "Using cached data for ${route.name}", error)
                } catch (error: SQLiteException) {
                    Log.w(TAG, "Could not store timetable for ${route.name}", error)
                } catch (error: IllegalArgumentException) {
                    Log.w(TAG, "Rejected invalid timetable for ${route.name}", error)
                } catch (error: IllegalStateException) {
                    Log.w(TAG, "Rejected unrecognized timetable for ${route.name}", error)
                }
            }
        }
    }
}
