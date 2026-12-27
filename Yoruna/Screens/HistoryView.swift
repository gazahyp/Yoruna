import SwiftUI

struct HistoryView: View {
    @Environment(Library.self) private var library

    var body: some View {
        NavigationStack {
            Group {
                if library.history.isEmpty {
                    ScrollView {
                        EmptyNote(icon: "clock", title: "Belum ada riwayat", text: "Komik yang kamu baca muncul di sini.")
                            .padding(.top, 110)
                    }
                } else {
                    List(library.history) { entry in
                        NavigationLink(value: entry.manga) { row(entry) }
                            .listRowBackground(Color.white.opacity(0.07))
                            .swipeActions {
                                Button("Hapus", role: .destructive) { library.forgetHistory(of: entry) }
                            }
                    }
                }
            }
            .themedPage()
            .navigationTitle("Riwayat")
            .navigationDestination(for: Manga.self) { MangaView(manga: $0) }
        }
    }

    private func row(_ entry: LibraryEntry) -> some View {
        HStack(spacing: 14) {
            CoverImage(url: entry.manga.coverURL)
                .frame(width: 50)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                Text(entry.manga.title).font(.subheadline.weight(.semibold)).lineLimit(2)
                Text(entry.lastChapter?.name ?? "").font(.caption).foregroundStyle(.secondary).lineLimit(1)
                if let date = entry.lastRead {
                    Text(date, format: .relative(presentation: .named)).font(.caption2).foregroundStyle(.tertiary)
                }
            }
        }
    }
}
