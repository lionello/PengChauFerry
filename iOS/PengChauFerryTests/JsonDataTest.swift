//
//  JsonDataTest.swift
//  PengChauFerryTests
//
//  Created by Lionello Lunesu on 8/3/2020.
//  Copyright © 2020 Lionello Lunesu. All rights reserved.
//

import XCTest
@testable import PengChauFerry

class JsonDataTest: XCTestCase {

    func testLoad() {
        let data = JsonData.load(from: Bundle(for: JsonDataTest.self))
        XCTAssertNotNil(data)

        XCTAssertNotEqual(0, data?.holidays.count)
        XCTAssertNotEqual(0, data?.ferries.count)
        XCTAssert(data!.ferries[0].dur >= 600) // at least 10 minutes
    }

}

final class PublicTimetableTest: XCTestCase {
    private func departures(_ schedule: PublicTimetable, _ pier: FerryPier, _ date: String,
                            nextDay: Bool = false, holiday: Bool = false) throws -> [Ferry] {
        let serviceDate = try XCTUnwrap(LocalDate.parse(date))
        return schedule.departures(from: pier, date: serviceDate,
                                   day: holiday ? .Holiday : .fromDate(serviceDate), nextDay: nextDay)
    }

    func testDestinationsFollowActualStops() throws {
        let schedule = try XCTUnwrap(PublicTimetable.bundled())
        let trappist = try departures(schedule, .TrappistMonastery, "2027-01-04")
        XCTAssertEqual(trappist.filter { $0.time == LocalTime.parse("11:30") }.map(\.to), [.DiscoveryBay])
        XCTAssertEqual(trappist.filter { $0.time == LocalTime.parse("08:10") }.map(\.to), [.PengChauPublic])
        let through = try departures(schedule, .CheungChau, "2027-01-04")
        XCTAssertTrue(through.contains { $0.time == LocalTime.parse("06:00") && $0.to == .PengChau })
        XCTAssertFalse(through.contains { $0.time == LocalTime.parse("06:00") && $0.to == .ChiMaWan })
        XCTAssertFalse(try departures(schedule, .MuiWo, "2027-01-04").contains {
            $0.time == LocalTime.parse("17:20") && $0.to == .PengChau
        })
    }

    func testDateRulesApplyToTheServiceDay() throws {
        let schedule = try XCTUnwrap(PublicTimetable.bundled())
        XCTAssertTrue(try departures(schedule, .MuiWoLanding, "2027-01-04").contains {
            $0.to == .PengChauPublic && $0.note == "school_days_only"
        })
        XCTAssertTrue(try departures(schedule, .MuiWoLanding, "2027-01-04", holiday: true).isEmpty)
        XCTAssertTrue(try departures(schedule, .MuiWoLanding, "2026-12-29").isEmpty)
        XCTAssertFalse(try departures(schedule, .ChiMaWan, "2026-12-28").contains { $0.time == LocalTime.parse("11:10") })
        XCTAssertTrue(try departures(schedule, .ChiMaWan, "2026-12-29").contains {
            $0.time == LocalTime.parse("11:10") && $0.to == .PengChau
        })
        XCTAssertTrue(try departures(schedule, .MuiWo, "2026-10-25").contains { $0.time == LocalTime.parse("09:25") })
        XCTAssertTrue(try departures(schedule, .MuiWo, "2026-10-26").contains { $0.time == LocalTime.parse("09:20") })
        XCTAssertTrue(try departures(schedule, .PengChau, "2027-01-04").contains {
            $0.time == LocalTime.parse("23:45") && $0.endTime == LocalTime(secs: 86_700)
        })
        XCTAssertTrue(try departures(schedule, .MuiWo, "2027-01-04", nextDay: true).isEmpty)
    }
}
