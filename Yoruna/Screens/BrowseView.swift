import SwiftUI

let contentLanguages = [("id", "Indonesia"), ("en", "Inggris"), ("ja", "Jepang"), ("ko", "Korea"), ("zh", "Mandarin"), ("es", "Spanyol")]

struct BrowseView: View {
    @Environment(AppSettings.self) private var settings
    @State private var text = ""
    @State private var order = MangaOrder.popular
    @State private var items: [Manga] = []
    @State private var hasMore = true
    @State private var isLoading = false
    @State private var errorText: String?
    @State private var attempt = 0
    /// Counts the searches, so that a late answer of an older one is dropped.
    @State private var round = 0

    private struct Request: Equatable {
        let text: String
        let order: MangaOrder
        let language: String
        let dns: DnsChoice
        let attempt: Int
    }

    private var request: Request {
        Request(text: text, order: order, language: settings.language, dns: settings.dns, attempt: attempt)
    }

    var body: some View {
        @Bindable var settings = settings
        NavigationStack {
            ScrollView {
                Picker("Urutan", selection: $order) {
                    ForEach(MangaOrder.allCases) { Text($0.name).tag($0) }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .disabled(!text.isEmpty)

                MangaGrid(
                    items: items,
                    badge: { $0.status == "Tamat" ? "Tamat" : nil },
                    onReachEnd: { Task { await loadMore() } }
                )
                note
                Text("Komik dari MangaDex").font(.caption2).foregroundStyle(.tertiary).padding(.vertical, 16)
            }
            .themedPage()
            .navigationTitle("Jelajah")
            .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "Cari judul")
            .navigationDestination(for: Manga.self) { MangaView(manga: $0) }
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Picker("Bahasa komik", selection: $settings.language) {
                            ForEach(contentLanguages, id: \.0) { Text($0.1).tag($0.0) }
                        }
                    } label: {
                        Label("Bahasa komik", systemImage: "character.bubble")
                    }
                }
            }
            .task(id: request) {
                if !items.isEmpty || !text.isEmpty { try? await Task.sleep(for: .milliseconds(400)) }
                guard !Task.isCancelled else { return }
                round += 1
                items = []
                hasMore = true
                isLoading = false
                await loadMore()
            }
        }
    }

    @ViewBuilder private var note: some View {
        if let errorText {
            VStack(spacing: 14) {
                EmptyNote(icon: "wifi.exclamationmark", title: "Belum bisa dimuat", text: errorText)
                Button("Coba lagi") { attempt += 1 }.buttonStyle(.borderedProminent)
                Text("Kalau terus gagal, ganti DNS di tab Lainnya.").font(.footnote).foregroundStyle(.secondary)
            }
            .padding(.top, items.isEmpty ? 70 : 20)
        } else if isLoading {
            ProgressView().padding(40)
        } else if items.isEmpty {
            EmptyNote(icon: "magnifyingglass", title: "Tidak ketemu", text: "Coba judul lain atau ganti bahasa komiknya.")
                .padding(.top, 70)
        }
    }

    private func loadMore() async {
        guard hasMore, !isLoading else { return }
        isLoading = true
        errorText = nil
        let current = round
        do {
            let page = try await MangaDex.shared.search(text, order: order, language: settings.language, offset: items.count)
            guard current == round else { return }
            let known = Set(items.map(\.id))
            items += page.filter { !known.contains($0.id) }
            hasMore = page.count == MangaDex.pageSize
        } catch {
            guard current == round, !Task.isCancelled else { return }
            errorText = error.localizedDescription
        }
        isLoading = false
    }
}
