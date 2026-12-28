import SwiftUI

struct ReaderTarget: Identifiable {
    let chapter: Chapter
    var id: String { chapter.id }
}

struct MangaView: View {
    @Environment(Library.self) private var library
    @Environment(AppSettings.self) private var settings
    @Environment(\.dismiss) private var dismiss
    private let opened: Manga
    /// What the site says about it, which is more than its list does.
    @State private var details: Manga?

    @State private var chapters: [Chapter] = []
    @State private var isLoading = true
    @State private var problem: Error?
    @State private var page: URL?
    @State private var isSummaryOpen = false
    @State private var target: ReaderTarget?
    @State private var asksDelete = false
    @State private var attempt = 0
    /// Another language that the reader picked for this comic.
    @State private var pickedLanguage: String?
    @State private var otherLanguages: [String] = []
    /// Nil while they load.
    @State private var similar: [Manga]?

    init(manga: Manga) { opened = manga }

    private var manga: Manga { details ?? opened }
    private var site: WebSite? { WebSites.shared.site(of: opened) }

    private var language: String { pickedLanguage ?? settings.language }

    private var emptyText: String {
        if let site { return "\(site.name) belum membagikan bab komik ini." }
        return otherLanguages.isEmpty ? "Komik ini tidak dibagikan di MangaDex." : "Tersedia dalam bahasa lain:"
    }

    private var entry: LibraryEntry? { library.entries[manga.id] }

    /// The chapter to go on with: the one that was open, or the first unread one.
    private var next: Chapter? {
        if let last = entry?.lastChapter, !library.isRead(last, of: manga), chapters.contains(where: { $0.id == last.id }) {
            return last
        }
        return chapters.last { !library.isRead($0, of: manga) } ?? chapters.last
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                header
                if manga.origin == .mangaDex { similarRow }
                if !manga.summary.isEmpty { summary }
                chapterList
            }
            .padding(16)
        }
        .themedPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if manga.origin == .local {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(role: .destructive) { asksDelete = true } label: { Label("Hapus", systemImage: "trash") }
                }
            } else if let url = page {
                ToolbarItem(placement: .topBarTrailing) { ShareLink(item: url) }
            }
        }
        .confirmationDialog(
            "Hapus komik ini beserta berkasnya dari Yoruna?",
            isPresented: $asksDelete,
            titleVisibility: .visible
        ) {
            Button("Hapus", role: .destructive) {
                library.deleteLocal(manga)
                dismiss()
            }
        }
        .task(id: "\(language)\(attempt)") { await load() }
        .task {
            page = manga.origin == .web
                ? await WebSites.shared.page(of: manga) : URL(string: "https://mangadex.org/title/\(manga.id)")
        }
        .task { await loadSimilar() }
        .fullScreenCover(item: $target) { target in
            ReaderView(manga: manga, chapters: chapters.reversed(), chapter: target.chapter)
        }
    }

    private var summary: some View {
        Text(manga.summary)
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .lineLimit(isSummaryOpen ? nil : 4)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
            .glassCard()
            .onTapGesture { withAnimation(.spring) { isSummaryOpen.toggle() } }
    }

    private var header: some View {
        HStack(alignment: .top, spacing: 16) {
            CoverImage(url: manga.coverURL)
                .frame(width: 124)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .glassCard(18)
            VStack(alignment: .leading, spacing: 8) {
                Text(manga.title).font(.title3.bold()).lineLimit(4)
                if !manga.author.isEmpty {
                    Text(manga.author).font(.subheadline).foregroundStyle(.secondary)
                }
                Text(([manga.status] + manga.tags.prefix(3)).filter { !$0.isEmpty }.joined(separator: ", "))
                    .font(.caption)
                    .foregroundStyle(settings.theme.secondary)
                if let site {
                    Label(site.name, systemImage: "globe").font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                HStack {
                    if let next {
                        Button {
                            target = ReaderTarget(chapter: next)
                        } label: {
                            Label(entry?.lastRead == nil ? "Baca" : "Lanjut", systemImage: "play.fill")
                                .foregroundStyle(settings.theme.background)
                        }
                        .buttonStyle(.borderedProminent)
                    }
                    if manga.origin != .local {
                        Button {
                            withAnimation(.bouncy) { library.toggleSaved(manga) }
                        } label: {
                            Image(systemName: library.isSaved(manga) ? "heart.fill" : "heart")
                        }
                        .buttonStyle(.bordered)
                        .accessibilityLabel(library.isSaved(manga) ? "Hapus dari koleksi" : "Simpan ke koleksi")
                    }
                }
                .buttonBorderShape(.capsule)
                .padding(.top, 4)
            }
        }
    }

    @ViewBuilder private var chapterList: some View {
        if isLoading {
            ProgressView().frame(maxWidth: .infinity).padding(30)
        } else if let problem {
            VStack(spacing: 14) {
                EmptyNote(icon: "wifi.exclamationmark", title: "Bab belum bisa dimuat", text: problem.localizedDescription)
                ErrorButtons(error: problem, page: { await WebSites.shared.page(of: manga) }, onRetry: { attempt += 1 })
            }
        } else if chapters.isEmpty {
            VStack(spacing: 14) {
                EmptyNote(
                    icon: "book.closed",
                    title: "Belum ada bab",
                    text: emptyText
                )
                HStack {
                    ForEach(contentLanguages.filter { otherLanguages.contains($0.0) }, id: \.0) { code, name in
                        Button(name) { pickedLanguage = code }.buttonStyle(.bordered).buttonBorderShape(.capsule)
                    }
                }
            }
        } else {
            Text("\(chapters.count) bab").font(.headline)
            LazyVStack(spacing: 8) {
                ForEach(chapters) { chapter in
                    ChapterRow(manga: manga, chapter: chapter) { target = ReaderTarget(chapter: chapter) }
                }
            }
        }
    }

    /// Keeps its place while it loads, so the chapters do not jump away under a finger.
    @ViewBuilder private var similarRow: some View {
        if similar?.isEmpty != true {
            VStack(alignment: .leading, spacing: 10) {
                Text("Komik serupa").font(.headline)
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .top, spacing: 12) {
                        if let similar {
                            ForEach(similar) { other in
                                NavigationLink(value: other) {
                                    VStack(alignment: .leading, spacing: 6) {
                                        CoverImage(url: other.coverURL)
                                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                                        Text(other.title)
                                            .font(.caption.weight(.semibold))
                                            .lineLimit(2)
                                            .multilineTextAlignment(.leading)
                                    }
                                    .frame(width: 100)
                                }
                                .buttonStyle(.plain)
                            }
                        } else {
                            ForEach(0..<4, id: \.self) { _ in
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .fill(.quaternary)
                                    .frame(width: 100, height: 150)
                            }
                        }
                    }
                }
                .frame(height: 190)
                .scrollClipDisabled()
            }
            .accessibilityIdentifier("komik-serupa")
        }
    }

    private func loadSimilar() async {
        guard manga.origin == .mangaDex, similar == nil else { return }
        do {
            similar = try await MangaDex.shared.similar(to: manga, language: settings.language)
        } catch {
            // An extra: the comic itself works without it
            if !Task.isCancelled { similar = [] }
        }
    }

    private func load() async {
        if manga.origin == .local {
            chapters = (entry?.localChapters ?? []).reversed()
            isLoading = false
            return
        }
        isLoading = true
        problem = nil
        do {
            if manga.origin == .web {
                let found = try await WebSites.shared.open(opened)
                details = found.manga
                chapters = found.chapters
                isLoading = false
                return
            }
            // Goes on in the language of the last chapter that was read
            if pickedLanguage == nil, let last = entry?.lastChapter?.language, !last.isEmpty, last != settings.language {
                pickedLanguage = last
                return
            }
            chapters = try await MangaDex.shared.chapters(of: manga.id, language: language)
            if chapters.isEmpty {
                otherLanguages = try await MangaDex.shared.languages(of: manga.id, among: contentLanguages.map(\.0))
            }
        } catch {
            if Task.isCancelled { return }
            problem = error
        }
        isLoading = false
    }
}

private struct ChapterRow: View {
    @Environment(Library.self) private var library
    let manga: Manga
    let chapter: Chapter
    let onOpen: () -> Void

    var body: some View {
        let isRead = library.isRead(chapter, of: manga)
        let page = library.page(of: chapter, in: manga)
        HStack {
            Button(action: onOpen) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(chapter.name).font(.subheadline.weight(.semibold)).lineLimit(1)
                    Text(details(page: page)).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if manga.origin != .local { downloadButton }
        }
        .opacity(isRead ? 0.5 : 1)
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .glassCard(18)
        .contextMenu {
            Button(
                isRead ? "Tandai belum dibaca" : "Tandai sudah dibaca",
                systemImage: isRead ? "circle" : "checkmark.circle"
            ) {
                library.setRead(!isRead, chapter, of: manga)
            }
        }
    }

    private func details(page: Int) -> String {
        var parts: [String] = []
        if page > 0 { parts.append("Halaman \(page + 1)") }
        if let date = chapter.date { parts.append(date.formatted(date: .abbreviated, time: .omitted)) }
        if !chapter.group.isEmpty { parts.append(chapter.group) }
        return parts.joined(separator: " · ")
    }

    @ViewBuilder private var downloadButton: some View {
        if let share = library.downloading[chapter.id] {
            ProgressView(value: share).progressViewStyle(.circular).frame(width: 32)
        } else if library.downloaded.contains(chapter.id) {
            Menu {
                Button("Hapus unduhan", systemImage: "trash", role: .destructive) { library.deleteDownload(chapter) }
            } label: {
                Image(systemName: "checkmark.circle.fill").frame(width: 32, height: 32)
            }
            .accessibilityLabel("Sudah diunduh")
        } else {
            Button { library.download(chapter, of: manga) } label: {
                Image(systemName: "arrow.down.circle").frame(width: 32, height: 32)
            }
            .accessibilityLabel("Unduh")
        }
    }
}
