# Yoruna untuk iPhone

Pembaca komik untuk iPhone dan iPad (iOS 17 ke atas): katalog MangaDex dan lebih dari 100 situs lain, komik serupa menurut suara pembaca di [AniList](https://anilist.co), buka berkas CBZ dan ZIP, gulir otomatis, unduh bab, 12 tema, dan target baca harian.

- **Musik:** YouTube Music tanpa iklan, ulang lagu, lirik, dan timer tidur di satu ikon yang bisa digeser. Lirik dari [LRCLIB](https://lrclib.net).
- **Terjemahan halaman:** teksnya dibaca di iPhone, lalu diterjemahkan lewat Google. Di iOS 18 ke atas bisa dipilih supaya semuanya tetap di iPhone.
- **Sinkron:** koleksi dan riwayat lewat satu berkas di iCloud Drive atau Google Drive, antar iPhone dan dengan Yoruna Android 1.3.0 ke atas (buat berkasnya di iPhone).
- **Hemat data:** halaman yang lebih kecil, selalu atau hanya saat memakai data seluler.

Ekstensi Android tidak bisa jalan di iPhone, jadi sumbernya ditulis ulang di folder `Engine`, dengan alamat dan cara baca dari [Keiyoushi](https://github.com/keiyoushi/extensions-source) (Apache 2.0). Tidak semua ekstensi ada: situs khusus dewasa dan situs yang mengunci halamannya tidak disertakan atau tidak bisa dibaca.

## Memasang

1. Pasang [AltStore](https://altstore.io) di iPhone. Ini perlu komputer, cukup sekali.
2. Di iPhone, buka [Tambahkan ke AltStore](https://altstore.io/source/gazahyp.github.io/Yoruna/apps.json), lalu pasang Yoruna dari sana. Pembaruan berikutnya juga muncul di AltStore.
3. Dengan Apple ID gratis, perpanjang izinnya tiap 7 hari di AltStore.

Cara lain: unduh `Yoruna.ipa` dari [Releases](https://github.com/gazahyp/Yoruna/releases), lalu pasang dengan [Sideloadly](https://sideloadly.io).

## Membangun sendiri

Butuh Mac dengan Xcode 26 dan [XcodeGen](https://github.com/yonaskolb/XcodeGen).

```
cd ios
xcodegen generate
```

Mesin sumber komik dibangun dengan `npm install` dan `npm run build` di folder `Engine`.

by Gaza
