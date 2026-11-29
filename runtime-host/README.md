# runtime-host

Runtime provider Movio, berjalan sebagai proses-proses di dalam aplikasi
yang sama (bukan aplikasi terpisah):

- `CompanionService` (proses utama) — server HTTP lokal `127.0.0.1:17890`
  bertoken. Tidak pernah memuat kode extension; semua pekerjaan extension
  diteruskan lewat Messenger ke proses host di bawah.
- `ExtHostService` (proses `:ext`) — host extension CloudStream `.cs3`
  (DexClassLoader) + extractor bawaan.
- `PyHostService` (proses `:py`) — runtime Python (Chaquopy) untuk addon
  Kodi.
- `JsHostService` (proses `:js`) — runtime JavaScript (QuickJS).

Matinya satu proses host tidak menjatuhkan UI: proses utama hanya kehilangan
jembatan Messenger-nya sampai Android menghidupkan ulang proses itu.

## Yang dibuat saat build

`Keys.kt` tidak ditulis tangan. Tugas Gradle `generateRuntimeKeys` (lihat
`build.gradle.kts`) membuatnya dari `keys-template/Keys.kt` dengan menanam:

- kunci publik dari keystore pengujian yang dibuat segar setiap build
  (keystore-nya tersimpan di `build/generated/runtimeKeys/poc.p12` dan
  dipakai harness pengujian untuk menandatangani plugin uji),
- pin SHA-256 dari `keys/pins.txt`,
- hibah jaringan/fixture dari `keys/grants.txt`,
- kunci publik per repository dari `keys/repo-keys.txt`.

Saklar bridge JS bawaan mati; nyalakan dengan `-PjsBridge=true`.

## Aset dan pustaka native (tidak ada di repo)

Dua direktori berikut diisi dari aset siap pakai proyek companion sebelum
build, dan sengaja diabaikan git karena ukurannya:

- `src/main/assets/` — aset Chaquopy (`chaquopy/`) + addon Kodi
  (`kodi-addons/`).
- `src/main/jniLibs/<abi>/` — pustaka native Chaquopy untuk `arm64-v8a` dan
  `x86_64`, plus `libmoviojs.so` (QuickJS) yang saat ini hanya tersedia
  untuk `x86_64` — di perangkat ARM bridge JS melaporkan dirinya tidak
  tersedia dan proses lain tidak terpengaruh.

## Pengujian

`tools/TestPlugin.kt` adalah plugin uji buatan sendiri yang dipakai harness
pengujian kompatibilitas untuk membangun `test-provider.cs3` bertanda tangan
kunci pengujian build berjalan.
