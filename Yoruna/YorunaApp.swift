import SwiftUI

@main
struct YorunaApp: App {
    @State private var library: Library
    @State private var sync: LibrarySync
    @State private var goal = ReadingGoal()
    @State private var settings = AppSettings()
    @State private var music = MusicPlayer()
    @State private var update = AppUpdate()

    init() {
        let library = Library()
        _library = State(initialValue: library)
        _sync = State(initialValue: LibrarySync(library: library))
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(library)
                .environment(sync)
                .environment(goal)
                .environment(settings)
                .environment(music)
                .environment(update)
                .task { await update.check() }
                .task { await WebSites.shared.refresh() }
                .tint(settings.theme.primary)
                .preferredColorScheme(.dark)
        }
    }
}

struct RootView: View {
    @Environment(Library.self) private var library
    @Environment(LibrarySync.self) private var sync
    @Environment(\.scenePhase) private var scenePhase
    @State private var importError: String?

    var body: some View {
        TabView {
            LibraryView().tabItem { Label("Koleksi", systemImage: "books.vertical.fill") }
            BrowseView().tabItem { Label("Jelajah", systemImage: "safari.fill") }
            HistoryView().tabItem { Label("Riwayat", systemImage: "clock.fill") }
            SettingsView().tabItem { Label("Lainnya", systemImage: "ellipsis.circle.fill") }
        }
        .overlay { MusicOverlay() }
        .onChange(of: scenePhase, initial: true) { _, phase in
            switch phase {
            case .active: Task { await sync.runWhenOld() }
            case .background: Task { await sync.run() }
            default: break
            }
        }
        .onOpenURL { url in
            Task {
                do { try await library.importFiles([url]) } catch { importError = error.localizedDescription }
            }
        }
        .alert("Berkas tidak bisa dibuka", isPresented: .constant(importError != nil)) {
            Button("Tutup") { importError = nil }
        } message: {
            Text(importError ?? "")
        }
    }
}
