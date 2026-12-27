# Yoruna

Aplikasi baca manga untuk Android dengan tampilan kaca malam, tema bergerak, dan mesin gambar Rust.
*A manga reader for Android with a glass night look, animated themes and a Rust image engine.*

## Unduh

Ambil APK dari halaman [Releases](https://github.com/gazahyp/Yoruna/releases/latest):

| Berkas | Untuk |
| --- | --- |
| `Yoruna-arm64-v8a.apk` | Hampir semua HP sekarang |
| `Yoruna-armeabi-v7a.apk` | HP lama 32-bit |
| `Yoruna-x86_64.apk` | Emulator dan Chromebook |

Butuh Android 8.0 ke atas. Aplikasi memberi tahu sendiri saat ada versi baru.

## Fitur

- 12 tema dengan latar bergerak: Kaca malam, Halloween, Salju, Lautan, Sakura, Aurora, Senja, Galaksi, Hutan, Natal, Lava, Kopi
- Gulir otomatis saat membaca, dengan kecepatan yang bisa diatur
- Penanda halaman
- Jumlah gambar per baris, bentuk sampul, sudut, dan jarak bisa diatur
- Mendukung ekstensi Mihon buatan orang lain
- Tambah alamat situs web sendiri
- Pilihan DNS, tes kecepatan DNS, dan server DNS sendiri

Aplikasi ini tidak membawa konten, repositori ekstensi, atau daftar situs. Pengguna menambahkannya sendiri dan bertanggung jawab atas pemakaiannya.

## Membangun sendiri

Butuh JDK 21, Android SDK, dan NDK.

```
./gradlew assembleRelease
```

Pustaka Rust yang sudah jadi ada di `jniLibs`. Sumbernya di folder `rust`.

## Berdasarkan Mihon

Yoruna dibuat dari kode sumber [Mihon](https://github.com/mihonapp/mihon) v0.21.3, penerus Tachiyomi, lalu diubah: nama, tampilan, tema, pembaca, penanda, situs web, DNS, dan bagian Rust. Yoruna bukan proyek resmi Mihon dan tidak berhubungan dengan tim Mihon. Laporkan masalah Yoruna di repositori ini, bukan ke Mihon.

## Lisensi

Copyright © 2015 Javier Tomás
Copyright © 2024 Mihon Open Source Project
Perubahan untuk Yoruna: Copyright © 2026 gazahyp

Dilisensikan dengan [Apache License 2.0](LICENSE).