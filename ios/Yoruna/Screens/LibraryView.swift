import SwiftUI
import UniformTypeIdentifiers

struct MangaTile: View {
    let manga: Manga
    var badge: String?

    var body: some View {
        CoverImage(url: manga.coverURL)
            .overlay(alignment: .bottom) {
                Text(manga.title)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.white)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 9)
                    .padding(.top, 26)
                    .padding(.bottom, 9)
                    .background(LinearGradient(colors: [.clear, .black.opacity(0.8)], startPoint: .top, endPoint: .bottom))
            }
            .overlay(alignment: .topLeading) {
                if let badge {
                    Text(badge)
                        .font(.caption2.bold())
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(.ultraThinMaterial, in: Capsule())
                        .padding(7)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            .glassCard(18)
            .contentShape(Rectangle())
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(manga.title)
    }
}

struct MangaGrid: View {
    @Environment(AppSettings.self) private var settings
    let items: [Manga]
    let badge: (Manga) -> String?
    var onReachEnd: () -> Void = {}

    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: settings.columns), spacing: 12) {
            ForEach(items) { manga in
                NavigationLink(value: manga) { MangaTile(manga: manga, badge: badge(manga)) }
                    .buttonStyle(BouncyButtonStyle())
                    .accessibilityIdentifier("komik")
                    .onAppear { if manga.id == items.last?.id { onReachEnd() } }
            }
        }
        .padding(.horizontal, 16)
    }
}

struct LibraryView: View {
    @Environment(Library.self) private var library
    @Environment(AppUpdate.self) private var update
    @Environment(AppSettings.self) private var settings
    @State private var search = ""
    @State private var isImporting = false
    @State private var isBusy = false
    @State private var errorText: String?

    private static let types: [UTType] = [.zip, UTType(filenameExtension: "cbz")].compactMap { $0 }

    private var shown: [Manga] {
        library.saved.map(\.manga).filter { search.isEmpty || $0.title.localizedCaseInsensitiveContains(search) }
    }

    var body: some View {
        @Bindable var settings = settings
        NavigationStack {
            ScrollView {
                if library.saved.isEmpty {
                    EmptyNote(
                        icon: "moon.stars.fill",
                        title: "Koleksimu masih kosong",
                        text: "Cari komik di Jelajah, atau buka berkas CBZ dan ZIP dari iPhone."
                    )
                    .padding(.top, 90)
                } else {
                    MangaGrid(items: shown, badge: { $0.origin == .local ? "Berkas" : nil })
                        .padding(.vertical, 8)
                }
            }
            .themedPage()
            .navigationTitle("Koleksi")
            .searchable(text: $search, prompt: "Cari di koleksi")
            .navigationDestination(for: Manga.self) { MangaView(manga: $0) }
            .toolbar {
                if let release = update.available {
                    ToolbarItem(placement: .topBarLeading) {
                        Link(destination: release.html_url) {
                            Label("Versi \(release.version) tersedia", systemImage: "arrow.down.circle.fill")
                                .symbolRenderingMode(.hierarchical)
                                .font(.title3)
                        }
                        .accessibilityIdentifier("ikon-update")
                    }
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Menu {
                        Picker("Kolom", selection: $settings.columns) {
                            ForEach(2...5, id: \.self) { Text("\($0) kolom").tag($0) }
                        }
                    } label: {
                        Label("Kolom", systemImage: "square.grid.2x2")
                    }
                    Button { isImporting = true } label: { Label("Buka berkas", systemImage: "plus") }
                }
            }
            .overlay {
                if isBusy {
                    ProgressView("Membuka berkas")
                        .padding(24)
                        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 20))
                }
            }
            .fileImporter(isPresented: $isImporting, allowedContentTypes: Self.types, allowsMultipleSelection: true) { result in
                guard case .success(let urls) = result else { return }
                isBusy = true
                Task {
                    do { try await library.importFiles(urls) } catch { errorText = error.localizedDescription }
                    isBusy = false
                }
            }
            .alert("Berkas tidak bisa dibuka", isPresented: .constant(errorText != nil)) {
                Button("Tutup") { errorText = nil }
            } message: {
                Text(errorText ?? "")
            }
        }
    }
}

struct EmptyNote: View {
    @Environment(AppSettings.self) private var settings
    let icon: String
    let title: String
    let text: String

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 34))
                .foregroundStyle(settings.theme.primary)
                .frame(width: 84, height: 84)
                .glassCard(42)
            Text(title).font(.headline)
            Text(text).font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
        }
        .padding(.horizontal, 40)
        .frame(maxWidth: .infinity)
    }
}
