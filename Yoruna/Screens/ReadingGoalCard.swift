import SwiftUI

/// How much of the daily reading goal is done. A tap sets the goal.
struct ReadingGoalCard: View {
    @Environment(ReadingGoal.self) private var goal

    private static let choices = [0, 10, 15, 20, 30, 45, 60, 90, 120]

    var body: some View {
        @Bindable var goal = goal
        let streak = goal.streak()
        Menu {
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
