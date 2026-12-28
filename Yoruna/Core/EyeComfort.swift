import SwiftUI

/// Warm light over the pages in the evening and at night. The color is multiplied, so black stays black.
enum NightFilter: String, CaseIterable, Identifiable {
    case off, light, medium, strong

    var id: String { rawValue }

    var name: String {
        switch self {
        case .off: "Mati"
        case .light: "Tipis"
        case .medium: "Sedang"
        case .strong: "Kuat"
        }
    }

    private var tint: (red: Double, green: Double, blue: Double) {
        switch self {
        case .off: (255, 255, 255)
        case .light: (255, 230, 200)
        case .medium: (255, 210, 156)
        case .strong: (255, 184, 112)
        }
    }

    /// Nil when there is nothing to draw at `date`.
    func color(at date: Date, calendar: Calendar = .current) -> Color? {
        let part = Self.partOfNight(date, calendar: calendar)
        guard self != .off, part > 0 else { return nil }
        func mix(_ value: Double) -> Double { 1 - (1 - value / 255) * part }
        return Color(red: mix(tint.red), green: mix(tint.green), blue: mix(tint.blue))
    }

    /// Comes up from 19:00 to 20:00 and goes from 05:00 to 06:00, so that nobody sees it switch.
    static func partOfNight(_ date: Date, calendar: Calendar = .current) -> Double {
        let time = calendar.dateComponents([.hour, .minute], from: date)
        let hour = Double(time.hour ?? 12) + Double(time.minute ?? 0) / 60
        if hour >= 6, hour < 19 { return 0 }
        return min(hour >= 19 ? hour - 19 : 6 - hour, 1)
    }
}

/// Counts how long the user reads without a rest.
struct EyeBreak {
    static let choices = [0, 20, 30, 45, 60]
    private static let longestStep = 30.0
    private static let rest = 5 * 60.0

    private var readSeconds = 0.0
    private var lastTick: Date?

    /// Call this again and again while the reader is open. Returns true when it is time to look away for a moment.
    mutating func tick(at now: Date, everyMinutes: Int) -> Bool {
        if let lastTick {
            let passed = now.timeIntervalSince(lastTick)
            // Between a step and a rest the reader was closed for a moment. That counts as neither.
            if passed >= Self.rest {
                readSeconds = 0
            } else if passed >= 0, passed <= Self.longestStep {
                readSeconds += passed
            }
        }
        lastTick = now
        guard everyMinutes > 0, readSeconds >= Double(everyMinutes) * 60 else { return false }
        readSeconds = 0
        return true
    }
}
