import SwiftUI

extension Color {
    init(hex: UInt32) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }
}

/// The same looks as in the Android app.
enum AppTheme: String, CaseIterable, Identifiable {
    case kacaMalam, halloween, snow, ocean, sakura, aurora, sunset, galaxy, forest, christmas, lava, coffee

    var id: String { rawValue }

    var name: String {
        switch self {
        case .kacaMalam: "Kaca Malam"
        case .halloween: "Halloween"
        case .snow: "Salju"
        case .ocean: "Lautan"
        case .sakura: "Sakura"
        case .aurora: "Aurora"
        case .sunset: "Senja"
        case .galaxy: "Galaksi"
        case .forest: "Hutan"
        case .christmas: "Natal"
        case .lava: "Lava"
        case .coffee: "Kopi"
        }
    }

    private var values: (UInt32, UInt32, UInt32, UInt32) {
        switch self {
        case .kacaMalam: (0x0A1230, 0x8FB2FF, 0x9FC4FF, 0xB7A6FF)
        case .halloween: (0x150A21, 0xFFA04D, 0xC79BFF, 0x9BE564)
        case .snow: (0x0D1B2A, 0xBFE3FF, 0x9FD0E6, 0xD5D9FF)
        case .ocean: (0x021F2E, 0x4FD8EB, 0x6FE0C0, 0xFFC78A)
        case .sakura: (0x26101F, 0xFFB0CF, 0xF2B8C6, 0xFFD6A5)
        case .aurora: (0x061A1E, 0x6EF0B4, 0x8FD3FF, 0xC9A2FF)
        case .sunset: (0x2A0F1E, 0xFF9E7A, 0xFFC46B, 0xF59BD0)
        case .galaxy: (0x120A2E, 0xD09BFF, 0x7FC4FF, 0xFF9AD5)
        case .forest: (0x0B1D12, 0xA3DB7A, 0xE3CF73, 0x86D9B4)
        case .christmas: (0x0C2118, 0xFF8F87, 0x8FDBA0, 0xFFD36E)
        case .lava: (0x1A0D0B, 0xFF8A5C, 0xFFC24D, 0xFF9C9C)
        case .coffee: (0x1F1511, 0xE8BE94, 0xD6C2A8, 0xB9CF9A)
        }
    }

    var background: Color { Color(hex: values.0) }
    var primary: Color { Color(hex: values.1) }
    var secondary: Color { Color(hex: values.2) }
    var tertiary: Color { Color(hex: values.3) }
}

/// The dark page with soft colored light behind the glass cards.
struct ThemeBackground: View {
    @Environment(AppSettings.self) private var settings

    var body: some View {
        let theme = settings.theme
        ZStack {
            theme.background
            RadialGradient(colors: [theme.primary.opacity(0.30), .clear], center: .topLeading, startRadius: 0, endRadius: 420)
            RadialGradient(colors: [theme.tertiary.opacity(0.20), .clear], center: .bottomTrailing, startRadius: 0, endRadius: 460)
        }
        .ignoresSafeArea()
    }
}

extension View {
    func glassCard(_ radius: CGFloat = 22) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        return background(.white.opacity(0.08), in: shape)
            .overlay {
                shape.strokeBorder(
                    LinearGradient(colors: [.white.opacity(0.35), .white.opacity(0.05)], startPoint: .topLeading, endPoint: .bottomTrailing),
                    lineWidth: 1
                )
            }
    }

    func themedPage() -> some View {
        scrollContentBackground(.hidden).background { ThemeBackground() }
    }
}

/// Buttons that give a little under the finger.
struct BouncyButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1)
            .animation(.spring(response: 0.3, dampingFraction: 0.55), value: configuration.isPressed)
    }
}
