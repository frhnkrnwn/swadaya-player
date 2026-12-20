# Swadaya Player

**Swadaya Player** adalah aplikasi pemutar IPTV M3U/M3U8 mandiri berbahasa Indonesia untuk **Android TV**, dibangun menggunakan Java murni dan Media3 ExoPlayer dengan antarmuka bertema **Warm Twilight Swadaya** yang dioptimalkan untuk layar 1920×1080 dan navigasi remote D-pad.

> **Prinsip Utama — Bawa Playlist Kamu Sendiri:**
> Swadaya Player **tidak** menyertakan, mengambil, ataupun menjual daftar saluran televisi berlangganan maupun konten bajakan. Satu-satunya konten bawaan adalah daftar **`Contoh (stream tes publik)`** yang menggunakan aliran video pengujian publik resmi (Apple HLS Bipbop, Mux Public Test HLS, dan sampel film terbuka Google GTV).

---

## Fitur Utama

- **Manajemen Multi-Playlist & Cadangan Luring:**
  - **Tambah via QR dari HP:** Membuka server HTTP lokal ringan di jaringan Wi-Fi (LAN) beserta kode QR ZXing sehingga pengguna cukup memindai dari ponsel dan menempel URL atau isi teks M3U.
  - **Tambah via URL (`http` / `https`):** Mengunduh dan menyimpan tembolok teks playlist ke penyimpanan internal agar tetap berfungsi saat luring.
  - **Buka Berkas Lokal:** Mendukung pemilih dokumen Android (*Storage Access Framework*) maupun masukan alamat berkas lokal langsung.
  - **Kelola Penuh:** Aktifkan, ubah nama & URL EPG, segarkan manual, hapus, serta interval segarkan otomatis saat aplikasi dibuka (*Mati / 6 Jam / 12 Jam / 24 Jam*).
- **Parser M3U Cepat & Dukungan Header Stream:**
  - Memproses 10.000+ saluran di utas latar belakang dengan `RecyclerView` tervirtualisasi tanpa membebani antarmuka.
  - Membaca `#EXTINF` (`tvg-id`, `tvg-name`, `tvg-logo`, `group-title`), `#EXTGRP`, `#EXTVLCOPT` (`http-user-agent`, `http-referrer`), `#KODIPROP` (`inputstream.adaptive.stream_headers` untuk `User-Agent`, `Referer`, `Cookie`), serta sintaks *pipe* `URL|Header=Nilai` yang diterapkan per saluran pada `DefaultHttpDataSource.Factory` Media3.
- **Jelajah Saluran Ramah Remote TV:**
  - Bilah sisi kategori (*Semua*, *Favorit*, *Terakhir Ditonton* maks. 50 riwayat dengan stempel waktu, diikuti grup playlist beserta jumlah saluran).
  - Kartu saluran berlapis kaca membulat dengan pemuat logo berlapis tembolok (memori + diska) dan *fallback* monogram huruf, lencana kualitas otomatis (`4K`, `FHD`, `HD`, `SD`), indikator bintang favorit, pencarian instan saat mengetik, serta pengurutan *Urutan Playlist* / *A–Z*.
- **Panduan Acara Elektronik (EPG XMLTV):**
  - Mendeteksi otomatis atribut `url-tvg` / `x-tvg-url` dari header `#EXTM3U` atau URL XMLTV kustom per playlist (mendukung kompresi `.xml.gz`).
  - Menampilkan acara **Sekarang / Berikutnya** pada daftar saluran & pemutar, ditambah layar modal **Panduan Acara Hari Ini** lengkap.
- **Pemutar Layar Penuh Media3 ExoPlayer:**
  - Mendukung HLS, DASH, dan MP4 progresif.
  - Overlay OSD Bahasa Indonesia dengan jam langsung, progres acara EPG, pemintal *buffering*, pesan galat Bahasa Indonesia disertai percobaan ulang otomatis (*exponential backoff* hingga 3 kali) dan tombol **Coba Lagi**.
  - Kendali remote TV lengkap: ganti saluran (`CH+`/`CH-` dan D-pad Atas/Bawah), lompatan nomor saluran langsung (`1`–`9`), panggil saluran sebelumnya (tombol `0`), rasio layar (*Pas / Penuh / Perbesar*), pemilih jalur audio & takarir (*subtitle*), pengatur waktu tidur (*15 / 30 / 60 / 90 menit / Mati*), dan tombol Favorit langsung.
- **PIN Kontrol Orang Tua (SHA-256 + Salt):**
  - PIN 4 angka disimpan menggunakan hash satu arah SHA-256 dengan *salt* acak 16-bita (`SecureRandom`), tidak pernah disimpan sebagai teks polos.
  - Menyembunyikan saluran/kategori berkonten dewasa (`adult`, `xxx`, `18+`, `dewasa`) serta kategori yang dikunci manual (**Kunci Kategori**) hingga sesi dibuka menggunakan PIN.
- **Pengaturan Langsung:**
  - Ukuran buffer ExoPlayer (*Kecil / Normal / Besar*) melalui `DefaultLoadControl`.
  - Tiga tema warna aksen (*Oranye Senja*, *Emas Lembut*, *Mint Segar*) yang berubah seketika tanpa memuat ulang aplikasi.

---

## Cara Pakai

1. Buka **Swadaya Player** di Android TV. Pada penggunaan pertama, layar sambutan akan menampilkan empat pilihan utama:
   - **Tambah via QR HP:** Pindai kode QR menggunakan ponsel yang berada di jaringan Wi-Fi yang sama, isi URL playlist M3U, lalu ketuk **Kirim & Buka di TV**.
   - **Tambah via URL:** Ketik tautan `http://` atau `https://` playlist M3U beserta URL XMLTV opsional.
   - **Buka File:** Pilih berkas `.m3u` / `.m3u8` dari penyimpanan perangkat atau USB.
   - **Coba Contoh Legal:** Memuat daftar `Contoh (stream tes publik)` untuk menguji pemutar seketika.
2. Di layar **Jelajah**, gunakan D-pad Kiri/Kanan untuk berpindah antara kategori dan daftar saluran, tekan **OK** untuk memutar, atau **tahan OK** pada saluran/kategori untuk membuka menu opsi (Favorit, Jadwal EPG Hari Ini, Kunci Kategori).
3. Saat menonton di **Pemutar**, tekan **Atas/Bawah** atau **CH+/CH-** untuk berpindah saluran, tekan angka **1–9** untuk melompat ke nomor saluran, tekan **0** untuk kembali ke saluran sebelumnya, atau tekan **OK** untuk memunculkan bilah kendali OSD.

### Mode Demo (Pengujian & Tangkapan Layar Otomatis)

Untuk membuka aplikasi langsung ke layar jelajah dengan playlist contoh tes publik resmi:

```bash
adb shell am start -n com.swadaya.player/.ui.MainActivity --ez demo true
```

---

## Penafian Hukum (Legal Disclaimer)

Swadaya Player adalah perangkat lunak pemutar media M3U/XMLTV murni. Pengembang tidak menyediakan, memproduksi, menghosting, maupun mendistribusikan daftar saluran televisi berlangganan atau aliran siaran bajakan. Seluruh daftar putar yang dimasukkan ke dalam aplikasi merupakan milik serta tanggung jawab hukum pengguna sepenuhnya.

---

## Instruksi Build dari Kode Sumber

### Prasyarat

- **JDK 17**
- **Android SDK** dengan `platforms;android-36` dan `build-tools;36.0.0` (atau `35.0.0`+)

### Menjalankan Pengujian Unit, Lint, dan Membangun APK Rilis

```bash
# Menjalankan seluruh pengujian unit JUnit
./gradlew testDebugUnitTest

# Menjalankan pemeriksaan Android Lint
./gradlew lint

# Membangun APK rilis (ditandatangani konfigurasi debug agar siap dipasang untuk pengujian)
./gradlew assembleRelease
```

Hasil berkas APK akan tersedia di:
`app/build/outputs/apk/release/app-release.apk`
