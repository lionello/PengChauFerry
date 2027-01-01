import Foundation

enum HongKongHolidayFetcher {
    private static let source = ConditionalSource<[String]>(
        url: URL(string: "https://www.1823.gov.hk/common/ical/en.json")!,
        file: ConditionalSource<[String]>.cacheFile("holidays"),
        parse: parse
    )

    static var cached: [LocalDate] {
        (source.cached ?? JsonData.load(from: .main)?.holidays ?? []).compactMap(LocalDate.parse)
    }

    static func fetch(completion: @escaping ([LocalDate]) -> Void) {
        source.refresh { _ in completion(cached) }
    }

    static func parse(_ data: Data) throws -> [String] {
        let root = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let calendars = root?["vcalendar"] as? [[String: Any]] ?? []
        let dates = calendars.flatMap { $0["vevent"] as? [[String: Any]] ?? [] }.compactMap { event -> String? in
            guard let value = (event["dtstart"] as? [Any])?.first as? String, value.count == 8,
                  value.utf8.allSatisfy({ (48...57).contains($0) }) else { return nil }
            return "\(value.prefix(4))-\(value.dropFirst(4).prefix(2))-\(value.suffix(2))"
        }
        guard Set(dates).count >= 15 else { throw ApiError.NoData }
        return dates
    }
}
