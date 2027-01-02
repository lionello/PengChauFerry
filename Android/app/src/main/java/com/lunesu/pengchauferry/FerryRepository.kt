package com.lunesu.pengchauferry

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

open class FerryRepository(private val db: DbOpenHelper, context: Context? = null) {
    private companion object {
        const val TAG = "FerryRepository"
        val refreshLock = Mutex()
    }

    private val ferryDao = FerryDao(db)

    init {
        if (context != null && ferryDao.isEmpty()) {
            ferryDao.save(JsonData.load(context).ferries.asList(), *FerryPier.ENUMS)
        }
    }

    open fun getFerries(from: FerryPier, dow: FerryDay): List<Ferry> = ferryDao.query(from, dow)

    fun getFerries(from: FerryPier, dow: FerryDay, previousDay: FerryDay): List<Ferry> =
        (getFerries(from, dow).filterNot(Ferry::nextDay) + getFerries(from, previousDay).filter(Ferry::nextDay))
            .sortedBy(Ferry::time)

    open fun shouldRefresh(): Boolean = false

    open suspend fun refresh(): Unit = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            for (route in TransportDepartmentTimetable.entries) {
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
