package id.movio.app.data

import android.content.Context
import id.movio.domain.CatalogFilterState
import id.movio.domain.TitleKind

/**
 * Setelan katalog yang bertahan antar sesi: saklar konten dewasa (bawaan
 * tersembunyi), filter Beranda/Cari yang dipakai terakhir, dan riwayat
 * pencarian terakhir pengguna.
 */
object AppSettings {
    private const val FILE = "movio-settings"
    private const val KEY_SHOW_ADULT = "show_adult"
    private const val KEY_PLAYER_COACH_SEEN = "player_coach_seen"
    private const val KEY_FILTER_KIND = "filter_kind"
    private const val KEY_FILTER_LANGUAGE = "filter_language"
    private const val KEY_SEARCH_HISTORY = "search_history"

    /** Batas riwayat pencarian: cukup untuk layar Cari, tidak menumpuk. */
    private const val SEARCH_HISTORY_MAX = 8
    private const val SEARCH_HISTORY_SEPARATOR = "\n"

    fun showAdult(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_ADULT, false)

    fun setShowAdult(context: Context, value: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW_ADULT, value).apply()
    }

    /** Coach mark gesture pemutar hanya tampil pada putar pertama. */
    fun playerCoachSeen(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_PLAYER_COACH_SEEN, false)

    fun setPlayerCoachSeen(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_PLAYER_COACH_SEEN, true).apply()
    }

    fun filter(context: Context): CatalogFilterState {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val kind = prefs.getString(KEY_FILTER_KIND, null)?.let {
            try {
                TitleKind.valueOf(it)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        return CatalogFilterState(
            kind = kind,
            language = prefs.getString(KEY_FILTER_LANGUAGE, null),
            showAdult = prefs.getBoolean(KEY_SHOW_ADULT, false),
        )
    }

    fun saveFilter(context: Context, filter: CatalogFilterState) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_FILTER_KIND, filter.kind?.name)
            .putString(KEY_FILTER_LANGUAGE, filter.language)
            .apply()
    }

    /**
     * Riwayat pencarian yang benar-benar dijalankan pengguna, terbaru
     * dulu, tersimpan sebagai satu string berpenyekat baris (pola
     * penyimpanan yang sama dengan setelan lain di berkas ini).
     */
    fun searchHistory(context: Context): List<String> =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_SEARCH_HISTORY, null)
            ?.split(SEARCH_HISTORY_SEPARATOR)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    /** Catat satu pencarian: duplikat (abaikan kapital) diganti yang terbaru. */
    fun addSearchHistory(context: Context, query: String) {
        val cleaned = query.trim().replace(SEARCH_HISTORY_SEPARATOR, " ")
        if (cleaned.isEmpty()) return
        val updated = (listOf(cleaned) + searchHistory(context)
            .filterNot { it.equals(cleaned, ignoreCase = true) })
            .take(SEARCH_HISTORY_MAX)
        saveSearchHistory(context, updated)
    }

    /** Hapus satu entri riwayat (abaikan kapital). */
    fun removeSearchHistory(context: Context, query: String) {
        saveSearchHistory(
            context,
            searchHistory(context).filterNot { it.equals(query.trim(), ignoreCase = true) },
        )
    }

    /** Bersihkan seluruh riwayat pencarian. */
    fun clearSearchHistory(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .remove(KEY_SEARCH_HISTORY)
            .apply()
    }

    private fun saveSearchHistory(context: Context, entries: List<String>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_SEARCH_HISTORY, entries.joinToString(SEARCH_HISTORY_SEPARATOR))
            .apply()
    }
}
