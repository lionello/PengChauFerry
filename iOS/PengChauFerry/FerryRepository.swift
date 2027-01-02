import Foundation

open class FerryRepository {
    private let ferryDao = FerryDao()
    private var publicTimetable = PublicTimetable.source.cached ?? PublicTimetable.bundled()
    private let replacedRoutes: [TransportDepartmentTimetable] = [.discoveryPengChau, .interIslands]

    init() {
        JsonFetcher.fetch { ferries, _ in
            ferryDao.save(result: ferries, piers: FerryPier.ENUMS)
        }
        for (route, source) in TransportDepartmentTimetable.sources where !replacedRoutes.contains(route) {
            if let cached = source.cached { ferryDao.save(result: cached, piers: route.piers) }
        }
    }

    open func getFerries(from: FerryPier, dow: FerryDay) -> [Ferry] {
        ferryDao.query(from: from, dow: dow)
    }

    func getFerries(from: FerryPier, dow: FerryDay, previousDay: FerryDay) -> [Ferry] {
        let normal = getFerries(from: from, dow: dow).filter { $0.nextDay != true }
        let afterMidnight = getFerries(from: from, dow: previousDay).filter { $0.nextDay == true }
        return (normal + afterMidnight).sorted { $0.time < $1.time }
    }

    func getFerries(from: FerryPier, date: LocalDate, previousDate: LocalDate,
                    day: FerryDay, previousDay: FerryDay) -> [Ferry] {
        let departures = getFerries(from: from, dow: day, previousDay: previousDay)
        guard let publicTimetable else { return departures }
        let base = departures.filter { ferry in
            !replacedRoutes.contains { $0.piers.contains(ferry.from) && $0.piers.contains(ferry.to) }
        }
        let direct: [Ferry]
        switch from {
        case .MuiWoLanding:
            direct = getFerries(from: .MuiWo, dow: day, previousDay: previousDay)
                .filter { $0.to == .DiscoveryBay }.map { f in
                    Ferry(time: f.time, from: from, to: f.to, dur: f.dur, days: f.days, fare: f.fare,
                          via: f.via, nextDay: f.nextDay)
                }
        case .MuiWo:
            direct = base.filter { $0.to != .DiscoveryBay }
        case .DiscoveryBay:
            direct = base.map { f in
                guard f.to == .MuiWo else { return f }
                return Ferry(time: f.time, from: f.from, to: .MuiWoLanding, dur: f.dur, days: f.days,
                             fare: f.fare, via: f.via, nextDay: f.nextDay)
            }
        default:
            direct = base
        }
        return (direct + publicTimetable.departures(from: from, date: date, day: day, nextDay: false)
                + publicTimetable.departures(from: from, date: previousDate, day: previousDay, nextDay: true))
            .sorted { $0.time < $1.time }
    }

    open func shouldRefresh() -> Bool { false }

    open func refresh(completion: @escaping () -> Void) {
        let group = DispatchGroup()
        group.enter()
        PublicTimetable.source.refresh { timetable in
            if let timetable { self.publicTimetable = timetable }
            group.leave()
        }
        for (route, source) in TransportDepartmentTimetable.sources where !replacedRoutes.contains(route) {
            group.enter()
            source.refresh { ferries in
                if let ferries = ferries { self.ferryDao.save(result: ferries, piers: route.piers) }
                group.leave()
            }
        }
        group.notify(queue: .main, execute: completion)
    }
}
