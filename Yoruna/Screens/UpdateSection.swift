import SwiftUI

/// Whether there is a newer version, what it brings and what the last ones brought.
struct UpdateSection: View {
    @Environment(AppUpdate.self) private var update
    @Environment(AppSettings.self) private var settings

    var body: some View {
        Section {
            card
            if let release = update.available {
                let points = ReleaseNotes.points(in: release.body ?? "")
                if !points.isEmpty {
                    DisclosureGroup("Isi versi \(release.version)") { NotePoints(points: points) }
                }
                Link(destination: AppUpdate.store) {
                    Label("Perbarui lewat AltStore", systemImage: "arrow.down.circle.fill")
                }
                Link(destination: release.app ?? release.html_url) {
                    Label("Unduh berkas IPA", systemImage: "doc.badge.arrow.up")
                }
            }
            Button { Task { await update.check() } } label: {
                Label("Periksa pembaruan", systemImage: "arrow.clockwise")
            }
            .disabled(update.status == .checking)
            NavigationLink { NotesPage() } label: { Label("Apa yang baru", systemImage: "sparkles") }
        } header: { Text("Pembaruan") }
    }

    private var card: some View {
        HStack(spacing: 14) {
            Group {
                if update.status == .checking { ProgressView() } else { Image(systemName: icon).font(.title2) }
            }
            .foregroundStyle(settings.theme.primary)
            .frame(width: 46, height: 46)
            .background(.white.opacity(0.08), in: Circle())
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.headline)
                Text(details).font(.caption).foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
        .accessibilityElement(children: .combine)
    }

    private var icon: String {
        if update.available != nil { return "arrow.down.circle.fill" }
        return switch update.status {
        case .latest: "checkmark.seal.fill"
        case .failed: "wifi.exclamationmark"
        default: "app.badge"
        }
    }

    private var title: String {
        if update.status == .checking { return "Memeriksa…" }
        if let release = update.available { return "Versi \(release.version) tersedia" }
        return switch update.status {
        case .latest: "Sudah versi terbaru"
        case .failed: "Belum bisa memeriksa"
        default: "Yoruna \(AppUpdate.installedVersion)"
        }
    }

    private var details: String {
        let installed = "Terpasang \(AppUpdate.installedVersion)"
        if update.status == .failed { return "\(installed). Cek koneksimu, lalu coba lagi." }
        guard let time = update.lastCheck else { return installed }
        return "\(installed), diperiksa \(time.formatted(date: .omitted, time: .shortened))"
    }
}

private struct NotePoints: View {
    let points: [String]

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(points, id: \.self) { point in
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text("•").foregroundStyle(.tint)
                    Text(point).font(.subheadline)
                }
            }
        }
        .padding(.vertical, 4)
    }
}

private struct NotesPage: View {
    var body: some View {
        List {
            ForEach(ReleaseNotes.all) { notes in
                Section {
                    NotePoints(points: notes.points)
                } header: {
                    Text(notes.version == AppUpdate.installedVersion ? "Versi \(notes.version) (terpasang)" : "Versi \(notes.version)")
                }
            }
            .listRowBackground(Color.white.opacity(0.07))
        }
        .themedPage()
        .navigationTitle("Apa yang baru")
        .navigationBarTitleDisplayMode(.inline)
    }
}