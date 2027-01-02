package com.lunesu.pengchauferry

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.joda.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FerryRepositoryTest {
    private val db = DbOpenHelper(null)

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testClean() {
        val repo = FerryRepository(db)
        assertEquals(0, repo.getFerries(FerryPier.PengChau, FerryDay.Monday).size)
    }

    @Test
    fun testOfflineSnapshotAndPreviousServiceDay() {
        val repo = FerryRepository(db, InstrumentationRegistry.getInstrumentation().targetContext)
        val monday = repo.getFerries(FerryPier.Central, FerryDay.Monday, FerryDay.Sunday)
        assertTrue(monday.any { it.to == FerryPier.PengChau && it.time == LocalTime(7, 10) })
        assertTrue(monday.any { it.time == LocalTime(0, 30) && it.nextDay && it.days == FerryDay.SundayAndHolidays })
        assertFalse(monday.any { it.time == LocalTime(0, 30) && it.days == FerryDay.MondayToSaturday })
    }
}
