package com.lunesu.pengchauferry

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jsoup.nodes.Document
import java.io.IOException

open class FerryRepository(private val db: DbOpenHelper) {
    private companion object {
        const val TAG = "FerryRepository"
        val refreshLock = Mutex()
    }

    private val ferryDao = FerryDao(db)

    private class Route(
        val name: String,
        val minimum: Int,
        val piers: Array<FerryPier>,
        val parse: (Document) -> List<Ferry>
    )

    private val routes = listOf(
        Route("Central", 80, arrayOf(FerryPier.Central, FerryPier.PengChau, FerryPier.HeiLingChau),
            PengChauToCentralFetcher::parse),
        Route("Discovery Bay–Peng Chau", 50,
            arrayOf(FerryPier.PengChau, FerryPier.DiscoveryBay, FerryPier.TrappistMonastery),
            KaitoFetcher::parse),
        Route("Discovery Bay–Mui Wo", 20, arrayOf(FerryPier.DiscoveryBay, FerryPier.MuiWo),
            KaitoMuiWoFetcher::parse),
        Route("Inter-Islands", 10,
            arrayOf(FerryPier.PengChau, FerryPier.MuiWo, FerryPier.CheungChau, FerryPier.ChiMaWan),
            InterIslandsFetcher::parse)
    )

    open fun getFerries(from: FerryPier, dow: FerryDay): List<Ferry> {
        return ferryDao.query(from, dow)
    }

    open fun shouldRefresh(): Boolean {
        return false
    }

    open suspend fun refresh(): Unit = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            try {
                refreshFromSource()
            } catch (error: IOException) {
                Log.w(TAG, "Timetable refresh failed", error)
            } catch (error: SQLiteException) {
                Log.w(TAG, "Could not update timetable cache", error)
            }
        }
    }

    private suspend fun refreshFromSource() {
        val url = Constants.ferryServiceUrl
        val previous = db.readableDatabase.query(
            DbOpenHelper.FERRY_SOURCE,
            arrayOf("etag", "lastModified", "digest"),
            "url = ? AND appVersion = ?",
            arrayOf(url, BuildConfig.VERSION_CODE.toString()),
            null, null, null
        ).use { rows ->
            if (rows.moveToFirst()) FerrySource(rows.getString(0), rows.getString(1), rows.getString(2))
            else null
        }
        val fetched = Utils.retry(2, 1000L) { fetchFerrySource(url, previous) } ?: return
        val updates = if (fetched.document == null) {
            emptyList()
        } else {
            val document = fetched.document
            routes.mapNotNull { route ->
                try {
                    route to Utils.atLeast(route.parse(document), route.minimum)
                } catch (error: RuntimeException) {
                    Log.w(TAG, "Using cached data for ${route.name}", error)
                    null
                }
            }.also { if (it.isEmpty()) return }
        }

        // Persist validators with the timetable so a failed database write can be retried.
        val database = db.writableDatabase
        database.beginTransaction()
        try {
            updates.forEach { (route, ferries) -> ferryDao.save(ferries, *route.piers) }
            val values = ContentValues().apply {
                put("url", url)
                put("appVersion", BuildConfig.VERSION_CODE)
                put("etag", fetched.source.etag)
                put("lastModified", fetched.source.lastModified)
                put("digest", fetched.source.digest)
            }
            val row = database.insertWithOnConflict(
                DbOpenHelper.FERRY_SOURCE, null, values, SQLiteDatabase.CONFLICT_REPLACE
            )
            if (row == -1L) throw SQLiteException("Could not save timetable validators")
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }
}
