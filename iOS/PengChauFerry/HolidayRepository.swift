import Foundation

open class HolidayRepository {
    private var dates = Set(HongKongHolidayFetcher.cached.map { $0.toString() })
    private var overrides: [String: Bool] = [:]

    open func getHoliday(day: LocalDate) -> Bool {
        let key = day.toString()
        return overrides[key] ?? dates.contains(key)
    }

    open func setHoliday(day: LocalDate, isHoliday: Bool) {
        overrides[day.toString()] = isHoliday
    }

    open func shouldRefresh() -> Bool { false }

    open func refresh(completion: @escaping () -> Void) {
        HongKongHolidayFetcher.fetch { holidays in
            self.dates = Set(holidays.map { $0.toString() })
            completion()
        }
    }
}
