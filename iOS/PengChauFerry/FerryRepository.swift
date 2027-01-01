import Foundation

open class FerryRepository {
    private let ferryDao = FerryDao()

    init() {
        JsonFetcher.fetch { ferries, _ in
            ferryDao.save(result: ferries, piers: FerryPier.ENUMS)
        }
        for (route, source) in TransportDepartmentTimetable.sources {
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

    open func shouldRefresh() -> Bool { false }

    open func refresh(completion: @escaping () -> Void) {
        let group = DispatchGroup()
        for (route, source) in TransportDepartmentTimetable.sources {
            group.enter()
            source.refresh { ferries in
                if let ferries = ferries { self.ferryDao.save(result: ferries, piers: route.piers) }
                group.leave()
            }
        }
        group.notify(queue: .main, execute: completion)
    }
}
