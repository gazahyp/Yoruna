# Catatan perubahan

Riwayat sebelum Yoruna ada di [catatan perubahan Mihon](https://github.com/mihonapp/mihon/blob/main/CHANGELOG.md).

## 1.12.0

### ✨ NEW

- Ikon otomatis untuk situs komik yang kamu tambahkan
- Halaman pengaturan "Mode ringan dan notifikasi": satu tombol untuk meringankan aplikasi, plus semua pengaturan kabar bab baru di satu tempat
- Kabar kalau ada Yoruna versi baru, juga saat aplikasi ditutup

### ⚡ IMPROVED

- Nama komik dan bab dari situs web lebih rapi, tanpa genre, jumlah pembaca, atau tanggal yang ikut menempel
- Bab baru bisa diperiksa tiap 1, 3, atau 6 jam

### 🔧 FIXED

- Notifikasi bab baru tidak muncul kalau komiknya tidak dibuka. Pemeriksaan otomatis sekarang menyala tiap 6 jam, juga memakai data seluler
- Notifikasi bab baru telat. Sekarang muncul begitu babnya ditemukan, tidak menunggu semua komik selesai diperiksa
- Komik yang masih punya bab belum dibaca atau belum mulai dibaca sekarang ikut diperiksa
- Situs yang pindah alamat atau cuma menampilkan halaman depan sekarang tetap terbuka daftar komiknya
- Situs yang baru terisi setelah halamannya berjalan sekarang bisa dibaca
- Alamat yang ditempel bersama teks lain atau berisi spasi tidak ditolak lagi, dan alamat yang salah diberi penjelasan
- Situs baru tidak lagi dibilang belum terpasang saat langsung dibuka

### 📌 CATATAN

- Sudah dicoba di HP virtual, tapi belum di HP asli
- Kalau notifikasi masih telat, buka Pengaturan, Mode ringan dan notifikasi, lalu izinkan jalan di latar belakang
- Pengaturan pembaruan yang pernah kamu ubah sendiri tidak diganti
- Situs yang minta verifikasi manusia tetap harus dibuka dulu lewat ikon web

## 1.11.0

### ✨ NEW

- Dadu komik: lempar dadu, lalu dapat komik acak yang cocok dengan bacaan harianmu. Bisa komik baru atau dari pustaka
- Rekomendasi buat kamu: daftar komik yang mirip bacaanmu, lengkap dengan ekstensi yang paling cocok. Ada di bawah dadu
- Halaman komik dan halaman baca menampilkan kamu di bab ke berapa dari berapa bab

### ⚡ IMPROVED

- Terjemahan lebih cepat dan lebih pas untuk ungkapan khas komik

### 🔧 FIXED

- Aplikasi tidak tertutup lagi saat menerjemahkan halaman yang terlalu besar
- Komik tidak lagi dibilang sudah dibaca semua kalau bab sisanya cuma tersembunyi oleh filter
- Bolak-balik di halaman terakhir tidak lagi dihitung sebagai bab baru di catatan baca

### 📌 CATATAN

- Sudah dicoba di HP virtual, tapi belum di HP asli
- Ketiga perbaikan bug belum dicoba langsung satu per satu

## 1.10.0

### ✨ NEW

- Timer tidur gulir otomatis: gulir berhenti sendiri setelah 15, 30, atau 60 menit, atau begitu bab ini habis. Buka lewat ikon bulan di panel gulir
- Layar boleh mati sendiri setelah timer tidur selesai, jadi baterai aman kalau ketiduran
- Stel ulang bab dibaca: semua bab jadi belum dibaca lagi lewat titik tiga di halaman komik, dan bisa dikembalikan kalau salah pencet
- Tombol Baca lagi: komik yang sudah tamat bisa dimulai lagi dari bab pertama

### 🔧 FIXED

- Tombol bab berikutnya sekarang jalan di komik yang sudah dibaca, walau filter Belum dibaca atau Lewati bab yang sudah dibaca menyala

### 📌 CATATAN

- Sudah dicoba di HP virtual, tapi belum di HP asli
- Timer 15, 30, dan 60 menit baru lolos tes otomatis, belum ditunggu sampai habis

## 1.9.0

### ✨ NEW

- Sambung sumber lain: kalau bab gagal dibuka, Yoruna mencarikan bab yang sama di sumber lain yang terpasang
- Widget lanjut baca: sekali ketuk dari layar utama HP, langsung ke halaman terakhir
- Buka berkas komik: CBZ atau PDF dari WhatsApp dan pengelola berkas langsung bisa dibaca
- Kunci kategori: kategori pilihanmu baru terbuka dengan sidik jari atau kunci layar
- Lewati halaman iklan: gambar promosi yang sama di tiap bab disembunyikan
- Unduh malam hari: unduhan otomatis menunggu sampai HP dicas dan memakai Wi-Fi
- Batas ruang unduhan: kalau penuh, bab yang sudah dibaca dihapus duluan
- Mode baca per genre: manhwa gulir ke bawah, manga geser
- Mode satu tangan: tombol baca pindah ke dekat jempol, kanan atau kiri

### ⚡ IMPROVED

- Pencarian pustaka tetap ketemu walau salah ketik
- Statistik sekarang menampilkan genre favorit dan jam baca tersering

### 🔧 FIXED

- Gambar di Galeri panel sekarang ikut dicadangkan
- Status, ulasan, dan kalender baca sekarang ikut tersinkron ke HP lain
- Tombol status di halaman komik tidak kepotong lagi
- Tombol bab berikutnya dan sebelumnya tidak lagi melempar ke halaman 1 kalau bab itu gagal dimuat
- Rak otomatis tidak muncul lagi di pilihan Tentukan kategori

### 📌 CATATAN

- Versi ini lolos tes otomatis, tapi belum dicoba di HP asli
- Supaya status, ulasan, dan kalender ikut tersinkron, semua HP perlu memakai 1.9.0
- Nyalakan sendiri kalau perlu: unduh malam hari dan batas ruang di Pengaturan > Unduhan, mode satu tangan di Pengaturan > Pembaca, kunci kategori di Ubah kategori

## 1.8.0

### ✨ NEW

- Bacaan saya: satu tempat untuk kalender baca, rangkuman, dan saran, buka dari menu Lainnya
- Cerita sebelumnya: panel terakhir muncul saat komik lama tidak dibuka
- Galeri panel favorit: simpan halaman yang kamu suka dan lihat semuanya di satu tempat
- Baca apa hari ini?: pilih suasana dan waktu luang, dapat 3 saran dari pustakamu
- Paket perjalanan: pilih lama perjalanan, bab yang cukup diunduh sekaligus
- Status sendiri: Dibaca, Ditunda, Berhenti, atau Tamat, tanpa akun
- Kalender baca dan rangkuman bulanan atau tahunan yang siap dibagikan
- Rak otomatis: Hampir tamat, Lama ditinggal, dan Baru mulai
- Penyimpanan: lihat komik yang paling makan tempat dan hapus unduhannya sekali ketuk

### ⚡ IMPROVED

- Halaman komik: tombol lanjut baca lebih jelas, lengkap dengan perkiraan waktu sampai tamat
- Bab baru bisa diringkas jadi satu notifikasi per hari, pada jam yang kamu pilih
- Ikon baru: bulan putih 2D dengan buku, di latar hitam
- Logo di dalam aplikasi tanpa latar, dengan efek cahaya

### 🔧 FIXED

- Unduhan yang berhenti karena koneksi putus sekarang lanjut sendiri saat tersambung lagi
- Bab baru tetap terunduh walau ada bab lama yang gagal di antrean
- Sinkron yang gagal menulis tidak lagi menimpa kemajuan dari HP lain
- Timer tidur musik yang dibatalkan di detik terakhir tidak lagi menghentikan lagu

### 📌 CATATAN

- Kalender dan perkiraan waktu makin lengkap setelah kamu membaca dengan versi ini
- Semua data ini tersimpan di HP sendiri

## 1.7.0

### ✨ NEW

- Rating dan ulasan: beri bintang dan tulis ulasan tanpa login, tersimpan di HP dan bisa dibagikan
- Ulasan pembaca dari MangaUpdates, lengkap dengan nilai rata-rata dan tombol terjemahkan
- Halaman Komik serupa: ketuk Lainnya untuk melihat semuanya
- Layar penuh di halaman web

### ⚡ IMPROVED

- Ikon baru: bulan 3D dengan buku di belakangnya
- Bar baca sekarang melayang, dengan jam dan baterai yang berubah saat dicas
- Panel gulir otomatis baru
- Latar 12 tema lebih detail dan tetap ringan
- Terjemahan Indonesia lebih luwes, dengan pilihan bahasa sehari-hari
- Komik serupa pas di layar, tidak terpotong lagi
- Pilihan kategori dan filter sekarang di tengah

### 🔧 FIXED

- Pembaruan aplikasi yang gagal diunduh atau berhenti di tengah jalan

### 📌 CATATAN

- Rating dan ulasan yang kamu tulis tersimpan di HP sendiri, belum terlihat oleh pengguna lain

## 1.6.0

### ✨ NEW

- Kartu komik: bagikan sampul, nilai, dan komentar singkat sebagai gambar untuk chat atau Story
- Bagikan daftar komik: kirim satu kategori ke teman lewat QR atau berkas, dan temanmu memilih mana yang ditambahkan
- Potongan panel: pilih bagian halaman, tutup spoilernya, lalu bagikan
- Kartu profil baca: rekor, waktu baca, dan komik favorit dalam satu gambar
- Adu cocok selera: pindai QR teman untuk melihat komik yang sama dan rekomendasi dari pustakanya
- Ulasan pembaca: ulasan dan diskusi dari AniList di halaman komik
- Teman AniList: teman sedang baca apa dan nilai yang mereka beri

### ⚡ IMPROVED

- Ikon aplikasi baru yang sederhana dan mudah dikenali
- Menu bagikan jadi satu tempat untuk komik, bab, dan halaman
- Mode penyamaran juga menyembunyikan bacaanmu dari pelacak dan AniList, dan tiap komik bisa dirahasiakan
- Catatan pembaruan di aplikasi sekarang dibagi per bagian

### 🔧 FIXED

- Judul yang dihapus tidak muncul lagi dari HP lain saat sinkron
- Terjemahan satu bab tetap jalan walau keluar dari layar baca

### 📌 CATATAN

- Teman AniList perlu masuk akun AniList di Pengaturan > Sinkronisasi
- Supaya judul yang dihapus tidak kembali, semua HP yang disinkronkan perlu Yoruna 1.6.0

## 1.5.0

### ✨ NEW

- Kamus terjemahan: atur sendiri terjemahan nama dan istilah, misalnya nama tokoh tidak ikut diterjemahkan
- Tahan gelembung untuk melihat teks aslinya
- Terjemahkan satu bab sekaligus, supaya bisa dibaca tanpa menunggu
- Simpan atau bagikan halaman yang sudah diterjemahkan
- Jam filter malam bisa diatur sendiri
- Rekor membaca: berapa hari berturut-turut target harian tercapai

### ⚡ IMPROVED

- Huruf yang kurang jelas dibaca ulang, supaya lebih jarang salah
- Terjemahan "Di HP" lebih luwes untuk komik berbahasa Inggris
- Tulisan tombol di menu halaman tidak lagi terpotong di tengah kata

### 🔧 FIXED

- Kata terjemahan tidak lagi menempel, misalnya "peringkatc"

### ❌ REMOVED

- Sisa fitur sinkron dengan iPhone

### 📌 CATATAN

- Terjemahan satu bab lewat Google mengirim banyak teks. Kalau Google membatasinya, coba lagi nanti atau pilih "Di HP".

## 1.4.0

- Terjemahan lebih akurat dan lebih cepat lewat Google, dan tulisannya pas di dalam gelembung
- Pengaturan terjemahan: pilih Google atau di HP saja, bahasa asal, ukuran tulisan, dan halaman yang disiapkan lebih dulu
- Unduhan versi baru tetap jalan walau halamannya ditutup, lengkap dengan persennya, dan bisa dilanjutkan kalau terputus
- Versi baru bisa terunduh sendiri lewat Wi-Fi, nyalakan di halaman Tentang
- Halaman Tentang menjelaskan isi setiap pembaruan, dan pemeriksaan versi baru lebih jelas
- Filter malam: halaman lebih hangat dari jam 19.00 sampai 06.00
- Istirahat mata: pengingat singkat saat membaca terlalu lama
- Grafik waktu baca 7 hari terakhir di kartu target harian
- Popup musik besar ditata ulang supaya simetris

## 1.3.0

- Komik serupa lebih akurat: urut dari suara pembaca di AniList, dan pindah ke atas sinopsis
- Sinkron dengan Yoruna di iPhone lewat berkas yang sama (komik MangaDex)
- Ikon musik tetap ada saat membaca, walau belum ada lagu yang diputar
- Terjemahan strip panjang lebih cepat, dan halaman yang sangat panjang ikut diterjemahkan
- Unduhan aplikasi lebih kecil

## 1.2.0

- Anti iklan di halaman web dan YouTube Music, bisa dimatikan
- Terjemahan halaman komik langsung di HP
- Sinkron antar HP lewat satu berkas, misalnya di Google Drive
- Hemat data: halaman lebih kecil saat memakai data seluler
- Target baca harian
- Komik serupa di halaman komik
- Popup musik: volume, ulang lagu, lirik, dan timer tidur
- Ikon musik memudar dan bersembunyi di tepi layar
- Baris ikon saat membaca lebih ringkas: 4 tombol, sisanya di Pengaturan
- Tab Jelajahi langsung membuka Sumber
- Muat ulang yang macet dan lagu yang berhenti di detik ke-60 sudah diperbaiki

## 1.1.0

- Halaman web tidak lagi hitam: ada pesan yang jelas, tombol coba lagi, dan tombol ganti DNS
- Daftar ekstensi langsung terisi, tidak perlu menempel link repo
- YouTube Music di dalam aplikasi, bisa masuk akun, dengan ikon kecil yang bisa digeser
- Ikon di Pustaka saat ada versi baru
- Layar kosong baru dan keterangan lebih singkat
- Memori halaman web dilepas saat ditutup

## 1.0.2

- Ikon baru bergaya langit malam: bulan sabit di atas buku kaca, juga di layar pembuka dan notifikasi

## 1.0.1

- Status izin di layar Selamat Datang sekarang langsung berubah setelah diizinkan, juga setelah tema diganti
- Tampilan gelembung kaca di semua layar: pengaturan, filter, dialog, menu, daftar sumber dan ekstensi
- Besar kecil sampul saat menjelajahi sumber bisa diatur lewat menu tampilan atau cubit dua jari
- Halaman web di dalam aplikasi tidak lagi berkedip dan tampilannya baru
- Tombol tempel saat menambah repo ekstensi

## 1.0.0

- Nama, ikon, dan tampilan baru
- 12 tema baru dengan latar bergerak, menggantikan semua tema Mihon
- Gulir otomatis di pembaca
- Penanda halaman
- Pengaturan baris, bentuk, sudut, dan jarak sampul
- Tambah situs web sendiri
- Pilihan DNS, tes kecepatan, dan server DNS sendiri
- Pemeriksaan versi baru lewat GitHub