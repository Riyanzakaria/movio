# Movio — aturan R8 untuk build rilis (lihat dok. 65 untuk alasan lengkap).
# Prinsipnya: yang namanya adalah kontrak runtime TIDAK diganti namanya;
# sisanya bebas disusutkan/diobfuskasi R8.

# 1) Permukaan API CloudStream adalah kontrak publik proyek: plugin .cs3
#    adalah DEX eksternal yang tertaut ke nama-nama ini saat runtime, dan
#    pemetaan JSON di dalamnya (Jackson di AppUtils, Json kotlinx di
#    MainAPI) bekerja lewat refleksi atas model-modelnya. Ganti nama di
#    sini = semua plugin rusak. Cakupannya SELURUH pohon com.lagradost
#    (cloudstream3 + api + nicehttp): tipe yang muncul di tanda tangan
#    metode API — mis. nicehttp.Requests sebagai nilai kembali
#    MainActivityKt.getApp() — ikut kontrak; mengganti namanya saja
#    sudah memutus tautan plugin (NoSuchMethodError, bukti dok. 65).
-keep class com.lagradost.** { *; }

# 2) Paket jembatan runtime host: kelas-kelasnya dipanggil menurut nama
#    dari JNI (movio_js.c mencari JsNative/JsHostBridge + hostCall lewat
#    GetMethodID), dari manifes (layanan proses :ext/:js/:py), dan dari
#    lapisan Python Chaquopy. Seluruh paket dipertahankan namanya.
-keep class id.streamingmodular.companion.** { *; }

# 2b) Permukaan pustaka bersama untuk plugin: plugin DEX tertaut ke
#     pustaka host lewat classloader induk, jadi kelas yang tidak dipakai
#     kode host sendiri tetap harus ADA dengan nama aslinya — R8 yang
#     menyusutkannya membuat plugin gagal muat (bukti bangku dok. 65:
#     ClassNotFoundException: kotlin.collections.SetsKt). Himpunan ini
#     adalah permukaan standar host plugin CloudStream, diukur dari
#     rujukan DEX keenam plugin seed (kotlin.*, kotlinx.coroutines,
#     jsoup) ditambah tumpukan jaringan/JSON yang disediakan API host
#     untuk plugin (okhttp/okio, Jackson, kotlinx-serialization).
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }
-keep class com.fasterxml.jackson.** { *; }

# 3) Atribut yang dibutuhkan refleksi & anotasi (Jackson, kotlinx,
#    Chaquopy) agar pemetaan tidak kehilangan tanda tangan generik.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations

# 4) Pola baku: values()/valueOf() enum dipanggil reflektif oleh berbagai
#    pustaka pemetaan.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# 5) Jackson membawa dukungan opsional java.beans (API desktop) yang
#    tidak ada di Android dan tidak pernah terpakai di platform ini;
#    R8 menyarankan dua dontwarn ini sendiri (missing_rules.txt).
-dontwarn java.beans.ConstructorProperties
-dontwarn java.beans.Transient
