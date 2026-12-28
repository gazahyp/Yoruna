# Yoruna

Aplikasi baca manga untuk Android dan iPhone dengan tampilan kaca malam dan tema bergerak.
*A manga reader for Android and iPhone with a glass night look and animated themes.*

## Unduh

Paling mudah: buka **[gazahyp.github.io/Yoruna](https://gazahyp.github.io/Yoruna/)** dari HP-mu.

| HP | Unduh | Butuh |
| --- | --- | --- |
| Android (hampir semua) | [Yoruna-arm64-v8a.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-arm64-v8a.apk) | Android 8.0 ke atas |
| Android lama 32-bit | [Yoruna-armeabi-v7a.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-armeabi-v7a.apk) | Android 8.0 ke atas |
| Emulator dan Chromebook | [Yoruna-x86_64.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-x86_64.apk) | Android 8.0 ke atas |
| iPhone dan iPad | [Tambahkan ke AltStore](https://altstore.io/source/gazahyp.github.io/Yoruna/apps.json) | iOS 17 ke atas dan [AltStore](https://altstore.io) |

**Android:** buka berkasnya, lalu pasang. Aplikasi memberi tahu sendiri saat ada versi baru, dan bisa mengunduhnya sendiri lewat Wi-Fi.

**iPhone:** Apple hanya mengizinkan aplikasi di luar App Store dipasang lewat alat seperti AltStore, dengan Apple ID milikmu sendiri. AltStore perlu dipasang sekali lewat komputer. Setelah itu Yoruna dan pembaruannya dipasang langsung dari iPhone. Dengan Apple ID gratis, izinnya diperpanjang tiap 7 hari di AltStore. Lebih suka berkasnya? Ambil `Yoruna.ipa` di [Releases](https://github.com/gazahyp/Yoruna/releases).

## Fitur

Daftar ini untuk Android. Yang ada di iPhone dijelaskan di [ios/README.md](ios/README.md).

- 12 tema dengan latar bergerak: Kaca malam, Halloween, Salju, Lautan, Sakura, Aurora, Senja, Galaksi, Hutan, Natal, Lava, Kopi
- Gulir otomatis saat membaca, dengan kecepatan yang bisa diatur
- Penanda halaman
- Jumlah gambar per baris (juga dengan cubit dua jari), bentuk sampul, sudut, dan jarak bisa diatur
- Daftar ekstensi langsung tersedia, bisa ditambah repo lain
- Terjemahan halaman komik di dalam gelembungnya, lewat Google atau sepenuhnya di HP
- Filter malam, pengingat istirahat mata, dan grafik waktu baca 7 hari
- Komik serupa di atas sinopsis, urut dari suara pembaca di AniList
- Target baca harian
- Hemat data: halaman lebih kecil, selalu atau hanya saat memakai data seluler
- Sinkron antar HP lewat satu berkas, misalnya di Google Drive, juga dengan Yoruna di iPhone
- Anti iklan di halaman web dan YouTube Music
- YouTube Music di dalam aplikasi: lirik, ulang lagu, volume, dan timer tidur di satu ikon yang bisa digeser
- Tambah alamat situs web sendiri
- Pilihan DNS, tes kecepatan DNS, dan server DNS sendiri


Aplikasi ini tidak menyimpan komik. Daftar ekstensinya dibuat pihak lain dan bisa dihapus di Pengaturan. Pemakaiannya tanggung jawab pengguna.

## Bantuan

- **Menambah ekstensi:** buka Jelajahi > Ekstensi, lalu pasang yang diinginkan. Repo lain bisa ditambah di Pengaturan > Jelajahi > Repo ekstensi.
- **Menambah situs web:** buka Jelajahi, lalu tambahkan alamat situsnya.
- **Situs tidak terbuka atau minta verifikasi:** buka situs itu lewat ikon web di aplikasi, selesaikan verifikasinya, lalu muat ulang. Coba juga ganti DNS di Pengaturan > Lanjutan.
- **Komik dari file sendiri:** simpan tiap judul sebagai folder di dalam folder `local` pada lokasi penyimpanan aplikasi. Isi folder judul dengan folder bab, CBZ, ZIP, atau EPUB.
- **Pindah sumber:** buka Jelajahi > Migrasi, pilih sumber lama, lalu pilih judul yang mau dipindah.
- **Pelacakan:** masuk ke layanan di Pengaturan > Sinkronisasi, lalu tambahkan pelacak dari halaman judul.
- **Pembaruan banyak sekaligus:** memperbarui atau mengunduh sangat banyak judul bisa membebani sumber dan membuat akses Anda dibatasi.
- **Pindah HP:** buat cadangan di Pengaturan > Data dan penyimpanan, lalu pulihkan di HP baru.
- **Sinkron antar HP:** di HP pertama buat berkas sinkron di Pengaturan > Data dan penyimpanan, simpan di Google Drive, lalu buka berkas yang sama di HP kedua. Pengaturan dan judul yang dihapus tidak ikut disinkronkan.
- **Sinkron dengan iPhone:** buat berkasnya di Yoruna iPhone 1.3.0 ke atas, simpan di Google Drive, lalu buka berkas itu di HP Android. Hanya komik dari MangaDex, jadi ekstensi MangaDex harus terpasang.
- **Situs rusak karena anti iklan:** matikan lewat tombol perisai di halaman itu.

Masih bermasalah? Tulis di [Issues](https://github.com/gazahyp/Yoruna/issues).

## Membangun sendiri

Butuh JDK 21, Android SDK, dan NDK.

```
./gradlew assembleRelease
```

Pustaka Rust yang sudah jadi ada di `jniLibs`. Sumbernya di folder `rust`.

Versi iPhone ada di folder `ios`. GitHub Actions membangunnya setiap kali folder itu berubah.

## Berdasarkan Mihon

Yoruna dibuat dari kode sumber [Mihon](https://github.com/mihonapp/mihon) v0.21.3, penerus Tachiyomi, lalu diubah: nama, tampilan, tema, pembaca, penanda, situs web, DNS, dan bagian Rust. Yoruna bukan proyek resmi Mihon dan tidak berhubungan dengan tim Mihon. Laporkan masalah Yoruna di repositori ini, bukan ke Mihon.

## Layanan dan komponen lain

- Anti iklan: [adblock-rust](https://github.com/brave/adblock-rust) dari Brave (MPL-2.0), dengan daftar [EasyList dan EasyPrivacy](https://easylist.to) (GPL-3.0 atau CC BY-SA 3.0) serta [ABPindo](https://github.com/ABPindo/indonesianadblockrules) (GPL-3.0 atau CC BY-SA 3.0). Daftar [AdGuard Mobile Ads](https://github.com/AdguardTeam/AdguardFilters) (GPL-3.0) diunduh oleh aplikasi.
- Komik serupa: [AniList](https://anilist.co). Judul komik (atau nomornya di AniList) dikirim ke sana saat halaman komik dibuka.
- Lirik: [LRCLIB](https://lrclib.net). Judul dan penyanyi lagu dikirim ke sana saat lirik dibuka.
- Hemat data: [wsrv.nl](https://wsrv.nl), yang mengambil dan mengecilkan halaman. MangaDex memakai gambar kecil miliknya sendiri.
- Terjemahan: tulisan di halaman dibaca di HP dengan [Google ML Kit](https://developers.google.com/ml-kit), lalu teksnya dikirim ke Google Terjemahan. Gambarnya tidak ikut dikirim. Pilih "Di HP" di pengaturan terjemahan supaya teksnya juga tetap di HP. ML Kit bisa mengirim data pemakaian ke Google.

## Lisensi

Copyright © 2015 Javier Tomás
Copyright © 2024 Mihon Open Source Project
Perubahan untuk Yoruna: Copyright © 2026 gazahyp

Dilisensikan dengan [Apache License 2.0](LICENSE).