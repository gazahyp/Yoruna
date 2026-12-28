import SwiftUI

/// Shows which site the comics come from, and opens the list of all sites.
struct SourceButton: View {
    @Environment(AppSettings.self) private var settings
    let site: WebSite?
    @State private var isPicking = false

    var body: some View {
        Button { isPicking = true } label: {
            HStack(spacing: 12) {
                Image(systemName: site == nil ? "books.vertical.fill" : "globe")
                    .foregroundStyle(settings.theme.primary)
                    .frame(width: 36, height: 36)
                    .background(.white.opacity(0.08), in: Circle())
                VStack(alignment: .leading, spacing: 2) {
                    Text(site?.name ?? "MangaDex").font(.subheadline.weight(.semibold)).lineLimit(1)
                    Text(site.map { "\(WebSite.languageName($0.lang)) · \($0.host)" } ?? "Banyak bahasa · mangadex.org")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                Text("Ganti").font(.caption.bold()).foregroundStyle(settings.theme.primary)
                Image(systemName: "chevron.up.chevron.down").font(.caption2).foregroundStyle(settings.theme.primary)
            }
            .padding(12)
            .contentShape(Rectangle())
            .glassCard(20)
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityIdentifier("sumber")
        .sheet(isPresented: $isPicking) { SourcePicker() }
    }
}

struct SourcePicker: View {
    @Environment(AppSettings.self) private var settings
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""

    private var sites: [WebSite] {
        WebSites.shared.all.filter {
            text.isEmpty || $0.name.localizedCaseInsensitiveContains(text) || $0.host.localizedCaseInsensitiveContains(text)
        }
    }

    /// Indonesian and the language of the reader first, then the ones with the most sites.
    private var languages: [String] {
        let counts = Dictionary(grouping: sites, by: \.lang).mapValues(\.count)
        func rank(_ code: String) -> Int {
            if code == settings.language { return -2000 }
            return code == "id" ? -1000 : -(counts[code] ?? 0)
        }
        return counts.keys.sorted { (rank($0), $0) < (rank($1), $1) }
    }

    var body: some View {
        NavigationStack {
            List {
                Group {
                    if text.isEmpty {
                        Section {
                            row(id: "", name: "MangaDex", details: "Banyak bahasa · mangadex.org", isMixed: false)
                            ForEach(settings.recentSources.compactMap { WebSites.shared.site($0) }) { row($0) }
                        } header: { Text("Terakhir dipakai") }
                    }
                    ForEach(languages, id: \.self) { language in
                        Section {
                            ForEach(sites.filter { $0.lang == language }) { row($0) }
                        } header: { Text(WebSite.languageName(language)) }
                    }
                    if sites.isEmpty {
                        Text("Tidak ada sumber dengan nama itu.").foregroundStyle(.secondary)
                    }
                    Section {} footer: {
                        Text("Situs ini bukan milik Yoruna dan bisa pindah atau tutup kapan saja. Tanda 18+ berarti ada komik dewasa di antaranya.")
                    }
                }
                .listRowBackground(Color.white.opacity(0.07))
            }
            .themedPage()
            .navigationTitle("Pilih sumber")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "Cari sumber")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Tutup") { dismiss() } }
            }
        }
    }

    private func row(_ site: WebSite) -> some View {
        row(id: site.id, name: site.name, details: site.host, isMixed: site.mixed == true)
    }

    private func row(id: String, name: String, details: String, isMixed: Bool) -> some View {
        Button {
            settings.open(source: id)
            dismiss()
        } label: {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(name).font(.subheadline.weight(.semibold)).foregroundStyle(.white)
                    Text(details).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                Spacer(minLength: 0)
                if isMixed {
                    Text("18+")
                        .font(.caption2.bold())
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(.white.opacity(0.1), in: Capsule())
                        .accessibilityLabel("Ada komik dewasa")
                }
                if settings.source == id {
                    Image(systemName: "checkmark").font(.footnote.bold()).foregroundStyle(settings.theme.primary)
                }
            }
            .contentShape(Rectangle())
        }
    }
}
