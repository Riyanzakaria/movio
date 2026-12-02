# 68 — Implementasi Ulang Desain Sapuan Netral + Lapisan TMDB

Tanggal: 2 Desember 2026.  
Branch: `paket-desain-tmdb` dari basis `perluasan-seed` (`885b126`). Tidak ada `git push` ke mana pun.  
Catatan lokasi dokumen: repositori `docs` proyek terpisah tidak tersedia di mesin ini, sehingga catatan paket ini disimpan di dalam repo kode pada [android-app/docs/68-implementasi-desain-tmdb-ulang.md](docs/68-implementasi-desain-tmdb-ulang.md).  
Bukti tangkapan layar dan rekaman gulir Beranda disimpan di luar repo Git pada `../bukti-emulator/` (bersifat lokal di pohon `movio-agy-impl`).

---

## 1. Masalah yang Diperbaiki dan Keputusan Arsitektur

Implementasi sebelumnya pada cabang lama ditinggalkan dan dikerjakan ulang dari `perluasan-seed` (`885b126`) dengan membenahi tiga akar masalah utama:

1. **Pantulan dan jepret-balik saat menggulir Beranda**  
   `SharedTransitionLayout`, `LocalSharedTransitionScope`, `LocalAnimatedVisibilityScope`, `SubcomposeAsyncImage`, dan umpan balik rasio dinamis `onPosterRatio` dihapus total (`MotionSupport.kt`, `MovioApp.kt`, `PosterCard.kt`). Setiap kartu memakai ukuran tetap (`2:3` untuk potret, `16:9` untuk episode/lanskap, dan `96×144` pada slot Top 10), dengan `rememberAsyncImagePainter` di atas `PosterMachineView` tanpa memicu pengukuran ulang daftar vertikal saat gambar masuk atau gagal.
2. **Kilatan status kosong prematur pada pemasangan bersih**  
   `MainActivity.kt` kini menjalankan `BootstrapRunner.prepare(applicationContext)` secara sinkron sebelum komposisi frame pertama sehingga `BootstrapRunner.settled` bernilai `false` sampai bootstrap 7 provider seed selesai (bahkan sebelum runtime helper selesai menyala). `BerandaScreen` (`Screens.kt`) menampilkan kerangka muat tenang selama bootstrap belum tuntas alih-alih menampilkan layar kosong "Belum ada sumber tontonan".
3. **Keterbatasan kedalaman rail Beranda dan pemetaan genre**  
   `ExtManager.kt` (`getMainPage`) diperluas untuk mengambil hingga 6 halaman awal setiap provider aktif secara paralel (`supervisorScope`, batas waktu `14_000 ms` per panggilan; atau hingga 3 halaman berurutan dengan batas waktu `10_000 ms` bagi provider dengan `sequentialMainPage`), serta mengekspor `tags` → `genres`, `posterUrl`, `backgroundPosterUrl`, `score`, `actors`, dan `EpisodeData.posterUrl`. Di sisi domain, `HomeAssembly.kt` merakit rail kurasi (`Lanjutkan Menonton`, `Sedang Tren`, `Top 10 Hari Ini`, `Rilis Terbaru`, `Episode Terbaru`, `Baru Ditambahkan`, `Sedang Tayang`, `<Jenis> Terlaris`, `Genre: <Nama>`) dan semua rail provider tanpa label merek provider di judul kartu, dengan aturan kuota keluarga d.5 (maksimal 5 kemunculan katalog total, `COMBINED ≤ 2`, `GENRE ≤ 2`, `KIND ≤ 1`, `PROVIDER ≤ 1`) tanpa memotong rail kurasi di hilir.

---

## 2. Ringkasan Komponen yang Dibangun Ulang

- **Fondasi Desain Netral (`MovioTokens.kt`, `Type.kt`, `Theme.kt`, `NavIcons.kt`, `SapuanStyle.kt`)**: seluruh palet memakai warna gelap netral (`#0A0A0E`, `#121218`, `#17171F`, `#1D1D26`, aksen putih `#F4F4F6`, pil aktif `#EDEDF2`, merah bata `#9E3D34` khusus aksi destruktif). Aksen oranye lama `#FF5C47` dihapus menyeluruh (`0` kecocokan di seluruh modul sumber Kotlin dan XML). Semua ikon dibuat manual lewat vektor 24×24 (`NavIcons.kt`), termasuk roda gigi 6 gigi (`SettingsIcon`) dan ikon filter potong tengah (`TuneIcon`). Seluruh dialog dan bottom sheet disatukan lewat `SapuanDialog` dan `SapuanSheet` dengan pengaturan `decorFitsSystemWindows = false` (`ConfigureEdgeToEdgeDialog`) agar scrim modal dan dasar sheet menutup penuh hingga tepi bilah navigasi isyarat bawah.
- **Beranda (`Screens.kt`, `PosterCard.kt`, `FilterSheet.kt`, `MiniPlayerShell.kt`)**: Hero Referensi B (`178×267` potret di tengah atas judul `36.sp` maks 2 baris, metadata pemisah `•`, tombol putih `Putar`, lingkaran `Simpan`, titik indikator multi-halaman tanpa auto-slide). Header `M + Beranda + Pengaturan` dan ChipBar (`Semua`, `Anime`, `Donghua`, `Film`, `Serial`, `Drama Asia`, `Kartun`, tombol saring) menyatu ke `#0A0A0E` setelah gulir melewati ±70% tinggi Hero. Pil navigasi mengambang (`Beranda`, `Cari`, `Koleksi`, `Provider`) beserta `MiniPlayerShell` hanya tampil di 4 tab utama dan disembunyikan total di seluruh sub-halaman (`Detail`, `Pengaturan`, `Kode Cadangan`, dan seterusnya). `Top 10 Hari Ini` hanya muncul bila tepat 10 judul memenuhi syarat, dengan angka bernilai garis luar `#43434F` ukuran `96.sp`. `Baru Ditambahkan` hanya muncul setelah `CatalogSnapshotStore` mencatat selisih minimal 3 judul terhadap snapshot katalog sebelumnya. `PosterMachineView` menyembunyikan baris metadata kosong `"· 0"` saat genre maupun tahun belum terisi.
- **Detail (`DetailScreen.kt`)**: backdrop adaptif ~65% tinggi panggung dengan gradasi lembut, klaster jangkar (`32.sp`, maks 4 genre bahasa Indonesia lewat `GenreNormalizer`, `Putar`, tombol `Trailer` bersyarat saat kunci YouTube TMDB tersedia, tombol `•••` Ø50), metadata rata kiri (`★ koma-desimal`, tahun, lencana kualitas `HD`, jumlah episode) plus fakta subtitle tanpa baris sutradara, sinopsis dapat diluaskan, baris Pemeran bersyarat, dan daftar `Episode N` bersih memakai `EpisodeCoverChain` 5 lapis (still TMDB → tangkapan lokal `EpisodeFrameStore` via `PixelCopy` saat pemutaran → `ep.posterUrl` → `seriesPosterUrl` → `PosterMachine`). `Pilih Sumber` hanya berada di dalam sheet `•••`.
- **Cari & Mozaik Kategori (`CariScreen.kt`, `SapuanLogic.kt`, `GenreNormalizer.kt`)**: bilah cari pil, saran ketik maks 6 baris (pembersihan tag rilis seperti `[BATCH]` di `HomeTitleNormalizer`), riwayat pencarian lokal `Terakhir Dicari`, cip jenis kategori, serta kisi 2 kolom ubin kategori tinggi `84.dp` dengan mosaik 3 strip vertikal (`2:3`) dari genre provider + hint TMDB persisten.
- **Koleksi, Provider, Pengaturan, dan Subtitle (`KoleksiScreen.kt`, `ProviderCorner.kt`, `ProviderDialogs.kt`, `PengaturanScreen.kt`, `AppSettings.kt`, `PlayerControls.kt`, `PlayerScreen.kt`)**: Koleksi 2 tab bersih (`Riwayat`, `Tersimpan`) disertai kartu profil lokal (`Kode Cadangan`). Provider dengan grup bawaan `Movio Seed` yang dapat dilipat dan switch netral `SapuanSwitch`. Pengaturan Subtitle menyimpan ukuran teks (`KECIL`, `SEDANG`, `BESAR`), bahasa utama, dan hidup/mati otomatis, menampilkan pratinjau langsung bergaris tepi tanpa kotak latar hitam pekat, dan terhubung langsung ke `PlayerView.SubtitleView` pada `PlayerScreen`.
- **Lapisan TMDB (`TmdbRepository.kt`, `TmdbMatch.kt`, `app-ui/build.gradle.kts`)**: hanya berperan sebagai lapisan tampilan (metadata/backdrop/pemeran/trailer/still episode + pengisian genre `Cari`); pemutaran dan sumber tetap sepenuhnya dari provider aktif. `BuildConfig.TMDB_API_KEY` dibaca dari properti Gradle atau variabel lingkungan di luar repo dengan fallback string kosong `""`.

---

## 3. Perbandingan Specimen HTML vs Hasil Emulator dan Daftar Selisih

Pengujian langsung dilakukan pada AVD `movio-test` (`1080×2400`, 420 dpi, pemasangan bersih APK kandidat jalur release yang ditandatangani terpisah di berkas bench dengan keystore debug, `pm clear`, 7 provider seed aktif: Anichin, BUDI, Dubbindo, Kawanfilm, Kuramanime, Otakudesu, Samehadaku):

| Permukaan | Acuan Specimen | Penilaian & Bukti Emulator |
|---|---|---|
| **Beranda Atas & Gulir** | `specimen.html` | **Cocok struktur & ritme**: Hero Referensi B, sticky header + chipbar solid, rail `Sedang Tren`, `Top 10 Hari Ini` tepat 10 judul, `Rilis Terbaru`, `Episode Terbaru` 16:9 tap-to-play, `Sedang Tayang`, `<Jenis> Terlaris` (`Anime`, `Donghua`, `Film`, `Serial`), dan beberapa rail `Genre:` bahasa Indonesia (`Aksi`, `Petualangan`, `Komedi`, `Animasi`, `Drama`, `Iblis`). Mini-player (`MiniPlayerShell`) tampil tepat di atas pill navigasi mengambang setelah pemutaran video nyata (`21-miniplayer-beranda.png`). Guliran penuh dalam `beranda-scroll.mp4` berjalan mulus turun-naik tanpa pantulan (`02-beranda-atas.png`, `03-beranda-tengah.png`, `04-beranda-terlaris.png`, `05-beranda-genre.png`). |
| **Detail** | `specimen-detail.html` | **Cocok kerangka & interaksi**: panggung backdrop adaptif, judul `32.sp`, maks 4 genre Indonesia, tombol `Putar` + `•••` Ø50, tanpa blok sumber di badan dan tanpa baris sutradara, sinopsis 4 baris diluaskan, sheet `Pilih Sumber` hanya di `•••`, pil navigasi bawah tersembunyi (`06-detail-atas.png`, `07-detail-episode.png`, `08-detail-sheet.png`, `09-detail-sumber.png`). |
| **Cari** | `specimen-cari.html` | **Cocok mozaik & hasil**: pil cari, saran ketik bersih, kisi 2 kolom ubin kategori mozaik 3 poster tinggi `84.dp` (`Aksi`, `Petualangan`, `Komedi`, `Animasi`, `Drama`, `Iblis`), dan kisi hasil 3 kolom tanpa label sumber ekstra (`11-cari-mosaik.png`, `12-cari-saran.png`, `13-cari-hasil.png`). |
| **Koleksi** | `specimen-koleksi.html` | **Cocok penuh**: kartu profil + `Kode Cadangan`, pemilih 2 tab `Riwayat` dan `Tersimpan`, baris riwayat 16:9 berjam posisi dan kisi tersimpan 3 kolom terisi nyata sesudah aksi simpan & putar (`14-koleksi-riwayat.png`, `15-koleksi-tersimpan.png`). |
| **Provider** | `specimen-provider.html` | **Cocok penuh**: grup `Movio Seed` (`7/7`), seluruh switch netral putih/abu-abu, CTA pill penuh `Tambah Repository`, serta sheet dan dialog selaras (`16-provider.png`, `19-dialog-tambah-repo.png`). |
| **Pengaturan** | `specimen-pengaturan.html` | **Cocok penuh**: kartu kelompok, switch netral, Pengaturan Subtitle dengan kontrol ukuran `Kecil / Sedang / Besar` dan pratinjau teks putih bergaris tepi tanpa blok hitam, Tanpa atribusi TMDB bila kunci kosong (`17-pengaturan-utama.png`, `18-pengaturan-subtitle.png`). |
| **Dialog & Bottom Sheet** | `specimen-dialog.html` | **Cocok setelah perbaikan tepi-ke-tepi**: `SapuanDialog` dan `SapuanSheet` memakai scrim gelap menyeluruh, radius `20.dp`, batas `#2A2A35`, tombol pil `50.dp`, dan mengisi sampai di bawah bilah navigasi isyarat (`08-detail-sheet.png`, `19-dialog-tambah-repo.png`, `20-sheet-filter.png`). |

### Selisih Jujur yang Ditemukan

1. **Kunci API TMDB tidak tersedia di mesin ini (`BuildConfig.TMDB_API_KEY = ""`)**:  
   `TmdbRepository.isAvailable()` mengembalikan `false` dan tidak mengirim permintaan jaringan TMDB. Akibatnya pada hasil emulator:
   - Lapisan Pemeran (avatar TMDB) tidak tampil pada Detail maupun tombol `Trailer` bersyarat.
   - Sampul episode (`Detail`) jatuh dengan aman ke Lapisan 2 (`EpisodeFrameStore` `PixelCopy` bila sempat diputar minimal ~5 detik pada bingkai aktif) atau Lapisan 4 (`seriesPosterUrl`) alih-alih still episode TMDB Lapisan 1 (`EpisodeCoverChain`).
   - Atribusi TMDB di halaman `Tentang Movio` tidak ditampilkan sesuai aturan tampilan bersyarat saat fitur TMDB nonaktif.
   - Pencocokan (`TmdbMatcher`), pemisahan musim/episode (`TmdbSeasonExtractor`), rantai sampul 5 lapis (`EpisodeCoverChain`), serta fallback gracefully saat kunci kosong diverifikasi di unit test (`TmdbMatchTest`).
2. **Bagian `Baru Ditambahkan` tidak muncul pada boot bersih pertama**:  
   Sesuai aturan kejujuran snapshot (`CatalogSnapshotStore`), bagian `Baru Ditambahkan` baru dibangun jika ada selisih minimal 3 judul baru dibanding snapshot sesi sebelumnya; instalasi bersih menyimpan snapshot awal tanpa memalsukan isi rail.
3. **Subtitel eksternal tidak terpicu pada stream sumber yang diuji di emulator**:  
   Pengaturan subtitel (`Kecil / Sedang / Besar`, bahasa utama, garis tepi tanpa kotak hitam) terlihat utuh di pratinjau `Pengaturan → Subtitle` dan terpasang pada `PlayerView.SubtitleView` di `PlayerScreen`, namun judul donghua/anime Indonesia yang diputar di emulator (`Shrouding the Heavens`, `Sora wa Akai Kawa no Hotori`) tidak menyediakan trek softsub `.srt`/`.vtt` terpisah sehingga rendering teks subtitel aktif di atas video tidak ikut tercapture langsung saat pemutaran berlangsung (terbatas pada kontrol pemutar dan `PixelCopy` `EpisodeFrameStore` ke thumbnail `MiniPlayerShell`).
4. **Tekstur grain 5% pada `PosterMachineView` ditiadakan**:  
   Sesuai dokumentasi di `PosterMachineView.kt`, noise grain SVG `feTurbulence` dari specimen HTML tidak digambar ulang di Compose; dua cincin busur, gradasi diagonal, pita cahaya diagonal, dan scrim bawah digambar persis sama.
5. **Kontras ikon bilah status pada ~1,2 detik awal boot dingin**:  
   Selama jendela splash sistem Android belum selesai menutup (`01-beranda-cold-boot.png`), ikon status sistem tampak gelap ~1,2 detik pertama sebelum `WindowInsetsControllerCompat` mengambil alih penuh menjadi ikon putih di seluruh layar aplikasi (`02-beranda-atas.png` dan seterusnya).
6. **Penandatanganan Rilis di Mesin Ini**:  
   Berkas properti keystore rilis di luar repo tidak tersedia pada lingkungan ini, sehingga build rilis Gradle menghasilkan APK jalur release dengan R8 aktif dalam bentuk belum ditandatangani (`app-ui/build/outputs/apk/standard/release/app-ui-standard-release-unsigned.apk`). Untuk pemasangan emulator bangku saja, salinan terpisah diselaraskan dengan `zipalign` dan ditandatangani dengan keystore debug lokal tanpa menyentuh konfigurasi build rilis.

---

## 4. Hasil Pengujian dan Build Akhir

Seluruh pemeriksaan di bawah dijalankan ulang sesudah penyuntingan kode terakhir:

- Pencarian `#FF5C47` di `domain/src`, `provider-core/src`, `runtime-host/src`, `app-ui/src`: **0 kecocokan**.
- `:domain:test`: **17 berkas suite, 154 uji, 0 gagal, 0 error, 0 dilewati**.
- `:provider-core:test`: **3 berkas suite, 21 uji, 0 gagal, 0 error, 0 dilewati**.
- `:app-ui:testStandardDebugUnitTest`: **12 berkas suite, 75 uji, 0 gagal, 0 error, 0 dilewati**.
- Total uji unit JVM: **32 berkas suite, 250 uji, 0 gagal, 0 error, 0 dilewati**.
- `:app-ui:assembleStandardRelease` (R8 aktif `minifyStandardReleaseWithR8` + `lintVitalStandardRelease`): **BUILD SUCCESSFUL**, menghasilkan `app-ui/build/outputs/apk/standard/release/app-ui-standard-release-unsigned.apk` (`25.600.354` byte).
- Pemasangan bersih pada `movio-test` dengan 7 provider seed (`Anichin`, `BUDI`, `Dubbindo`, `Kawanfilm`, `Kuramanime`, `Otakudesu`, `Samehadaku`): pemutaran video nyata (`Shrouding the Heavens`), `EpisodeFrameStore` via `PixelCopy` ke thumbnail `MiniPlayerShell`, pemuatan seluruh 6 provider aktif paralel di `ExtManager`, `Koleksi` (`Riwayat` dan `Tersimpan`), dan `Cari` mozaik berjalan tanpa crash runtime.
