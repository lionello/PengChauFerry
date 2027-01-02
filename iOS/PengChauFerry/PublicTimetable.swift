import Foundation

struct PublicTimetable: Codable {
    private struct Stop: Codable {
        let pier: FerryPier
        let minute: Int
    }

    private struct Trip: Codable {
        let id: String
        let stops: [Stop]
        let days: UInt8
        let fare: String
        let note: String?
        let fromDate: String?
        let throughDate: String?
        let skipDates: [String]?

        func runs(_ date: String, _ day: FerryDay) -> Bool {
            days & day.rawValue != 0 && (fromDate.map { date >= $0 } ?? true) &&
                (throughDate.map { date <= $0 } ?? true) && !(skipDates?.contains(date) ?? false)
        }
    }

    private let version: Int
    private let routes: [String: [Trip]]
    private static let file = "public-timetable-v1"

    static let source = ConditionalSource(
        url: URL(string: "https://raw.githubusercontent.com/lionello/PengChauFerry/master/Timetable/\(file).json")!,
        file: ConditionalSource<PublicTimetable>.cacheFile(file),
        parse: parse
    )

    static func bundled(in bundle: Bundle = .main) -> PublicTimetable? {
        guard let url = bundle.url(forResource: file, withExtension: "json"),
              let data = try? Data(contentsOf: url) else { return nil }
        return try? parse(data)
    }

    static func parse(_ data: Data) throws -> PublicTimetable {
        let timetable = try JSONDecoder().decode(PublicTimetable.self, from: data)
        let all = timetable.routes.values.flatMap { $0 }
        guard timetable.version == 1,
              Set(timetable.routes.keys) == ["tsui-wah", "peng-chau-kai-to", "sun-ferry"],
              timetable.routes.values.allSatisfy({ $0.count >= 2 }),
              Set(all.map(\.id)).count == all.count,
              all.allSatisfy(validTrip) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        return timetable
    }

    private static func validTrip(_ trip: Trip) -> Bool {
        let stops = trip.stops
        let dates = [trip.fromDate, trip.throughDate].compactMap { $0 } + (trip.skipDates ?? [])
        return (2...4).contains(stops.count) && trip.days != 0 &&
            [nil, "school_days_only", "confirm_evening"].contains(trip.note) &&
            Set(stops.map(\.pier)).count == stops.count &&
            stops.allSatisfy { (0..<2880).contains($0.minute) } &&
            zip(stops, stops.dropFirst()).allSatisfy { $0.minute < $1.minute } &&
            dates.allSatisfy { LocalDate.parse($0)?.toString() == $0 } &&
            (trip.fromDate ?? "") <= (trip.throughDate ?? "9999")
    }

    func departures(from: FerryPier, date: LocalDate, day: FerryDay, nextDay: Bool) -> [Ferry] {
        let serviceDate = date.toString()
        return routes.keys.sorted().flatMap { routes[$0] ?? [] }
            .filter { $0.runs(serviceDate, day) }.flatMap { trip -> [Ferry] in
                guard let index = trip.stops.firstIndex(where: { $0.pier == from }) else { return [] }
                let boarding = trip.stops[index]
                guard (boarding.minute >= 1440) == nextDay else { return [] }
                let subsequent = trip.stops.dropFirst(index + 1)
                return subsequent.enumerated().map { offset, stop in
                    Ferry(time: LocalTime(secs: Double(boarding.minute % 1440) * 60),
                          from: from, to: stop.pier, dur: Double(stop.minute - boarding.minute) * 60,
                          days: FerryDays(rawValue: trip.days), fare: trip.fare,
                          via: offset > 0 ? subsequent.first?.pier : nil, nextDay: nextDay, note: trip.note)
                }
            }.sorted { $0.time < $1.time }
    }
}
