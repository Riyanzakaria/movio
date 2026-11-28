# Movio

Movio adalah aplikasi menonton film dan serial untuk Android yang tidak
mengikatkan diri ke satu sumber konten. Katalog dan jalur putarnya datang
dari provider independen — layanan dan repositori konten yang berdiri
sendiri — yang bisa ditambah, diganti, atau dicopot tanpa mengubah
aplikasinya. Buat penonton, pengalamannya tetap satu: satu katalog, satu
koleksi, satu pemutar.

Alasannya praktis. Sumber konten datang dan pergi; aplikasi yang menempel
ke satu sumber ikut mati waktu sumbernya mati. Movio memisahkan keduanya:
aplikasi mengurus katalog, koleksi, dan pemutar — provider mengurus
kontennya. Dan supaya tidak mulai dari nol, Movio datang dengan
provider-provider yang sudah teruji terpasang sejak pertama dibuka.
Menambah sumber lain tinggal buka sudut Provider.

Movio adalah perangkat lunak bebas dan terbuka, dirilis di bawah lisensi
GPLv3.

## Fitur

### Katalog Terbuka

Semua provider yang terpasang menyatu jadi satu katalog. Jelajahi dan cari
film atau serial dari beranda yang sama, tanpa peduli datangnya dari
provider mana.

### Multi-Sumber

Satu judul sering tersedia dari lebih dari satu provider. Movio
mengumpulkan pilihan sumbernya di satu tempat, jadi kalau satu sumber
bermasalah atau lambat, tinggal pindah ke sumber lain untuk judul yang
sama.

### Tonton Bareng

Buat ruangan, bagikan kode ruangnya ke teman, dan tonton bersama dengan
putaran yang tersinkron — yang menekan jeda, semua ikut berhenti.

### Poster Mesin

Tidak semua judul punya artwork resmi. Poster Mesin menggambar sampul
prosedural dari judul dan genrenya: judul yang sama selalu menghasilkan
poster yang sama, jadi katalog tidak pernah dipenuhi kotak kosong.

### Ingatan Selera

Movio mengingat apa yang sudah kamu tonton dan kamu sukai, lalu memakainya
untuk menyusun rekomendasi. Ingatannya tinggal di perangkatmu sendiri.

### Tanpa Akun

Tidak ada pendaftaran dan tidak ada kata sandi. Profilmu hidup secara
lokal di perangkatmu, bisa kamu beri nama sesukamu, dan riwayat tontonanmu
tidak dikirim ke mana-mana.

### Putar yang Nyaman

Pemutar Movio mendukung gestur yang sudah akrab — geser untuk kecerahan
dan volume, ketuk dua kali untuk melompat — plus kunci layar supaya
sentuhan tidak sengaja tidak merusak tontonan.

## Tangkapan Layar

| Beranda | Cari | Koleksi | Provider |
| --- | --- | --- | --- |
| <img src="images/beranda.png" width="180" alt="Beranda Movio"> | <img src="images/cari.png" width="180" alt="Pencarian Movio"> | <img src="images/koleksi.png" width="180" alt="Koleksi Movio"> | <img src="images/provider.png" width="180" alt="Pengelolaan provider Movio"> |

## Membangun dari Sumber

Perlu JDK 17 atau yang lebih baru dan Android SDK (compileSdk 37,
targetSdk 36, minSdk 26). Versi perkakas yang dipakai repo ini:
Gradle 9.3.1, AGP 9.1.0, Kotlin 2.3.20.

```bash
./gradlew :app-ui:assembleDebug   # merakit APK debug
./gradlew :domain:test :provider-core:test   # menjalankan uji modul murni
```

## Struktur Proyek

```
app-ui            Aplikasi Android (Jetpack Compose) — id.movio.app
 ├─ domain        Model katalog dan Poster Mesin (Kotlin murni)
 ├─ provider-core Registry provider dan aturan kelayakan putar (Kotlin murni)
 ├─ companion-client  Jembatan HTTP lokal ke aplikasi pendamping
 └─ http-adapters     Adapter provider berbasis HTTP (Stremio, deskriptor, OpenAPI)
```

Aturan kelayakan putar di `provider-core` menilai empat hal secara
terpisah — kompatibilitas teknis, keamanan, kontrol akses, dan hak
konten — supaya keputusan memutar atau menahan sebuah sumber selalu punya
alasan yang jelas. Provider yang meminta login tetap meminta login;
Movio tidak melewati autentikasi, paywall, atau DRM.

## Lisensi

GPLv3 — lihat berkas `LICENSE` di repo ini.
