package com.lunesu.pengchauferry

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import org.jsoup.HttpStatusException
import org.jsoup.Jsoup
import java.security.MessageDigest

internal data class FerrySource(val etag: String?, val lastModified: String?, val digest: String)
internal data class FetchedFerrySource(val source: FerrySource, val body: ByteArray?)

internal fun fetchFerrySource(url: String, previous: FerrySource?): FetchedFerrySource? {
    val request = Jsoup.connect(url).timeout(5000).ignoreHttpErrors(true).ignoreContentType(true)
    previous?.etag?.let { request.header("If-None-Match", it) }
    previous?.lastModified?.let { request.header("If-Modified-Since", it) }
    val response = request.execute()
    if (response.statusCode() == 304 && previous != null) return null
    if (response.statusCode() != 200) throw HttpStatusException(response.statusMessage(), response.statusCode(), url)

    val body = response.bodyAsBytes()
    val digest = MessageDigest.getInstance("SHA-256").digest(body)
        .joinToString("") { "%02x".format(it) }
    val source = FerrySource(response.header("ETag"), response.header("Last-Modified"), digest)
    return FetchedFerrySource(source, if (digest == previous?.digest) null else body)
}

// Commit the validators with the rows they describe. An invalid response leaves both untouched.
internal suspend fun <T : Any> DbOpenHelper.refreshFerrySource(url: String, parse: (ByteArray) -> T, save: (T) -> Unit) {
    val previous = readableDatabase.query(
        DbOpenHelper.FERRY_SOURCE, arrayOf("etag", "lastModified", "digest"),
        "url = ? AND appVersion = ?", arrayOf(url, BuildConfig.VERSION_CODE.toString()), null, null, null
    ).use { rows ->
        if (rows.moveToFirst()) FerrySource(rows.getString(0), rows.getString(1), rows.getString(2)) else null
    }
    val fetched = Utils.retry(2, 1000L) { fetchFerrySource(url, previous) } ?: return
    val update = fetched.body?.let(parse)
    val database = writableDatabase
    database.beginTransaction()
    try {
        update?.let(save)
        val values = ContentValues().apply {
            put("url", url)
            put("appVersion", BuildConfig.VERSION_CODE)
            put("etag", fetched.source.etag)
            put("lastModified", fetched.source.lastModified)
            put("digest", fetched.source.digest)
        }
        val row = database.insertWithOnConflict(DbOpenHelper.FERRY_SOURCE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        if (row == -1L) throw SQLiteException("Could not save timetable validators")
        database.setTransactionSuccessful()
    } finally {
        database.endTransaction()
    }
}
