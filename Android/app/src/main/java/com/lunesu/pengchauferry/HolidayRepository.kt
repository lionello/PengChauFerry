package com.lunesu.pengchauferry

import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.joda.time.LocalDate
import org.json.JSONException
import java.io.IOException

open class HolidayRepository(private val db: DbOpenHelper) {
    private companion object {
        val refreshLock = Mutex()
    }

    private val holidayDao = HolidayDao(db)

    open fun getHoliday(day: LocalDate): Boolean = holidayDao.query(day)

    open fun setHoliday(day: LocalDate, isHoliday: Boolean) {
        if (isHoliday) holidayDao.insert(day) else holidayDao.delete(day)
    }

    open fun shouldRefresh(): Boolean = false

    open suspend fun refresh(): Unit = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            try {
                db.refreshFerrySource(HongKongHolidayFetcher.url, HongKongHolidayFetcher::parse, holidayDao::save)
            } catch (error: IOException) {
                Log.w("HolidayRepository", "Using the cached public holidays", error)
            } catch (error: SQLiteException) {
                Log.w("HolidayRepository", "Could not store public holidays", error)
            } catch (error: JSONException) {
                Log.w("HolidayRepository", "Rejected invalid public holiday feed", error)
            } catch (error: IllegalArgumentException) {
                Log.w("HolidayRepository", "Rejected invalid public holiday dates", error)
            }
        }
    }
}
