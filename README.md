# Yoruna

Aplikasi baca manga untuk Android dengan tampilan kaca malam, tema bergerak, dan mesin gambar Rust.
*A manga reader for Android with a glass night look, animated themes and a Rust image engine.*

## Unduh

| HP | Unduh |
| --- | --- |
| Hampir semua HP sekarang | [Yoruna-arm64-v8a.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-arm64-v8a.apk) |
| HP lama 32-bit | [Yoruna-armeabi-v7a.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-armeabi-v7a.apk) |
| Emulator dan Chromebook | [Yoruna-x86_64.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-x86_64.apk) |

Butuh Android 8.0 ke atas. Aplikasi memberi tahu sendiri saat ada versi baru, dan bisa mengunduhnya sendiri lewat Wi-Fi.

## Fitur

- 12 tema dengan latar bergerak: Kaca malam, Halloween, Salju, Lautan, Sakura, Aurora, Senja, Galaksi, Hutan, Natal, Lava, Kopi
- Gulir otomatis saat membaca, dengan kecepatan yang bisa diatur
- Penanda halaman
- Jumlah gambar per baris (juga dengan cubit dua jari), bentuk sampul, sudut, dan jarak bisa diatur
- Daftar ekstensi langsung tersedia, bisa ditambah repo lain
- Terjemahan halaman komik di dalam gelembungnya, lewat Google atau sepenuhnya di HP
- Kamus terjemahan untuk nama dan istilah, terjemahkan satu bab sekaligus, dan teks asli saat gelembung ditahan
- Filter malam dengan jam sendiri, pengingat istirahat mata, dan grafik waktu baca 7 hari
- Dadu komik dan rekomendasi menurut bacaan harianmu, lengkap dengan ekstensi yang paling cocok
- Halaman komik dan halaman baca menampilkan bab ke berapa dari berapa bab
- Komik serupa di atas sinopsis, urut dari suara pembaca di AniList
- Teman & berbagi: kartu komik dan profil baca, daftar komik lewat QR atau berkas, dan adu cocok selera
- Potong panel dari halaman dan tutup spoilernya sebelum dibagikan
- Rating dan ulasan sendiri tanpa login, ulasan pembaca dari MangaUpdates dan AniList, dan bacaan teman dari AniList
- Halaman web layar penuh
- Bar baca melayang dengan jam dan baterai
- Tiap komik bisa dirahasiakan
- Target baca harian dengan rekor hari berturut-turut
- Hemat data: halaman lebih kecil, selalu atau hanya saat memakai data seluler
- Sinkron antar HP lewat satu berkas, misalnya di Google Drive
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
- **Sinkron antar HP:** di HP pertama buat berkas sinkron di Pengaturan > Data dan penyimpanan, simpan di Google Drive, lalu buka berkas yang sama di HP kedua. Judul yang dihapus ikut terhapus di HP lain, asal semua memakai Yoruna 1.6.0 ke atas. Pengaturan tidak ikut disinkronkan.
- **Situs rusak karena anti iklan:** matikan lewat tombol perisai di halaman itu.

Masih bermasalah? Tulis di [Issues](https://github.com/gazahyp/Yoruna/issues).

## Membangun sendiri

Butuh JDK 21, Android SDK, dan NDK.

```
./gradlew assembleRelease
```

Pustaka Rust yang sudah jadi ada di `jniLibs`. Sumbernya di folder `rust`.

## Berdasarkan Mihon

Yoruna dibuat dari kode sumber [Mihon](https://github.com/mihonapp/mihon) v0.21.3, penerus Tachiyomi, lalu diubah: nama, tampilan, tema, pembaca, penanda, situs web, DNS, dan bagian Rust. Yoruna bukan proyek resmi Mihon dan tidak berhubungan dengan tim Mihon. Laporkan masalah Yoruna di repositori ini, bukan ke Mihon.

## Layanan dan komponen lain

- Anti iklan: [adblock-rust](https://github.com/brave/adblock-rust) dari Brave (MPL-2.0), dengan daftar [EasyList dan EasyPrivacy](https://easylist.to) (GPL-3.0 atau CC BY-SA 3.0) serta [ABPindo](https://github.com/ABPindo/indonesianadblockrules) (GPL-3.0 atau CC BY-SA 3.0). Daftar [AdGuard Mobile Ads](https://github.com/AdguardTeam/AdguardFilters) (GPL-3.0) diunduh oleh aplikasi.
- Komik serupa, ulasan, dan teman: [AniList](https://anilist.co). Judul komik (atau nomornya di AniList) dikirim ke sana saat halaman komik atau ulasannya dibuka, dan saat dadu atau rekomendasi dipakai. Daftar teman butuh akun AniList, dan nomor akun itu ikut dikirim. Komik yang dirahasiakan tidak dikirim.
- Rating dan ulasan pembaca: [MangaUpdates](https://www.mangaupdates.com). Judul komik dikirim ke sana saat ulasannya dibuka, tanpa akun. Rating dan ulasanmu sendiri tetap di HP dan ikut dalam cadangan. Kalau ulasan diterjemahkan, teksnya dikirim ke layanan terjemahan.
- QR: dibuat dan dibaca di HP dengan [ZXing](https://github.com/zxing/zxing) (Apache-2.0). Kamera hanya dipakai saat memindai.
- Lirik: [LRCLIB](https://lrclib.net). Judul dan penyanyi lagu dikirim ke sana saat lirik dibuka.
- Hemat data: [wsrv.nl](https://wsrv.nl), yang mengambil dan mengecilkan halaman. MangaDex memakai gambar kecil miliknya sendiri.
- Terjemahan: tulisan di halaman dibaca di HP dengan [Google ML Kit](https://developers.google.com/ml-kit), lalu teksnya dikirim ke Google Terjemahan. Gambarnya tidak ikut dikirim. Pilih "Di HP" di pengaturan terjemahan supaya teksnya juga tetap di HP. ML Kit bisa mengirim data pemakaian ke Google.

## Lisensi

Copyright © 2015 Javier Tomás
Copyright © 2024 Mihon Open Source Project
Perubahan untuk Yoruna: Copyright © 2026 gazahyp

Dilisensikan dengan [Apache License 2.0](LICENSE).