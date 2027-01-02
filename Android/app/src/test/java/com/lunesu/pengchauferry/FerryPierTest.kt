package com.lunesu.pengchauferry

import org.junit.Assert.assertEquals
import org.junit.Test

class FerryPierTest {
    @Test
    fun testName() {
        assertEquals("PengChau", FerryPier.PengChau.name)
    }

    @Test
    fun testToString() {
        assertEquals("PengChau", FerryPier.PengChau.toString())
    }

    @Test
    fun testValueOf() {
        assertEquals(FerryPier.PengChau, FerryPier.valueOf("PengChau"))
    }

    @Test
    fun testNearest() {
        assertEquals(FerryPier.PengChau, FerryPier.findNearest(22.28458, 114.03711))
        assertEquals(FerryPier.PengChauPublic, FerryPier.findNearest(22.28425, 114.03794))
        assertEquals(FerryPier.Central, FerryPier.findNearest(22.286, 114.161))
    }

    @Test
    fun testNearestCustom() {
        assertEquals(FerryPier.MuiWo, FerryPier.findNearest(22.279, 114.046, arrayOf(FerryPier.MuiWo)))
    }
}
