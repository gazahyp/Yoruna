import SwiftUI

/// How much of the daily reading goal is done. A tap sets the goal.
struct ReadingGoalCard: View {
    @Environment(ReadingGoal.self) private var goal

    private static let choices = [0, 10, 15, 20, 30, 45, 60, 90, 120]

    var body: some View {
        let week = goal.week()
        VStack(spacing: 10) {
            menu
            if week.contains(where: { $0.minutes > 0 }) { WeekChart(week: week, goal: goal.minutes) }
        }
    }

    private var menu: some View {
        @Bindable var goal = goal
        let streak = goal.streak()
        return Menu {
            Picker("Target baca harian", selection: $goal.minutes) {
                ForEach(Self.choices, id: \.self) { Text($0 == 0 ? "Tanpa target" : "\($0) menit").tag($0) }
            }
        } label: {
            HStack(spacing: 14) {
                ring
                VStack(alignment: .leading, spacing: 3) {
                    Text("Target baca harian").font(.headline).foregroundStyle(.primary)
                    Text(goal.minutes == 0
                        ? "Ketuk untuk memasang target"
                        : "\(goal.minutesRead()) dari \(goal.minutes) menit hari ini")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: 0)
                if streak > 0 {
                    Label("\(streak)", systemImage: "flame.fill")
                        .font(.headline)
                        .foregroundStyle(.orange)
                        .accessibilityLabel("\(streak) hari berturut-turut")
                }
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .accessibilityIdentifier("target-baca")
    }

    private var ring: some View {
        let progress = goal.progress()
        return ZStack {
            Circle().stroke(.white.opacity(0.12), lineWidth: 5)
            Circle()
                .trim(from: 0, to: progress)
                .stroke(.tint, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                .rotationEffect(.degrees(-90))
            Image(systemName: progress >= 1 ? "checkmark" : "book.fill").font(.footnote.bold())
        }
        .frame(width: 44, height: 44)
        .animation(.spring(response: 0.5, dampingFraction: 0.7), value: progress)
    }
}

/// One bar for each of the last seven days. Days that reached the goal, and today, stand out.
private struct WeekChart: View {
    let week: [ReadingGoal.Day]
    let goal: Int

    private static let height: CGFloat = 48

    var body: some View {
        let most = max(week.map(\.minutes).max() ?? 0, goal, 1)
        VStack(alignment: .leading, spacing: 6) {
            Text("7 hari terakhir: \(week.map(\.minutes).reduce(0, +)) menit")
                .font(.caption)
                .foregroundStyle(.secondary)
            HStack(alignment: .bottom, spacing: 8) {
                ForEach(week) { day in bar(day, most: most) }
            }
        }
        .padding(.bottom, 4)
    }

    private func bar(_ day: ReadingGoal.Day, most: Int) -> some View {
        let isToday = day.id == week.last?.id
        let isReached = goal > 0 && day.minutes >= goal
        let style: AnyShapeStyle = day.minutes == 0
            ? AnyShapeStyle(.white.opacity(0.12))
            : AnyShapeStyle(TintShapeStyle().opacity(isToday || isReached ? 1 : 0.45))
        return VStack(spacing: 4) {
            Text(day.minutes > 0 ? "\(day.minutes)" : " ").foregroundStyle(.secondary)
            RoundedRectangle(cornerRadius: 6, style: .continuous)
                .fill(style)
                .frame(height: max(4, Self.height * CGFloat(day.minutes) / CGFloat(most)))
            Text(day.date.formatted(.dateTime.weekday(.abbreviated).locale(Locale(identifier: "id"))))
                .fontWeight(isToday ? .bold : .regular)
                .foregroundStyle(isToday ? AnyShapeStyle(.tint) : AnyShapeStyle(.secondary))
        }
        .font(.caption2)
        .lineLimit(1)
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(day.date.formatted(.dateTime.weekday(.wide).locale(Locale(identifier: "id")))): \(day.minutes) menit")
    }
}
