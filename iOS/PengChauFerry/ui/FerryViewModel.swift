//
//  FerryViewModel.swift
//  PengChauFerry
//
//  Created by Lionello Lunesu on 7/3/2020.
//  Copyright © 2020 Lionello Lunesu. All rights reserved.
//

import Foundation
import Combine

final class FerryViewModel: ObservableObject {
    private let ferryRepository: FerryRepository
    private let holidayRepository: HolidayRepository

    init(ferryRepository: FerryRepository, holidayRepository: HolidayRepository) {
        self.ferryRepository = ferryRepository
        self.holidayRepository = holidayRepository
    }

    convenience init() {
        self.init(ferryRepository: FerryRepository(), holidayRepository: HolidayRepository())
    }

    struct State {
        let ferries: [Ferry]
        let from: FerryPier
        let day: FerryDay
    }

    @Published private(set) var state: State?
    private(set) var time = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    private var _time: LocalDateTime {
        LocalDateTime.now()
    }

    internal func shouldRefresh(lastRefresh: LocalDateTime?) -> Bool {
        lastRefresh?.toLocalDate() != today
    }

    private func shouldRefresh() -> Bool {
        holidayRepository.shouldRefresh()
            || ferryRepository.shouldRefresh()
            || shouldRefresh(lastRefresh: Preferences().lastRefresh)
    }

    private func updateState(from: FerryPier, dow: FerryDay, autoRefresh: Bool, filtered: Bool) {
        let yesterday = Calendar.autoupdatingCurrent.date(byAdding: .day, value: -1, to: _time)!
        let previousDate = yesterday.toLocalDate()
        var ferries = ferryRepository.getFerries(from: from, date: today, previousDate: previousDate,
                                                day: dow, previousDay: getDay(date: previousDate))
        if filtered {
            let now = _time.toLocalTime()
            ferries = ferries.filter { $0.time >= now }
        }
        self.state = State(ferries: ferries, from: from, day: dow)
        if autoRefresh && shouldRefresh() {
            refreshAndUpdate(from: from)
        }
    }

    private var today: LocalDate {
        _time.toLocalDate()
    }

    func getDay(date: LocalDate) -> FerryDay {
        return holidayRepository.getHoliday(day: date) ? FerryDay.Holiday : FerryDay.fromDate(date)
    }

    func switchPier(_ pier: FerryPier) {
        updateState(from: pier, dow: getDay(date: today), autoRefresh: true, filtered: true)
    }

    private func refreshAndUpdate(from: FerryPier?, filtered: Bool = true) {
        let group = DispatchGroup()

        group.enter()
        ferryRepository.refresh {
            group.leave()
        }

        group.enter()
        holidayRepository.refresh {
            group.leave()
        }

        group.notify(queue: .main) {
            Preferences().lastRefresh = .now()
            if let it = from, self.state?.from == it {
                self.updateState(from: it, dow: self.getDay(date: self.today), autoRefresh: false, filtered: filtered)
            }
        }
    }

    func refresh() {
        refreshAndUpdate(from: state?.from)
    }

    func fetchAll() {
        if let it = state {
            updateState(from: it.from, dow: it.day, autoRefresh: false, filtered: false)
            refreshAndUpdate(from: it.from, filtered: false)
        }
    }

    func toggleHoliday() -> Bool {
        let today = self.today
        let isHoliday = getDay(date: today) == .Holiday
        holidayRepository.setHoliday(day: today, isHoliday: !isHoliday)
        if let it = state {
            updateState(from: it.from, dow: getDay(date: today), autoRefresh: true, filtered: true)
        }
        return !isHoliday
    }

}
