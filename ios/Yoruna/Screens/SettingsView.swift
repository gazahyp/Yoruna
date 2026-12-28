import SwiftUI

struct SettingsView: View {
    @Environment(AppSettings.self) private var settings
    @Environment(MusicPlayer.self) private var music
    @Environment(AppUpdate.self) private var update

    var body: some View {
        @Bindable var settings = settings
        @Bindable var music = music
        NavigationStack {
            List {
                Group {
                    if update.available != nil { UpdateSection() }

                    Section { ReadingGoalCard() }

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
                        Picker("Hemat data", selection: $settings.dataSaver) {
                            ForEach(DataSaver.allCases) { Text($0.name).tag($0) }
                        }
                        .id(settings.theme)
                    } header: { Text("Membaca") } footer: {
                        Text("Bahasa komik dan hemat data berlaku untuk MangaDex.")
                    }

                    TranslationSection()
                    EyeSection()

                    SyncSection()

                    Section {
                        Button { music.open() } label: { Label("Buka YouTube Music", systemImage: "music.note") }
                        Toggle("Ikon musik mengambang", isOn: $settings.showsMusicBubble)
                        Toggle("Blokir iklan musik", isOn: $music.blocksAds)
                    } header: { Text("Musik") } footer: {
                        Text("Masuk akun lewat halaman musik. Blokir iklan melanggar aturan YouTube, matikan kalau lagu macet.")
                    }

                    Section {
                        Picker("DNS", selection: $settings.dns) {
                            ForEach(DnsChoice.allCases) { Text($0.name).tag($0) }
                        }
                        .id(settings.theme)
                    } header: { Text("Jaringan") } footer: {
                        Text("Ganti kalau komik tidak mau dimuat. Tidak berlaku untuk musik dan halaman situs yang dibuka.")
                    }

                    if update.available == nil { UpdateSection() }

                    Section {
                        LabeledContent("Dibuat oleh", value: "Gaza")
                        Link("Komik dari MangaDex", destination: URL(string: "https://mangadex.org")!)
                        Link(
                            "Sumber dibuat ulang dari Keiyoushi (Apache 2.0)",
                            destination: URL(string: "https://github.com/keiyoushi/extensions-source")!
                        )
                        Link("Pembaca halaman web: cheerio (MIT)", destination: URL(string: "https://github.com/cheeriojs/cheerio")!)
                        Link("Lirik dari LRCLIB", destination: URL(string: "https://lrclib.net")!)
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

private struct TranslationSection: View {
    @Environment(AppSettings.self) private var settings

    var body: some View {
        @Bindable var settings = settings
        Section {
            if PageTranslator.hasPhoneEngine {
                Picker("Penerjemah", selection: $settings.translateEngine) {
                    ForEach(TranslateEngine.allCases) { Text($0.name).tag($0) }
                }
                .id(settings.theme)
            }
            Picker("Terjemahkan halaman ke", selection: $settings.translateTo) {
                ForEach(contentLanguages, id: \.0) { Text($0.1).tag($0.0) }
            }
            .id(settings.theme)
            Picker("Bahasa asal komik", selection: $settings.translateFrom) {
                Text("Otomatis").tag("")
                ForEach(contentLanguages, id: \.0) { Text($0.1).tag($0.0) }
            }
            .id(settings.theme)
            Picker("Ukuran tulisan", selection: $settings.translateTextSize) {
                ForEach(TranslateTextSize.allCases) { Text($0.name).tag($0) }
            }
            .id(settings.theme)
            Stepper("Siapkan \(settings.translateAhead) halaman berikutnya", value: $settings.translateAhead, in: 0...3)
        } header: { Text("Terjemahan") } footer: {
            Text(PageTranslator.hasPhoneEngine
                ? "Google lebih cepat dan akurat, tapi menerima teks halaman. Di iPhone jalan tanpa internet dan tidak ada yang dikirim."
                : "Teks halaman dikirim ke Google untuk diterjemahkan. Gambarnya tetap di iPhone.")
        }
    }
}

private struct EyeSection: View {
    @Environment(AppSettings.self) private var settings

    var body: some View {
        @Bindable var settings = settings
        Section {
            Picker("Filter malam", selection: $settings.nightFilter) {
                ForEach(NightFilter.allCases) { Text($0.name).tag($0) }
            }
            .id(settings.theme)
            Picker("Istirahat mata", selection: $settings.eyeBreakMinutes) {
                ForEach(EyeBreak.choices, id: \.self) { Text($0 == 0 ? "Mati" : "Tiap \($0) menit").tag($0) }
            }
            .id(settings.theme)
        } header: { Text("Kenyamanan mata") } footer: {
            Text("Filter malam membuat halaman lebih hangat dari jam 19.00 sampai 06.00.")
        }
    }
}

/// One file that several phones share, such as in iCloud Drive.
private struct SyncSection: View {
    @Environment(LibrarySync.self) private var sync
    @Environment(Library.self) private var library
    @State private var isCreating = false
    @State private var isPicking = false

    var body: some View {
        Section {
            if sync.isOn {
                Button { Task { await sync.run() } } label: {
                    LabeledContent {
                        if sync.isRunning { ProgressView() }
                    } label: {
                        Label("Sinkronkan sekarang", systemImage: "arrow.triangle.2.circlepath")
                    }
                }
                .disabled(sync.isRunning)
                Button("Hentikan sinkron", role: .destructive) { sync.stop() }
            } else {
                Button { isCreating = true } label: { Label("Buat berkas sinkron", systemImage: "doc.badge.plus") }
                    .fileExporter(
                        isPresented: $isCreating, document: SyncFile(entries: library.shared), contentType: .json,
                        defaultFilename: "Yoruna-sinkron"
                    ) { use($0) }
                Button { isPicking = true } label: { Label("Pakai berkas yang ada", systemImage: "folder") }
                    .fileImporter(isPresented: $isPicking, allowedContentTypes: [.json]) { use($0) }
            }
        } header: { Text("Sinkron antar HP") } footer: { Text(status) }
    }

    private var status: String {
        if sync.hasFailed { return "Sinkron gagal. Cek berkasnya, lalu coba lagi." }
        guard sync.isOn else { return "Simpan berkasnya di iCloud Drive, lalu pilih berkas yang sama di iPhone lain. Untuk Android, simpan di Google Drive." }
        guard let time = sync.lastTime else { return "Belum pernah sinkron." }
        return "Terakhir \(time.formatted(date: .abbreviated, time: .shortened)). Otomatis saat aplikasi dibuka dan ditutup."
    }

    private func use(_ result: Result<URL, Error>) {
        guard case .success(let url) = result else { return }
        Task { await sync.use(url) }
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
