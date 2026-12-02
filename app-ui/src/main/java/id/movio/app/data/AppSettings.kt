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
    private const val KEY_HIDDEN_PROVIDERS = "hidden_providers"
    private const val KEY_SEARCH_HISTORY = "search_history"
    private const val KEY_SUBTITLE_ENABLED = "subtitle_enabled"
    private const val KEY_SUBTITLE_LANG = "subtitle_lang"
    private const val KEY_SUBTITLE_SIZE = "subtitle_size"

    /** Naik setiap kali setelan penting (mis. gaya/bahasa subtitle) diubah pengguna. */
    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    enum class SubtitleTextSize(val label: String, val scale: Float) {
        KECIL("Kecil", 0.85f),
        SEDANG("Sedang", 1.0f),
        BESAR("Besar", 1.25f),
    }

    data class SubtitlePreferences(
        val enabled: Boolean = true,
        val language: String = "Indonesia",
        val size: SubtitleTextSize = SubtitleTextSize.SEDANG,
        val noBackground: Boolean = true,
    )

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
        val hiddenProviders = prefs.getStringSet(KEY_HIDDEN_PROVIDERS, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
        return CatalogFilterState(
            kind = kind,
            language = prefs.getString(KEY_FILTER_LANGUAGE, null),
            showAdult = prefs.getBoolean(KEY_SHOW_ADULT, false),
            hiddenHomeProviderIds = hiddenProviders,
        )
    }

    fun saveFilter(context: Context, filter: CatalogFilterState) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_FILTER_KIND, filter.kind?.name)
            .putString(KEY_FILTER_LANGUAGE, filter.language)
            .putStringSet(KEY_HIDDEN_PROVIDERS, filter.hiddenHomeProviderIds.toSet())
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

    fun subtitlePreferences(context: Context): SubtitlePreferences {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val sizeRaw = prefs.getString(KEY_SUBTITLE_SIZE, SubtitleTextSize.SEDANG.name)
        val size = SubtitleTextSize.entries.firstOrNull { it.name == sizeRaw } ?: SubtitleTextSize.SEDANG
        return SubtitlePreferences(
            enabled = prefs.getBoolean(KEY_SUBTITLE_ENABLED, true),
            language = prefs.getString(KEY_SUBTITLE_LANG, "Indonesia") ?: "Indonesia",
            size = size,
            noBackground = true,
        )
    }

    fun setSubtitleEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_SUBTITLE_ENABLED, enabled)
            .apply()
        _version.value += 1
    }

    fun setSubtitleLanguage(context: Context, language: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_SUBTITLE_LANG, language)
            .apply()
        _version.value += 1
    }

    fun setSubtitleSize(context: Context, size: SubtitleTextSize) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_SUBTITLE_SIZE, size.name)
            .apply()
        _version.value += 1
    }
}
