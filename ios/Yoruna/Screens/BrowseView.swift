import SwiftUI

let contentLanguages = [("id", "Indonesia"), ("en", "Inggris"), ("ja", "Jepang"), ("ko", "Korea"), ("zh", "Mandarin"), ("es", "Spanyol")]

struct BrowseView: View {
    @Environment(AppSettings.self) private var settings
    @State private var text = ""
    @State private var order = MangaOrder.popular
    @State private var items: [Manga] = []
    @State private var hasMore = true
    @State private var isLoading = false
    @State private var problem: Error?
    /// The next page of a site.
    @State private var page = 1
    @State private var attempt = 0
    /// Counts the searches, so that a late answer of an older one is dropped.
    @State private var round = 0

    private struct Request: Equatable {
        let source: String
        let text: String
        let order: MangaOrder
        let language: String
        let dns: DnsChoice
        let attempt: Int
    }

    /// Nil for MangaDex.
    private var site: WebSite? { WebSites.shared.site(settings.source) }

    private var orders: [MangaOrder] {
        guard let site else { return Array(MangaOrder.allCases) }
        return site.hasLatest ? [.popular, .latest] : [.popular]
    }

    private var request: Request {
        Request(source: site?.id ?? "", text: text, order: order, language: settings.language, dns: settings.dns, attempt: attempt)
    }

    var body: some View {
        @Bindable var settings = settings
        NavigationStack {
            ScrollView {
                SourceButton(site: site).padding(.horizontal, 16).padding(.top, 8)
                if orders.count > 1 {
                    Picker("Urutan", selection: $order) {
                        ForEach(orders) { Text($0.name).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .disabled(!text.isEmpty)
                }

                MangaGrid(
                    items: items,
                    badge: { $0.status == "Tamat" ? "Tamat" : nil },
                    onReachEnd: { Task { await loadMore() } }
                )
                note
                Text("Komik dari \(site?.name ?? "MangaDex")").font(.caption2).foregroundStyle(.tertiary).padding(.vertical, 16)
            }
            .themedPage()
            .navigationTitle("Jelajah")
            .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "Cari judul")
            .navigationDestination(for: Manga.self) { MangaView(manga: $0) }
            .toolbar {
                // The other sites have one language each
                if site == nil {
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
            }
            .onChange(of: settings.source) { order = .popular }
            .task(id: request) {
                if !items.isEmpty || !text.isEmpty { try? await Task.sleep(for: .milliseconds(400)) }
                guard !Task.isCancelled else { return }
                round += 1
                items = []
                page = 1
                hasMore = true
                isLoading = false
                await loadMore()
            }
        }
    }

    @ViewBuilder private var note: some View {
        if let problem {
            VStack(spacing: 14) {
                EmptyNote(icon: "wifi.exclamationmark", title: "Belum bisa dimuat", text: problem.localizedDescription)
                ErrorButtons(
                    error: problem,
                    page: { [site] in site.flatMap { URL(string: $0.url) } },
                    onRetry: { attempt += 1 }
                )
                Text("Kalau terus gagal, ganti DNS di tab Lainnya.").font(.footnote).foregroundStyle(.secondary)
            }
            .padding(.top, items.isEmpty ? 70 : 20)
        } else if isLoading {
            ProgressView().padding(40)
        } else if items.isEmpty {
            EmptyNote(icon: "magnifyingglass", title: "Tidak ketemu", text: site == nil ? "Coba judul lain atau ganti bahasa komiknya." : "Coba judul lain atau ganti sumbernya.")
                .padding(.top, 70)
        }
    }

    private func loadMore() async {
        guard hasMore, !isLoading else { return }
        isLoading = true
        problem = nil
        let current = round
        do {
            let found: [Manga]
            let isMore: Bool
            if let site {
                let list = try await WebSites.shared.list(site, order: order, text: text, page: page)
                found = list.mangas
                isMore = list.hasMore
            } else {
                found = try await MangaDex.shared.search(
                    text, order: order, language: settings.language, offset: items.count
                )
                isMore = found.count == MangaDex.pageSize
            }
            guard current == round else { return }
            var known = Set(items.map(\.id))
            let new = found.filter { known.insert($0.id).inserted }
            items += new
            page += 1
            // Some sites show their last page again and again
            hasMore = isMore && (site == nil || !new.isEmpty)
        } catch {
            guard current == round, !Task.isCancelled else { return }
            problem = error
        }
        isLoading = false
    }
}
