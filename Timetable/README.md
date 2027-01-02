# Peng Chau public sailings

Both apps bundle and conditionally refresh `public-timetable-v1.json`. Edits to
the file trigger both mobile CI workflows. HKKF and the weekend Discovery Bay
to Mui Wo service still refresh from the Transport Department CSVs.

Each route contains ordered trips with stable IDs, a service-day bitmask
(Monday is 1, Sunday is 64, public holiday is 128), an adult fare in HKD, and
local stop times in minutes from the start of the service day. A time of 1440
or later belongs to the following calendar day. Optional start and end dates
are inclusive, and `skipDates` excludes dates superseded by a notice. Terminal
arrival times are estimates where the timetable publishes departures only.

- [Sun Ferry's notice and special timetable](https://www.sunferry.com.hk/en/route-and-fare/timetable?route=inter-islands)
  supersede the [regular Transport Department timetable](https://www.td.gov.hk/en/transport_in_hong_kong/public_transport/ferries/service_details/)
  from 26 October 2026 until further notice. Update the effective dates when
  Sun Ferry announces a change. The [26–28 December
  notice](https://www.sunferry.com.hk/en/sun-ferry/news-update/special-notice-temporary-sailing-arrangement-of-interislands-ferry-route-26-28-december/278)
  skips Chi Ma Wan on one sailing.
- [The public pier timetable](https://en.pengchaukaito.com/) identifies the
  Trappist departures that go toward Discovery Bay. Published times differ
  across sources. The [Transport Department's licensed timetable](https://www.td.gov.hk/en/transport_in_hong_kong/public_transport/ferries/service_details/)
  supplies the evening specials, which the app marks for confirmation.
- [Peng Chau Kai To](https://en.pengchaukaito.com/ferry-timetable-fare) publishes
  the morning and afternoon school-day sailings. The operator does not provide
  a continuous school-day calendar. The app labels these sailings as
  school-day only and asks riders to confirm with the operator. Add known
  exceptions from the [operator's notices](https://en.pengchaukaito.com/general-notice)
  before promoting a sailing as date-confirmed.
