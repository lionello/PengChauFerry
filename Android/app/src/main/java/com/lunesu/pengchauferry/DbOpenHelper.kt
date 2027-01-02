package com.lunesu.pengchauferry

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DbOpenHelper(context: Context?) : SQLiteOpenHelper(context, if (context == null) null else DB_NAME, null, DB_VERSION) {

    companion object {
        const val TIMES = "times"
        const val HOLIDAYS = "holidays"

        private const val DB_NAME = "ferry2"
        private const val DB_VERSION = 13
        const val FERRY_SOURCE = "ferry_source"
        private const val CREATE_FERRY_SOURCE =
            "CREATE TABLE $FERRY_SOURCE (url TEXT PRIMARY KEY, appVersion INTEGER NOT NULL, etag TEXT, lastModified TEXT, digest TEXT NOT NULL);"

        private const val CREATE_TABLE_TIMES =
            "CREATE TABLE $TIMES (time TEXT NOT NULL, `from` TEXT NOT NULL, `to` TEXT NOT NULL, durationMin INTEGER NOT NULL, days INTEGER NOT NULL, fare TEXT, via TEXT, nextDay INTEGER NOT NULL DEFAULT 0);"
        private const val CREATE_UNIQUE_INDEX_TIMES = "CREATE UNIQUE INDEX times_unique ON $TIMES (`from`,`to`,time,days,nextDay);"

        private const val CREATE_TABLE_HOLIDAYS =
            "CREATE TABLE $HOLIDAYS (date TEXT NOT NULL);"
        private const val CREATE_INDEX_HOLIDAYS = "CREATE UNIQUE INDEX holidays_date ON $HOLIDAYS (date);"
    }

    override fun onCreate(db: SQLiteDatabase?) {
        db?.execSQL(CREATE_TABLE_TIMES)
        db?.execSQL(CREATE_UNIQUE_INDEX_TIMES)
        db?.execSQL(CREATE_TABLE_HOLIDAYS)
        db?.execSQL(CREATE_INDEX_HOLIDAYS)
        db?.execSQL(CREATE_FERRY_SOURCE)
    }

    override fun onUpgrade(db: SQLiteDatabase?, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 4) db?.execSQL(CREATE_TABLE_HOLIDAYS)
        if (oldVersion < 5) db?.execSQL(CREATE_INDEX_HOLIDAYS)
        if (oldVersion < 8) db?.execSQL("DROP INDEX IF EXISTS times_from")
        if (oldVersion < 9) db?.execSQL("ALTER TABLE $TIMES ADD COLUMN fare TEXT")
        if (oldVersion < 10) db?.execSQL("ALTER TABLE $TIMES ADD COLUMN via TEXT")
        if (oldVersion < 11) db?.execSQL("DROP INDEX IF EXISTS times_from_time")
        if (oldVersion < 12) db?.execSQL(CREATE_FERRY_SOURCE)
        if (oldVersion < 13) {
            db?.execSQL("ALTER TABLE $TIMES ADD COLUMN nextDay INTEGER NOT NULL DEFAULT 0")
            db?.execSQL("DROP INDEX IF EXISTS times_unique")
            db?.execSQL(CREATE_UNIQUE_INDEX_TIMES)
        }
    }
}
