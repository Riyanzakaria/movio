package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * Padanan plugins.Plugin di library CloudStream: kelas dasar yang dipakai mayoritas
 * plugin pihak ketiga modern (mayoritas plugin uji memperluas kelas ini,
 * bukan BasePlugin). Plugin menimpa load(context) untuk mendaftarkan provider-nya;
 * companion memanggil varian Context untuk instance Plugin (lihat ExtManager).
 */
abstract class Plugin : BasePlugin() {

    var resources: Resources? = null

    /** Callback pengaturan plugin (padanan Plugin.setOpenSettings di library resmi).
     *  Runtime ini tidak memiliki UI pengaturan; callback disimpan apa adanya. */
    var openSettingsCallback: ((Any?) -> Unit)? = null

    fun setOpenSettings(openSettings: (Any?) -> Unit) {
        this.openSettingsCallback = openSettings
    }

    @Throws(Throwable::class)
    open fun load(context: Context) {
        load()
    }
}
