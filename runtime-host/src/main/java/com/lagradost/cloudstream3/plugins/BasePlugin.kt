package com.lagradost.cloudstream3.plugins

import com.lagradost.api.Log
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.syncproviders.SyncAPI
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.extractorApis

const val PLUGIN_TAG = "PluginInstance"

/**
 * Padanan plugins.BasePlugin di library CloudStream: plugin menumpang di sini,
 * load() dipanggil companion, registerMainAPI mendaftarkan provider ke APIHolder host.
 */
abstract class BasePlugin {

    fun registerMainAPI(element: MainAPI) {
        Log.i(PLUGIN_TAG, "Adding ${element.name} (${element.mainUrl}) MainAPI")
        element.sourcePlugin = this.filename
        APIHolder.allProviders.add(element)
        APIHolder.addPluginMapping(element)
    }

    fun registerSyncAPI(element: SyncAPI) {
        Log.i("BasePlugin", "Mendaftarkan SyncAPI ${element.name} dari $filename")
        element.sourcePlugin = filename
        APIHolder.allSyncApis.add(element)
    }

    fun registerExtractorAPI(element: ExtractorApi) {
        Log.i(PLUGIN_TAG, "Adding ${element.name} (${element.mainUrl}) ExtractorApi")
        element.sourcePlugin = this.filename
        extractorApis.add(element)
    }

    // Penyimpanan data per plugin (padanan loadData/saveData upstream): berkas JSON di
    // filesDir/plugin-data/<plugin>/<key>.json milik companion — terisolasi antar plugin.
    @PublishedApi
    internal fun dataFile(key: String): java.io.File {
        val ctx = com.lagradost.cloudstream3.HostContextHolder.appContext
            ?: throw IllegalStateException("Konteks host belum diisi companion")
        val owner = (filename ?: this.javaClass.name).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = java.io.File(ctx.filesDir, "plugin-data/$owner").apply { mkdirs() }
        return java.io.File(dir, key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json")
    }

    fun saveData(key: String, data: Any?) {
        if (data == null) { removeData(key); return }
        // Simpan sebagai literal JSON yang sah (toJsonLiteral) agar loadData roundtrip untuk
        // semua tipe — toJson() upstream mengembalikan String mentah tanpa kutip bila datanya String.
        dataFile(key).writeText(with(com.lagradost.cloudstream3.utils.AppUtils) { data.toJsonLiteral() })
    }

    inline fun <reified T> loadData(key: String): T? {
        val f = dataFile(key)
        if (!f.exists()) return null
        return com.lagradost.cloudstream3.utils.AppUtils.tryParseJson(f.readText())
    }

    fun removeData(key: String) { dataFile(key).delete() }

    @Throws(Throwable::class)
    open fun beforeUnload() {
    }

    @Throws(Throwable::class)
    open fun load() {
    }

    var filename: String? = null

    class Manifest {
        var name: String? = null
        var pluginClassName: String? = null
        var requiresResources: Boolean = false
        var version: Int? = null
    }
}
