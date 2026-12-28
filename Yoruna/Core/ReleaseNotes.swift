import Foundation

/// What is new, in words for the reader.
struct ReleaseNotes: Identifiable, Equatable {
    let version: String
    let points: [String]
    var id: String { version }

    /// Newest first. Add a version here with every release.
    static let all = [
        ReleaseNotes(version: "1.4.0", points: [
            "Lebih dari 100 sumber komik baru di Jelajah, dibuat ulang dari ekstensi Android",
            "Situs yang minta pemeriksaan robot atau masuk akun bisa dibuka dari pesan galatnya",
            "Terjemahan lebih akurat dan lebih cepat lewat Google, dan tulisannya pas di dalam gelembung",
            "Pengaturan terjemahan: mesin, bahasa asal, ukuran tulisan, dan halaman yang disiapkan lebih dulu",
            "Filter malam: halaman lebih hangat dari jam 19.00 sampai 06.00",
            "Istirahat mata: pengingat singkat saat membaca terlalu lama",
            "Grafik waktu baca 7 hari terakhir di kartu target harian",
            "Popup musik besar ditata ulang supaya simetris",
            "Penjelasan pembaruan dan pemeriksaan versi baru yang lebih jelas",
            "Lebih mudah dipasang: tambahkan Yoruna ke AltStore, pembaruannya juga lewat sana",
        ]),
        ReleaseNotes(version: "1.3.0", points: [
            "Komik serupa lebih akurat: urut dari suara pembaca di AniList, dan pindah ke atas sinopsis",
            "Sinkron dengan Yoruna Android lewat berkas yang sama",
            "Ikon musik tetap ada saat membaca, walau belum ada lagu yang diputar",
        ]),
        ReleaseNotes(version: "1.2.0", points: [
            "Terjemahan halaman komik langsung di iPhone",
            "Sinkron antar iPhone lewat satu berkas di iCloud Drive",
            "Hemat data, target baca harian, dan komik serupa",
            "Popup musik: ulang lagu, lirik, dan timer tidur",
            "Blokir iklan musik, bisa dimatikan",
        ]),
        ReleaseNotes(version: "1.0.0", points: [
            "Katalog MangaDex: cari, baca, dan unduh bab",
            "Buka berkas CBZ dan ZIP dari iPhone",
            "Gulir otomatis, 12 tema, dan YouTube Music",
        ]),
    ]

    /// The points of a release on GitHub, up to the part about installing it.
    static func points(in body: String) -> [String] {
        var points: [String] = []
        for line in body.components(separatedBy: .newlines) {
            let line = line.trimmingCharacters(in: .whitespaces)
            if line.hasPrefix("- ") || line.hasPrefix("* ") {
                points.append(line.dropFirst(2).replacingOccurrences(of: "**", with: "").replacingOccurrences(of: "`", with: ""))
            } else if !points.isEmpty, !line.isEmpty {
                break
            }
        }
        return points
    }
}