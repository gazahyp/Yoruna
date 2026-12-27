import SwiftUI

struct SettingsView: View {
    @Environment(AppSettings.self) private var settings
    @Environment(MusicPlayer.self) private var music
    @Environment(AppUpdate.self) private var update

    var body: some View {
        @Bindable var settings = settings
        NavigationStack {
            List {
                Group {
                    if let release = update.available {
                        Section {
                            Link(destination: release.html_url) {
                                Label("Versi \(release.version) tersedia", systemImage: "arrow.down.circle.fill")
                            }
                        }
                    }

                    Section {
                        themes
                        Stepper("Kolom koleksi: \(settings.columns)", value: $settings.columns, in: 2...5)
                    } header: { Text("Tampilan") }

                    Section {
                        Picker("Cara baca", selection: $settings.readingMode) {
                            ForEach(ReadingMode.allCases) { Text($0.name).tag($0) }
                        }
                        .id(settings.theme)
                        Picker("Bahasa komik", selection: $settings.language) {
                            ForEach(contentLanguages, id: \.0) { Text($0.1).tag($0.0) }
                        }
                        .id(settings.theme)
                    } header: { Text("Membaca") }

                    Section {
                        Button { music.open() } label: { Label("Buka YouTube Music", systemImage: "music.note") }
                        Toggle("Ikon musik mengambang", isOn: $settings.showsMusicBubble)
                    } header: { Text("Musik") } footer: {
                        Text("Geser ikonnya ke mana saja. Masuk akun lewat halaman musik.")
                    }

                    Section {
                        Picker("DNS", selection: $settings.dns) {
                            ForEach(DnsChoice.allCases) { Text($0.name).tag($0) }
                        }
                        .id(settings.theme)
                    } header: { Text("Jaringan") } footer: {
                        Text("Ganti kalau komik tidak mau dimuat. Tidak berlaku untuk musik.")
                    }

                    Section {
                        LabeledContent("Versi", value: AppUpdate.installedVersion)
                        LabeledContent("Dibuat oleh", value: "Gaza")
                        Link("Komik dari MangaDex", destination: URL(string: "https://mangadex.org")!)
                        Link("Pembuka ZIP: ZIPFoundation (MIT)", destination: URL(string: "https://github.com/weichsel/ZIPFoundation")!)
                    } header: { Text("Tentang") }
                }
                .listRowBackground(Color.white.opacity(0.07))
            }
            .themedPage()
            .navigationTitle("Lainnya")
        }
    }

    private var themes: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 12) {
                ForEach(AppTheme.allCases) { theme in
                    ThemeSwatch(theme: theme, isSelected: settings.theme == theme) {
                        withAnimation(.easeInOut(duration: 0.35)) { settings.theme = theme }
                    }
                }
            }
            .padding(.vertical, 6)
        }
    }
}

private struct ThemeSwatch: View {
    let theme: AppTheme
    let isSelected: Bool
    let onSelect: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 16, style: .continuous)
        let colors = [theme.primary, theme.tertiary, theme.background]
        Button(action: onSelect) {
            VStack(spacing: 6) {
                shape
                    .fill(LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: 62, height: 62)
                    .overlay { shape.strokeBorder(.white.opacity(isSelected ? 0.95 : 0.2), lineWidth: isSelected ? 2.5 : 1) }
                Text(theme.name).font(.caption2).foregroundStyle(isSelected ? .primary : .secondary)
            }
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}
