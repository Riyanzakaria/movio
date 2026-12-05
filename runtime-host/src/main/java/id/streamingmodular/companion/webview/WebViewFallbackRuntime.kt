package id.streamingmodular.companion.webview

import android.content.Context

/** Keadaan proses untuk fallback WebView, diisi ExtHostService saat proses
 *  :ext dibuat. Tanpa inisialisasi ini fallback tidak pernah menyala:
 *  loadExtractor berperilaku persis seperti sebelum fallback ada. Sekali
 *  WebView terbukti tidak bisa dibuat di perangkat ini, penanda nonaktif
 *  permanen dipasang supaya setiap panggilan berikutnya langsung menyerah
 *  tanpa mencoba ulang. */
object WebViewFallbackRuntime {
    @Volatile
    var appContext: Context? = null
        private set

    @Volatile
    var disabledPermanently: Boolean = false

    @Volatile
    internal var dataDirectorySuffixApplied: Boolean = false

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun isAvailable(): Boolean = appContext != null && !disabledPermanently
}
