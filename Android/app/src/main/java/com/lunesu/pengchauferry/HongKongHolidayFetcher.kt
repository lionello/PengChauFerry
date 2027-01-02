package com.lunesu.pengchauferry

import org.joda.time.LocalDate
import org.joda.time.format.ISODateTimeFormat
import org.json.JSONObject

internal object HongKongHolidayFetcher {
    const val url = "https://www.1823.gov.hk/common/ical/en.json"
    private val format = ISODateTimeFormat.basicDate()

    fun parse(body: ByteArray): List<LocalDate> {
        val calendars = JSONObject(body.toString(Charsets.UTF_8).removePrefix("\uFEFF")).getJSONArray("vcalendar")
        val dates = buildSet {
            for (index in 0 until calendars.length()) {
                val events = calendars.getJSONObject(index).getJSONArray("vevent")
                for (event in 0 until events.length()) {
                    val date = events.getJSONObject(event).getJSONArray("dtstart").getString(0)
                    add(format.parseLocalDate(date))
                }
            }
        }
        require(dates.size >= 15)
        return dates.sorted()
    }
}
