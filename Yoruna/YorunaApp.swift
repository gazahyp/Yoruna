import SwiftUI

@main
struct YorunaApp: App {
    @State private var library = Library()
    @State private var settings = AppSettings()
    @State private var music = MusicPlayer()
    @State private var update = AppUpdate()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(library)
                .environment(settings)
                .environment(music)
                .environment(update)
                .task { await update.check() }
                .tint(settings.theme.primary)
                .preferredColorScheme(.dark)
        }
    }
}

struct RootView: View {
    @Environment(Library.self) private var library
    @Environment(MusicPlayer.self) private var music
    @State private var importError: String?

    var body: some View {
        TabView {
            LibraryView().tabItem { Label("Koleksi", systemImage: "books.vertical.fill") }
            BrowseView().tabItem { Label("Jelajah", systemImage: "safari.fill") }
            HistoryView().tabItem { Label("Riwayat", systemImage: "clock.fill") }
            SettingsView().tabItem { Label("Lainnya", systemImage: "ellipsis.circle.fill") }
        }
        .overlay { MusicOverlay() }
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
