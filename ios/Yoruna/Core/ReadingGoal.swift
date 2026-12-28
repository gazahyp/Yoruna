import Foundation
import Observation

/// How long the user read on each day, next to the time they want to read every day.
@MainActor
@Observable
final class ReadingGoal {
    var minutes: Int { didSet { store.set(minutes, forKey: "goalMinutes") } }
    /// Seconds by day, such as "2026-12-28".
    private(set) var days: [String: Int]

    @ObservationIgnored private let store: UserDefaults

    init(store: UserDefaults = .standard) {
        self.store = store
        minutes = store.integer(forKey: "goalMinutes")
        days = store.dictionary(forKey: "readingDays") as? [String: Int] ?? [:]
    }

    /// Returns true when these seconds are what reached the goal of today.
    @discardableResult
    func add(seconds: Int, now: Date = .now) -> Bool {
        let today = Self.key(now)
        let before = days[today] ?? 0
        days[today] = before + seconds
        let oldest = Self.key(Self.day(-400, from: now))
        days = days.filter { $0.key > oldest }
        store.set(days, forKey: "readingDays")
        return minutes > 0 && before < minutes * 60 && before + seconds >= minutes * 60
    }

    func minutesRead(now: Date = .now) -> Int { (days[Self.key(now)] ?? 0) / 60 }

    func progress(now: Date = .now) -> Double {
        minutes > 0 ? min(1, Double(days[Self.key(now)] ?? 0) / Double(minutes * 60)) : 0
    }

    /// Days in a row that reached the goal. Today only counts once it is reached.
    func streak(now: Date = .now) -> Int {
        guard minutes > 0 else { return 0 }
        func isReached(_ offset: Int) -> Bool { (days[Self.key(Self.day(offset, from: now))] ?? 0) >= minutes * 60 }
        var offset = isReached(0) ? 0 : -1
        var count = 0
        while isReached(offset) {
            count += 1
            offset -= 1
        }
        return count
    }

    struct Day: Identifiable, Equatable {
        let date: Date
        let minutes: Int

        var id: Date { date }
    }

    /// The last seven days, today last.
    func week(now: Date = .now) -> [Day] {
        (-6...0).map { offset in
            let date = Self.day(offset, from: now)
            return Day(date: date, minutes: (days[Self.key(date)] ?? 0) / 60)
        }
    }

    private static func day(_ offset: Int, from now: Date) -> Date {
        Calendar(identifier: .gregorian).date(byAdding: .day, value: offset, to: now) ?? now
    }

    private static func key(_ date: Date) -> String {
        let parts = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }
}
