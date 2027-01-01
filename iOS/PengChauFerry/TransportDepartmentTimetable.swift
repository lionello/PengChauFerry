import Foundation

enum TransportDepartmentTimetable: String, CaseIterable {
    case central = "central_pc"
    case discoveryPengChau = "db_pc_tm"
    case discoveryMuiWo = "db_mw"
    case interIslands = "pc_mw_cmw_cc"

    private enum ParseError: Error { case invalidTimetable }

    var piers: [FerryPier] {
        switch self {
        case .central: return [.Central, .PengChau, .HeiLingChau]
        case .discoveryPengChau: return [.DiscoveryBay, .PengChau, .TrappistMonastery]
        case .discoveryMuiWo: return [.DiscoveryBay, .MuiWo]
        case .interIslands: return [.PengChau, .MuiWo, .ChiMaWan, .CheungChau]
        }
    }

    private static let baseURL = "https://www.td.gov.hk/datagovhk_td/ferry-tt-ft/resources/en/"
    static let sources = Dictionary(uniqueKeysWithValues: allCases.map { route in
        let url = URL(string: baseURL + "ferry_\(route.rawValue)_timetable_eng.csv")!
        return (route, ConditionalSource(url: url, file: ConditionalSource<[Ferry]>.cacheFile(route.rawValue), parse: route.parse))
    })

    func parse(_ data: Data) throws -> [Ferry] {
        guard let text = String(data: data, encoding: .utf8) else { throw ParseError.invalidTimetable }
        let rows = try Self.csvRows(text)
        guard rows.first == ["Direction", "Service Date", "Service Hour", "Remark"] else {
            throw ParseError.invalidTimetable
        }
        var seen = Set<String>()
        let ferries = try rows.dropFirst().compactMap { row -> [Ferry]? in
            guard row.count == 4 else { throw ParseError.invalidTimetable }
            // School-only service needs a school calendar, which the timetable doesn't provide.
            if self == .discoveryMuiWo && row[1] == "Mondays to Fridays (School Days only)" { return nil }
            let endpoints = row[0].components(separatedBy: " to ")
            guard endpoints.count == 2, let from = Self.pier(endpoints[0]), let to = Self.pier(endpoints[1]),
                  from != to, piers.contains(from), piers.contains(to), let time = Self.time(row[2]),
                  let days = Self.days(row[1]) else { throw ParseError.invalidTimetable }
            let remarks = Set(row[3].split(separator: ",").map {
                $0.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ".0", with: "")
            })
            let ferries = try sailings(from: from, to: to, time: time, days: days, remarks: remarks)
            return ferries
        }.flatMap { $0 }
        let unique = ferries.filter { seen.insert($0.id).inserted }
        // A missing direction generally indicates a truncated or changed source.
        guard piers.allSatisfy({ pier in unique.contains { $0.from == pier } }),
              unique.count >= minimumRows else { throw ParseError.invalidTimetable }
        return unique
    }

    private var minimumRows: Int {
        switch self {
        case .central: return 80
        case .discoveryPengChau: return 50
        case .discoveryMuiWo: return 12
        case .interIslands: return 20
        }
    }

    private func sailings(from: FerryPier, to: FerryPier, time: LocalTime,
                          days: FerryDays, remarks: Set<String>) throws -> [Ferry] {
        func ferry(_ minutes: Double, _ fare: String, _ serviceDays: FerryDays,
                   via: FerryPier? = nil, nextDay: Bool = false) -> Ferry {
            Ferry(time: time, from: from, to: to, dur: minutes * 60, days: serviceDays, fare: fare,
                  via: via, nextDay: nextDay ? true : nil)
        }
        switch self {
        case .central:
            guard remarks.isSubset(of: ["1"]) else { throw ParseError.invalidTimetable }
            let isCentral = from == .Central || to == .Central
            return [ferry(isCentral ? 27 : 7,
                          isCentral ? (days == .SundayAndHolidays ? "46.6" : "31.9") : "21.0",
                          days, nextDay: remarks.contains("1"))]
        case .discoveryPengChau:
            guard remarks.isSubset(of: ["1", "2", "3"]) else { throw ParseError.invalidTimetable }
            let via: FerryPier? = remarks.contains("1") ? .TrappistMonastery : nil
            return [ferry(from == .TrappistMonastery ? 10 : (via == nil ? 10 : 15),
                          remarks.contains("3") ? "45.0" : "9.0",
                          remarks.contains("2") ? .Saturday : days, via: via)]
        case .discoveryMuiWo:
            guard remarks.isSubset(of: ["1", "2"]) else { throw ParseError.invalidTimetable }
            if remarks.contains("1") { return [ferry(25, "12.0", .Saturday)] }
            if remarks.contains("2") { return [ferry(25, "15.0", .SundayAndHolidays)] }
            return [ferry(25, "12.0", .Saturday), ferry(25, "15.0", .SundayAndHolidays)]
        case .interIslands:
            guard remarks.isSubset(of: ["1", "2", "3"]) else { throw ParseError.invalidTimetable }
            let minutes: Double
            switch Set([from, to]) {
            case [.PengChau, .MuiWo], [.CheungChau, .ChiMaWan]: minutes = 20
            case [.MuiWo, .ChiMaWan]: minutes = 15
            case [.MuiWo, .CheungChau]: minutes = 35
            default: throw ParseError.invalidTimetable
            }
            return [ferry(minutes, "16.3", days)]
        }
    }

    private static func pier(_ text: String) -> FerryPier? {
        let name = text.filter { !$0.isWhitespace }
        return name == "ChueungChau" ? .CheungChau : FerryPier(rawValue: name)
    }

    private static func days(_ text: String) -> FerryDays? {
        switch text {
        case "Mondays to Saturdays except public holidays", "Mondays to Saturdays (except public holidays)":
            return .MondayToSaturday
        case "Sundays and public holidays", "Sundays & public holidays": return .SundayAndHolidays
        case "Saturdays, Sundays and public holidays": return [.Saturday, .SundayAndHolidays]
        case "Daily": return .EVERYDAY
        default: return nil
        }
    }

    private static func time(_ text: String) -> LocalTime? {
        let parts = text.lowercased().split(whereSeparator: \.isWhitespace)
        guard parts.count == 2 else { return nil }
        let clock = parts[0].split(whereSeparator: { $0 == ":" || $0 == "." })
        let marker = parts[1].filter { $0 != "." }
        guard (1...2).contains(clock.count), let hour = Int(clock[0]), (1...12).contains(hour),
              let minute = clock.count == 2 ? Int(clock[1]) : 0, (0...59).contains(minute),
              ["am", "pm", "noon"].contains(marker), marker != "noon" || hour == 12 else { return nil }
        return LocalTime(secs: Double(((hour % 12 + (marker == "am" ? 0 : 12)) * 60 + minute) * 60))
    }

    private static func csvRows(_ text: String) throws -> [[String]] {
        var rows: [[String]] = []
        var row: [String] = []
        var field = ""
        var quoted = false
        var input = text.drop(while: { $0 == "\u{FEFF}" }).makeIterator()
        while let character = input.next() {
            switch character {
            case "\"": quoted.toggle()
            case "," where !quoted:
                row.append(field.trimmingCharacters(in: .whitespaces))
                field = ""
            case "\r\n", "\n", "\r":
                if quoted { field.append(character); continue }
                row.append(field.trimmingCharacters(in: .whitespaces))
                if row != [""] { rows.append(row) }
                row.removeAll()
                field = ""
            default: field.append(character)
            }
        }
        if quoted { throw ParseError.invalidTimetable }
        if !row.isEmpty || !field.isEmpty { rows.append(row + [field.trimmingCharacters(in: .whitespaces)]) }
        return rows
    }
}
