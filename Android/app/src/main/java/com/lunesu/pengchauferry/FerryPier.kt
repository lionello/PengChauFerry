package com.lunesu.pengchauferry

enum class FerryPier {
    Central, // TODO: which pier?
    PengChau,
    PengChauPublic,
    TrappistMonastery,
    DiscoveryBay, // TODO: which pier?
    MuiWo,
    MuiWoLanding,
    CheungChau,
    ChiMaWan,
    HeiLingChau;

    val coordinate get() = COORDS.getValue(this)

    companion object {
        internal val ENUMS = values()

        val COORDS = mapOf(
            Central to Coordinate(22.2871, 114.1602),
            PengChau to Coordinate(22.28458, 114.03711),
            PengChauPublic to Coordinate(22.28425, 114.03794),
            TrappistMonastery to Coordinate(22.2819, 114.0225),
            DiscoveryBay to Coordinate(22.2932261, 114.0215877),
            MuiWo to Coordinate(22.2647, 114.0019),
            MuiWoLanding to Coordinate(22.2644959, 114.0020454),
            CheungChau to Coordinate(22.2084, 114.0287),
            ChiMaWan to Coordinate(22.2393, 113.9995),
            HeiLingChau to Coordinate(22.2579, 114.0280)
        )

        fun findNearest(latitude: Double, longitude: Double, piers: Array<FerryPier> = ENUMS): FerryPier? {
            return piers.minBy { it.coordinate.distance(latitude, longitude) }
        }
    }
}
