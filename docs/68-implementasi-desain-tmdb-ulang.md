# Implementasi Ulang Desain Sapuan Netral + Lapisan TMDB

Tanggal: 2–3 Desember 2026.  
Branch: `paket-desain-tmdb` dari basis `perluasan-seed` (`885b126`). Tidak ada `git push` ke mana pun.  
Lokasi dokumen: [android-app/docs/68-implementasi-desain-tmdb-ulang.md](docs/68-implementasi-desain-tmdb-ulang.md).  
Bukti tangkapan layar, pembanding berdampingan specimen-vs-hasil (`../bukti-emulator/perbandingan/`), dan rekaman gulir Beranda (`../bukti-emulator/beranda-scroll.mp4`) disimpan di luar repo Git di pohon `movio-agy-impl`.

---

## 1. Masalah Inti dan Kebijakan Visual

### Akar Masalah dari Cabang Lama yang Diperbaiki

1. **Pantulan dan jepret-balik saat menggulir Beranda**  
   `SharedTransitionLayout`, `LocalSharedTransitionScope`, `LocalAnimatedVisibilityScope`, `SubcomposeAsyncImage`, dan umpan balik rasio dinamis `onPosterRatio` dihapus total (`MovioApp.kt`, `PosterCard.kt`). Setiap kartu memakai ukuran tetap (`2:3` potret, `16:9` episode/lanskap, dan `96×144` slot Top 10) dengan `rememberAsyncImagePainter` di atas `PosterMachineView`, tanpa memicu pengukuran ulang vertikal daftar saat gambar masuk atau gagal.
2. **Kilatan status kosong prematur pada pemasangan bersih**  
   `MainActivity.kt` menjalankan `BootstrapRunner.prepare(applicationContext)` sebelum komposisi frame pertama sehingga `BootstrapRunner.settled` tetap `false` hingga bootstrap 7 provider seed selesai. Selama fase ini `BerandaScreen` menampilkan kerangka muat netral alih-alih layar kosong palsu.
3. **Kedalaman rail Beranda, pemetaan genre, dan saring provider**  
   `ExtManager.kt` (`getMainPage`) diperluas untuk mengambil hingga 6 halaman awal per provider secara paralel (`supervisorScope`, batas waktu `14_000 ms`; atau hingga 3 halaman berurutan dengan batas waktu `10_000 ms` untuk `sequentialMainPage`), mengekspor `tags` → `genres`, `posterUrl`, `backgroundPosterUrl`, `score`, `actors`, dan `EpisodeData.posterUrl`. Di sisi domain, `HomeAssembly.kt` merakit rail kurasi dengan kuota keluarga d.5 (maksimal 5 kemunculan katalog total, `COMBINED ≤ 2`, `GENRE ≤ 2`, `KIND ≤ 1`, `PROVIDER ≤ 1`) serta mendukung penyaringan per provider di `Saring Beranda`.

### Pernyataan Kebijakan UI v2

**Izin penyimpangan UI v2 sengaja TIDAK digunakan.** Bahasa visual Turn 1 dan struktur komponen seluruh halaman dipertahankan konsisten seperti yang disetujui pengulas. Satu-satunya penyesuaian visual pada putaran lanjutan ini adalah perbaikan perilaku slot gambar besar (`HeroStage`, `DetailStageBackdrop`, `PlayerBackdrop` melalui `SmartBackdropImage`) agar backdrop TMDB lanskap tampil penuh dan tajam sedangkan gambar potret/kecil dialihkan ke blur-fill, serta penambahan auto-fade pada `LockedOverlay` di pemutar.

---

## 2. Ringkasan Komponen yang Dibangun Ulang

- **Fondasi Desain Netral (`MovioTokens.kt`, `Type.kt`, `Theme.kt`, `NavIcons.kt`, `SapuanStyle.kt`)**: palet gelap netral (`#0A0A0E`, `#121218`, `#17171F`, `#1D1D26`, aksen putih `#F4F4F6`, pil aktif `#EDEDF2`, merah bata `#9E3D34` khusus tombol destruktif). Token oranye lama `#FF5C47` maupun warna aksen hijau/kuning dihilangkan (`0` kecocokan di modul sumber). Ikon dibuat manual lewat vektor 24×24 (`NavIcons.kt`), termasuk roda gigi 6 gigi (`SettingsIcon`) dan ikon saring potong tengah (`TuneIcon`). Seluruh dialog dan sheet disatukan lewat `SapuanDialog` dan `SapuanSheet` dengan `decorFitsSystemWindows = false`.
- **Beranda (`Screens.kt`, `PosterCard.kt`, `FilterSheet.kt`, `MiniPlayerShell.kt`)**: Hero Beranda dengan tombol putih `Putar`, simpan/koleksi, titik indikator multi-halaman, header `M + Beranda + Pengaturan` serta ChipBar (`Semua`, `Anime`, `Donghua`, `Film`, `Serial`, tombol saring per provider + jenis). Pil navigasi mengambang dan `MiniPlayerShell` hanya tampil di 4 tab utama. `Top 10 Hari Ini` hanya tampil saat tepat 10 judul tersedia; `Baru Ditambahkan` baru tampil sesudah `CatalogSnapshotStore` mencatat selisih minimal 3 judul terhadap snapshot sesi sebelumnya.
- **Detail (`DetailScreen.kt`)**: panggung `SmartBackdropImage` ~65% tinggi dengan gradasi lembut ke `#0A0A0E`, judul `32.sp`, maks 4 genre Indonesia (`GenreNormalizer`), tombol `Putar Ep. N`, `Trailer` (bila ada kunci YouTube TMDB), dan `•••` Ø50 (`Simpan ke Koleksi`, `Pilih Sumber`, `Tandai Selesai`, `Bagikan`), metadata kiri rata, sinopsis dapat diluaskan, baris Pemeran bersyarat, dan daftar `Episode N` bersih memakai `EpisodeCoverChain`.
- **Cari, Koleksi, Provider, Pengaturan (`CariScreen.kt`, `KoleksiScreen.kt`, `ProviderCorner.kt`, `ProviderDialogs.kt`, `PengaturanScreen.kt`, `PlayerControls.kt`)**: Cari dengan riwayat lokal `Terakhir Dicari`, saran ketik, kisi 2 kolom mozaik 3 poster per kategori; Koleksi 2 tab (`Riwayat` & `Tersimpan`) + profil lokal & `Kode Cadangan`; Provider `Movio Seed` (`7` provider aktif) dengan switch netral; Pengaturan Subtitle terhubung ke `PlayerView.SubtitleView`.

---

## 3. Perbaikan Cacat A–F (Temuan Pengujian)

1. **Cacat A, B, dan F — Slot Gambar Besar (`SmartBackdropImage`, `HeroStage`, `DetailStageBackdrop`, `PlayerBackdrop`)**  
   - *Akar masalah*: (1) `HeroStage` (`Backdrop.kt`) selalu menggambar kartu poster tengah `178×267` sekaligus memburamkan backdrop `18.dp` meski backdrop TMDB lanskap tersedia; (2) `DetailStageBackdrop` dan `PlayerBackdrop` menggambar `AsyncImage` langsung tanpa mengecek orientasi/lebar asli sehingga poster potret kecil ikut tertarik tajam selebar layar; (3) `TmdbRepository` meminta ukuran `w1280` bukan `original`.  
   - *Perbaikan*: Menambahkan `PosterImage(..., onImageDimensions)` (`PosterCard.kt`) dan komponen bersama `SmartBackdropImage` (`Backdrop.kt`, batas tajam `MIN_SHARP_BACKDROP_WIDTH_PX = 640`, syarat rasio `w >= h` untuk tampilan tajam penuh, dan otomatis blur-fill saat hanya gambar potret/kecil tersedia). `HeroStage` kini merender backdrop TMDB tajam penuh tanpa kartu poster tengah bila backdrop TMDB aktif, dan kembali ke latar buram + poster tengah bila tidak tersedia. `PlayerRequest` membawa `backdropUrl` langsung dan `PlayerBackdrop` juga mencari cache TMDB agar layar `"Menyiapkan..."` tidak lagi menarik poster potret.
2. **Cacat C — Konsistensi Bahasa Visual**  
   - Seluruh tata letak, tipografi, komponen kartu, dan palet Turn 1 dipertahankan utuh tanpa memakai penyimpangan UI v2.
3. **Cacat D — Auto-Fade `LockedOverlay` Pemutar (`PlayerControls.kt`)**  
   - *Akar masalah*: Saat layar dikunci, tombol gembok dan teks petunjuk tampil permanen menutupi sisi kanan bawah video.  
   - *Perbaikan*: Menambahkan timer pudar otomatis `LOCK_FADE_TIMEOUT_MS = 3_000L` dengan `animateFloatAsState` `250 ms`. Mengetuk bagian layar mana pun kembali memunculkan petunjuk selama 3 detik; menekan-tahan tombol gembok (`600 ms`) menjaga overlay tetap tampak hingga layar terbuka.
4. **Cacat E (+ Adendum) — Kegagalan Sistemik Pencocokan TMDB & Rantai Episode (`TmdbMatch.kt`, `TmdbRepository.kt`, `HomeAssembly.kt`, `Screens.kt`)**  
   - *Akar masalah*:  
     1. Pencocokan hanya memeriksa `title` dan `originalTitle`, sehingga judul Romaji seperti `"Sasaki to Pii-chan Season 2"` ditolak terhadap hasil #1 TMDB `"Sasaki and Peeps"` (id `206630`, `佐々木とピーちゃん`, skor kesamaan `0.44 < 0.72`).  
     2. `HomeAssembly` sudah beralih ke `HomeTitleNormalizer.parse` (mengupas `Season N` dan tahun berurung `(2026)`), sementara `TmdbRepository` dan `TmdbMatcher.comparableTitle` masih memakai `TitleNameCleaner.clean`, menyebabkan kunci cache TMDB meleset dan skor judul berekor `(2026)` seperti `"Black Clover Season 2 (2026)"` turun di bawah `0.72`.  
     3. Ambang selisih tahun `qHasSeason` terlalu ketat (`>= 0.95`), dan `enrichDetail` mengirim judul yang sudah terkelupas tanpa info musim.  
     4. `enrichCatalogBatch` menganggap `cached.hint.genres.isNotEmpty()` dari genre lokal (`recordLearnedGenres`) sudah cukup segar, sehingga pengambilan backdrop/detail TMDB terblokir sejak awal; selain itu batch langsung memotong 32 item awal tanpa memprioritaskan slide Hero, dan `HomeAssembly` hanya mencocokkan `normalizedKey` tanpa fallback `seriesKey`.  
     5. `fetchFullDetail` hanya mengambil musim `{preferredSeason, 1}` dan `TmdbSeasonExtractor.findEpisodeInfo` hanya berjalan ketika `targetSeason > 1` dengan penjumlahan ukuran daftar yang rentan saat musim berurutan tidak lengkap atau saat TMDB memakai 1 mega-musim (misalnya `Black Clover` 170 episode di TMDB Season 1 vs entri provider `"Black Clover Season 2"`).  
   - *Perbaikan*: Menyeragamkan kunci memakai `HomeTitleNormalizer.parse`, menandai status TMDB secara eksplisit lewat `tmdbChecked` (`catalog_hints_v2.json`, `detail_v2_*.json`), menjalankan Pass 1 khusus slide Hero (`limit = 12`) sebelum Pass 2 katalog (`limit = 48`), menambah fallback `alternative_titles`/`translations` bagi 3 kandidat teratas saat `bestMatch` awal `null`, mengambil ukuran `original` untuk backdrop (plus endpoint `/images`) dan `w780` untuk still episode, serta memetakan episode secara akurat baik untuk skema banyak musim berurutan maupun 1 mega-musim (`findEpisodeInfo`).

### Pelaporan Perilaku Rantai Sampul Episode 5 Lapis (`EpisodeCoverChain`)

Susunan resmi di `EpisodeDisplay.kt`: **Lapisan 1** still episode TMDB (`tmdbEpisodeStillUrl`) → **Lapisan 2** bingkai video lokal (`EpisodeFrameStore` lewat `PixelCopy` saat pemutaran) → **Lapisan 3** gambar episode provider (`episodePosterUrl`) → **Lapisan 4** poster seri (`seriesPosterUrl`) → **Lapisan 5** fallback `PosterMachineView`.

- **Pada `"Sasaki to Pii-chan Season 2"` dan `"Black Clover Season 2"` ketika kunci API TMDB terkonfigurasi**: `TmdbRepository` mencocokkan kedua judul tersebut lewat `alternative_titles` / normalisasi `(2026)` & `Season 2`, memetakan episode ke musim TMDB (atau episode relatif di dalam mega-musim 170 episode), dan **Lapisan 1** memasok still episode `w780` per episode; bila still episode spesifik belum tersedia di TMDB atau gagal dimuat sementara, rantai turun berurutan ke **Lapisan 2** (bila pernah diputar) → **Lapisan 3** → **Lapisan 4** (`seriesPosterUrl`) → **Lapisan 5**. (Cakupan pencocokan dan pemetaan episode teruji otomatis di `TmdbMatchTest`.)
- **Pada pengujian emulator lokal mesin ini (`BuildConfig.TMDB_API_KEY == ""`)**: permintaan jaringan TMDB dinonaktifkan oleh guard kunci kosong sehingga Lapisan 1 tidak aktif. Sebelum episode diputar, daftar Episode di Detail memakai **Lapisan 4** (`seriesPosterUrl` saat provider tidak mengirim thumbnail per episode yang berbeda); sesudah Episode 1 `"Sasaki to Pii-chan"` diputar di pemutar, `EpisodeFrameStore` (`PixelCopy`) menyimpan bingkai nyata dan kartu `Lanjutkan Menonton` serta `Riwayat` langsung beralih menampilkan **Lapisan 2** (`21-miniplayer-beranda.png`, `14-koleksi-riwayat.png`).

---

## 4. Perbandingan Specimen HTML vs Hasil Emulator

Pengujian bersih dijalankan di AVD `movio-test` (`1080×2400`, 420 dpi, `pm clear`, 7 provider seed aktif: `Anichin`, `BUDI`, `Dubbindo`, `Kawanfilm`, `Kuramanime`, `Otakudesu`, `Samehadaku`). Seluruh pasangan berdampingan (`Specimen Desain` | `Hasil Emulator`) tersimpan di `../bukti-emulator/perbandingan/`:

| Permukaan | Berkas Pembanding & Bukti | Hasil Pemeriksaan |
|---|---|---|
| **Beranda Atas & Gulir** | `cmp-02-beranda-atas.png`, `cmp-03-beranda-tengah.png`, `cmp-05-beranda-genre.png`, `01-beranda-cold-boot.png`, `04-beranda-terlaris.png`, `beranda-scroll.mp4` | Cocok tata letak & ritme. Boot dingin memperlihatkan kerangka muat netral (`01`), Hero menampilkan `Sasaki to Pii-chan` (`02`), `beranda-scroll.mp4` bergulir mulus turun-naik tanpa jepret-balik. `21-miniplayer-beranda.png` menampilkan `MiniPlayerShell` + `Lanjutkan Menonton` dengan tangkapan bingkai lokal Lapisan 2. |
| **Detail** | `cmp-06-detail-atas.png`, `cmp-07-detail-episode.png`, `cmp-08-detail-sheet.png`, `cmp-09-detail-sumber.png`, `06b-detail-black-clover.png` | Cocok struktur Detail: backdrop `SmartBackdropImage` blur-fill lembut (tidak lagi menarik poster potret tajam penuh untuk `Sasaki to Pii-chan` maupun `Black Clover 2nd Season`), tombol `Putar Ep. 1` + `•••` Ø50, daftar Episode rapi, sheet `Pilih Sumber` hanya di `•••`. |
| **Pemutar & Cacat D/F** | `10b-pemutar-menyiapkan.png`, `10-pemutar-kontrol.png`, `10c-pemutar-terkunci.png`, `10d-pemutar-terkunci-pudar.png`, `10e-pemutar-terkunci-sentuh.png` | Terbukti nyata: `Menyiapkan...` memakai blur-fill lembut bukan poster tertarik (`10b`); saat terkunci, indikator tampil lalu **pudar 0% setelah >3 detik** (`10d`), dan muncul kembali saat layar disentuh (`10e`). |
| **Cari & Mozaik** | `cmp-11-cari-mosaik.png`, `cmp-12-cari-saran.png`, `cmp-13-cari-hasil.png` | Riwayat lokal `Terakhir Dicari` (`Black Clover`), saran ketik, kisi 2 kolom mozaik kategori 3 poster (`Aksi`, `Petualangan`, `Komedi`, `Animasi`, `Drama`, `Iblis`), dan kisi hasil pencarian 3 kolom bersih. |
| **Koleksi** | `cmp-14-koleksi-riwayat.png`, `cmp-15-koleksi-tersimpan.png` | Profil lokal `Penonton#204`, kartu `Kode Cadangan`, tab `Riwayat` terisi bingkai Episode 1 nyata, tab `Tersimpan` terisi `Sasaki to Pii-chan`. |
| **Provider & Dialog** | `cmp-16-provider.png`, `cmp-19-dialog-tambah-repo.png`, `cmp-20-sheet-filter.png` | Ke-7 provider seed (`Anichin`–`Samehadaku`) tampil aktif dengan switch netral; dialog `Tambah Repository` dan sheet `Saring Beranda` (termasuk daftar provider aktif) memakai tepi-ke-tepi netral. |
| **Pengaturan** | `cmp-17-pengaturan-utama.png`, `cmp-18-pengaturan-subtitle.png` | Tata letak kartu kelompok, switch netral, serta pratinjau Subtitle bergaris tepi tanpa blok latar hitam pekat sesuai specimen. |

### Selisih Jujur yang Ditemukan

1. **Kunci API TMDB kosong pada mesin uji (`BuildConfig.TMDB_API_KEY == ""`)**: panggilan jaringan ke `api.themoviedb.org` tidak dijalankan pada build lokal ini. Akibatnya:
   - Hero (`cmp-02`) dan Detail (`cmp-06`, `06b`) menampilkan mode fallback blur-fill `SmartBackdropImage` (bersama kartu poster `178×267` di Hero), alih-alih mode backdrop `original` lanskap tajam penuh;
   - Baris Pemeran, tombol `Trailer` TMDB, dan Lapisan 1 still episode tidak terisi dari server TMDB di emulator; logika pencocokan (`Sasaki to Pii-chan Season 2`, `Black Clover Season 2 (2026)`), pemisahan musim, dan `HomeAssembly` diverifikasi lewat unit test (`TmdbMatchTest`, `HomeAssemblyTest`).
2. **Bagian `Baru Ditambahkan` pada boot bersih pertama**: tidak dimunculkan karena belum ada selisih minimal 3 judul terhadap snapshot awal (`CatalogSnapshotStore`).
3. **Subtitel lunak pada stream episode yang diputar**: `Sasaki to Pii-chan` Ep. 1 dari `Otakudesu` memakai hardsub Indonesia dalam berkas video sehingga pratinjau style subtitle terverifikasi lewat `18-pengaturan-subtitle.png` sementara di pemutar tampak subtitle bawaan video (`10-pemutar-kontrol.png`).
4. **Sinopsis mentah dan tag tipe dari provider**: pada `Black Clover 2nd Season` (`06b-detail-black-clover.png`) masih tampil teks deskripsi bawaan HTML provider (mis. frasa `"download ... nonton"`), dan `Kuramanime` menampilkan lencana `FILM & SERIAL` sesuai manifest seed; keduanya berasal langsung dari data provider seed tanpa pemalsuan.
5. **Posisi tombol CTA bawah `Tambah Repository` sebelum digulir (`cmp-16-provider.png`)**: dengan daftar 7 provider seed, tombol `Tambah Repository` tepat berada di bawah pil navigasi mengambang sebelum pengguna menggulir sedikit ke bawah (sesudah digulir sedikit, tombol terlihat penuh dan dapat diketuk seperti di `19-dialog-tambah-repo.png`).
6. **Penandatanganan Rilis Lokal**: build rilis Gradle menghasilkan `app-ui/build/outputs/apk/standard/release/app-ui-standard-release-unsigned.apk`; hanya salinan sementara di luar repo yang ditandatangani keystore debug untuk pengujian emulator.

---

## 5. Hasil Pengujian dan Build Akhir

Seluruh pemeriksaan di bawah dijalankan ulang sesudah penyuntingan kode terakhir:

- Pencarian `#FF5C47` di `domain/src`, `provider-core/src`, `runtime-host/src`, `app-ui/src`: **0 kecocokan**.
- `:domain:test`: **17 berkas suite, 160 uji, 0 gagal, 0 error, 0 dilewati**.
- `:provider-core:test`: **3 berkas suite, 21 uji, 0 gagal, 0 error, 0 dilewati**.
- `:app-ui:testStandardDebugUnitTest`: **12 berkas suite, 75 uji, 0 gagal, 0 error, 0 dilewati**.
- Total uji unit JVM: **32 berkas suite, 256 uji, 0 gagal, 0 error, 0 dilewati**.
- `:app-ui:assembleStandardRelease` (R8 aktif): **BUILD SUCCESSFUL**, menghasilkan `app-ui/build/outputs/apk/standard/release/app-ui-standard-release-unsigned.apk` (`25.612.918` byte).
- Pemasangan bersih pada `movio-test` dengan 7 provider seed aktif: pemutaran video nyata (`Sasaki to Pii-chan` Episode 1), `EpisodeFrameStore` (`PixelCopy`) ke `MiniPlayerShell` & `Koleksi`, `LockedOverlay` auto-fade `3 detik` + sentuh ulang, `SmartBackdropImage` blur-fill pada Detail & `"Menyiapkan..."`, mozaik `Cari`, `Saring Beranda` 7 provider, dan pengguliran Beranda berjalan tanpa crash runtime.
