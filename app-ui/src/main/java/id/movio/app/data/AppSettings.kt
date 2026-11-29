package id.movio.app.data

import android.content.Context
import id.movio.domain.CatalogFilterState
import id.movio.domain.TitleKind

/**
 * Setelan katalog yang bertahan antar sesi: saklar konten dewasa (bawaan
 * tersembunyi) dan filter Beranda/Cari yang dipakai terakhir.
 */
object AppSettings {
    private const val FILE = "movio-settings"
    private const val KEY_SHOW_ADULT = "show_adult"
    private const val KEY_PLAYER_COACH_SEEN = "player_coach_seen"
    private const val KEY_FILTER_KIND = "filter_kind"
    private const val KEY_FILTER_LANGUAGE = "filter_language"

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
}
