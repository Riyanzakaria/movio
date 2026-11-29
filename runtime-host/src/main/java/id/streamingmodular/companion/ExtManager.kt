package id.streamingmodular.companion

import android.content.Context
import com.lagradost.cloudstream3.*
import dalvik.system.DexClassLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.zip.ZipFile

/** Berjalan HANYA di proses :ext. Mengimpor, memverifikasi, memuat, dan memanggil extension .cs3. */
class ExtManager(private val ctx: Context) {
    data class ProviderEntry(val id: String, val api: MainAPI, val manifest: JSONObject, val networkAllowlist: Set<String>, val fixtureBase: String = "", val fixtureScope: String = "")
    data class SyncEntry(val id: String, val api: com.lagradost.cloudstream3.syncproviders.SyncAPI, val networkAllowlist: Set<String>)

    /** Rewriter fixture: URL http/https ke host mana pun (kecuali host fixture sendiri)
     *  dipetakan ke <base>/<scope><path><query> — path dipertahankan agar struktur
     *  rute plugin tetap utuh. Hanya aktif selama panggilan provider berhibah fixture. */
    private fun fixtureRewriter(base: String, scope: String): (String) -> String? = { url ->
        try {
            val u = java.net.URI(url)
            val scheme = u.scheme?.lowercase()
            if ((scheme == "http" || scheme == "https") && u.host != null && !u.host.equals("10.0.2.2", true)) {
                val path = u.rawPath ?: ""
                val q = if (u.rawQuery != null) "?${u.rawQuery}" else ""
                "$base/$scope$path$q"
            } else null
        } catch (e: Exception) { null }
    }

    private fun armFixture(grant: Keys.GrantSpec?) {
        if (grant != null && grant.fixtureBase.isNotEmpty())
            com.lagradost.cloudstream3.NetworkGate.rewriter = fixtureRewriter(grant.fixtureBase, grant.fixtureScope)
    }
    private val syncProviders = java.util.concurrent.ConcurrentHashMap<String, SyncEntry>()
    val providers = java.util.concurrent.ConcurrentHashMap<String, ProviderEntry>()

    private fun fail(report: JSONObject, code: String, msg: String): JSONObject =
        report.put("ok", false).put("errorCode", code).put("error", msg)

    fun importCs3(file: File, expectedSha256: String?, repoId: String? = null): JSONObject {
        val report = JSONObject()
        val bytes = file.readBytes()
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        report.put("sha256", sha)
        if (expectedSha256 != null && !sha.equals(expectedSha256, true))
            return fail(report, Err.SHA_MISMATCH, "SHA-256 tidak cocok dengan yang diharapkan")

        try { ZipFile(file).use { zip ->
            val manifestEntry = zip.getEntry("manifest.json") ?: return fail(report, Err.BAD_PACKAGE, "manifest.json hilang")
            val dexEntry = zip.getEntry("classes.dex") ?: return fail(report, Err.BAD_PACKAGE, "classes.dex hilang")
            val manifestBytes = zip.getInputStream(manifestEntry).readBytes()
            val dexBytes = zip.getInputStream(dexEntry).readBytes()
            if (dexBytes.size < 8 || String(dexBytes, 0, 3, Charsets.US_ASCII) != "dex")
                return fail(report, Err.BAD_PACKAGE, "classes.dex tidak memiliki magic DEX")
            val manifest = JSONObject(String(manifestBytes))
            report.put("manifest", manifest)

            // 1) Kepercayaan: (a) tanda tangan RSA plugin.sig atas (manifest || dex), ATAU
            //    (b) pin SHA-256 build yang sudah direview manual (Keys.PINNED_SHA256).
            //    Ekosistem CloudStream tidak menandatangani plugin, jadi (b) adalah jangkar
            //    untuk build spesifik hasil review — bukan penerimaan repo secara umum.
            //    Jalur skala: bila pemanggil menyebut repoId, tanda tangan WAJIB
            //    lolos kunci publik repository itu (Keys.REPO_KEYS, ditanam saat build
            //    dari repo-keys.txt) — kunci baseline tidak diterima untuk repo bernama,
            //    dan repo yang kuncinya belum ditanam ditolak tertutup (REPO_KEY_UNKNOWN).
            val sigEntry = zip.getEntry("META-INF/plugin.sig")
            if (sigEntry != null) {
                val sigBytes = Base64.getDecoder().decode(String(zip.getInputStream(sigEntry).readBytes()).trim())
                val keyB64: String
                val mode: String
                if (repoId != null) {
                    keyB64 = Keys.REPO_KEYS[repoId]
                        ?: return fail(report, Err.REPO_KEY_UNKNOWN, "Repository tidak dikenal: $repoId (kunci publiknya belum ditanam di companion)")
                    mode = "signature-repo"
                } else {
                    keyB64 = Keys.PLUGIN_PUBKEY_B64
                    mode = "signature"
                }
                val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(keyB64)))
                val verifier = Signature.getInstance("SHA256withRSA").apply { initVerify(pub); update(manifestBytes); update(dexBytes) }
                if (!verifier.verify(sigBytes)) return fail(report, Err.SIGNATURE_INVALID, "Tanda tangan tidak valid")
                report.put("signatureOk", true).put("trustMode", mode)
                if (repoId != null) report.put("repoId", repoId)
            } else if (sha in Keys.PINNED_SHA256) {
                report.put("signatureOk", false).put("pinOk", true).put("trustMode", "sha256-pin")
            } else {
                return fail(report, Err.UNTRUSTED, "Tidak ada jangkar kepercayaan: plugin.sig hilang dan SHA-256 tidak ada di pin hasil review")
            }

            // 2) Dependensi: format "hostApi:>=N" — satu-satunya dependensi runtime subset v1.
            val deps = manifest.optJSONArray("dependencies") ?: JSONArray()
            for (i in 0 until deps.length()) {
                val d = deps.getString(i)
                if (d.startsWith("hostApi:>=")) {
                    if (d.removePrefix("hostApi:>=").toInt() > Keys.HOST_API_VERSION)
                        return fail(report, Err.DEPENDENCY_UNMET, "Dependensi tidak terpenuhi: $d (host v${Keys.HOST_API_VERSION})")
                } else return fail(report, Err.DEPENDENCY_UNMET, "Dependensi tidak dikenal: $d")
            }

            // 3) Izin: hanya yang dikenal; network:<host> menjadi allowlist HostNetwork.
            val perms = manifest.optJSONArray("permissions") ?: JSONArray()
            val allowlist = mutableSetOf<String>()
            for (i in 0 until perms.length()) {
                val p = perms.getString(i)
                if (p.startsWith("network:")) allowlist.add(p.removePrefix("network:"))
                else if (p !in Keys.ALLOWED_PERMISSIONS) return fail(report, Err.PERMISSION_DENIED, "Izin tidak dikenal/ditolak: $p")
            }
            // 3b) Hibah review companion untuk pin ini (Keys.GRANTS): host jaringan
            //     tambahan hasil review manual atas build spesifik ini.
            val grant = Keys.GRANTS[sha]
            if (grant != null) {
                grant.networkCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { allowlist.add(it) }
                report.put("grantNetwork", grant.networkCsv)
                if (grant.fixtureBase.isNotEmpty()) report.put("fixtureScope", grant.fixtureScope)
            }
            report.put("networkAllowlist", JSONArray(allowlist.toList()))

            // 4) Muat DEX dalam proses terisolasi ini. Android 14+: berkas harus read-only (W^X).
            val dest = File(ctx.filesDir, "extensions/${manifest.getString("name").replace(Regex("[^A-Za-z0-9_.-]"), "_")}.cs3")
            dest.parentFile?.mkdirs(); file.copyTo(dest, overwrite = true); dest.setReadOnly()
            val optDir = File(ctx.codeCacheDir, "ext-opt").apply { mkdirs() }
            val loader = DexClassLoader(dest.absolutePath, optDir.absolutePath, null, ctx.classLoader)
            val before = APIHolder.allProviders.size
            val beforeSync = APIHolder.allSyncApis.size
            try {
                val clazz = loader.loadClass(manifest.getString("pluginClassName"))
                val plugin = clazz.getDeclaredConstructor().newInstance() as com.lagradost.cloudstream3.plugins.BasePlugin
                plugin.filename = dest.absolutePath
                HostNetwork.allowlist = allowlist
                armFixture(grant)
                com.lagradost.cloudstream3.SessionScope.current = manifest.getString("name")
                // Plugin modern menimpa load(Context); plugin lama load() tanpa argumen.
                if (plugin is com.lagradost.cloudstream3.plugins.Plugin) plugin.load(ctx) else plugin.load()
            } catch (e: Throwable) {
                com.lagradost.cloudstream3.NetworkGate.rewriter = null
                com.lagradost.cloudstream3.SessionScope.current = null
                HostNetwork.clearThreadAllowlist()
                val root = Err.root(e)
                val code = if (root is ClassNotFoundException || root is NoClassDefFoundError || root is NoSuchMethodError || root is NoSuchFieldError)
                    Err.MISSING_API else Err.LOAD_FAILED
                return fail(report, code, "Gagal memuat plugin: ${root.javaClass.simpleName}: ${root.message}")
            }
            com.lagradost.cloudstream3.NetworkGate.rewriter = null
            com.lagradost.cloudstream3.SessionScope.current = null
            HostNetwork.clearThreadAllowlist()
            val fresh = APIHolder.allProviders.drop(before)
            val freshSync = APIHolder.allSyncApis.drop(beforeSync)
            if (fresh.isEmpty() && freshSync.isEmpty()) return fail(report, Err.NO_PROVIDER, "Plugin tidak mendaftarkan MainAPI/SyncAPI apa pun")
            val ids = JSONArray()
            for (api in fresh) {
                val id = api.name.ifEmpty { manifest.getString("name") }
                providers[id] = ProviderEntry(id, api, manifest, allowlist, grant?.fixtureBase ?: "", grant?.fixtureScope ?: "")
                HostNetwork.register(id, allowlist)
                ids.put(id)
            }
            val syncIds = JSONArray()
            for (api in freshSync) {
                val id = api.name.ifEmpty { manifest.getString("name") }
                syncProviders[id] = SyncEntry(id, api, allowlist)
                HostNetwork.register(id, allowlist)
                syncIds.put(id)
            }
            return report.put("ok", true).put("providers", ids).put("syncProviders", syncIds)
        } } catch (e: Exception) {
            return fail(report, Err.BAD_PACKAGE, "Paket tidak valid: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    fun listProviders(): JSONArray {
        val out = JSONArray()
        for (p in providers.values) out.put(JSONObject()
            .put("id", p.id).put("name", p.api.name).put("mainUrl", p.api.mainUrl).put("lang", p.api.lang)
            .put("supportedTypes", JSONArray(p.api.supportedTypes.map { it.name }))
            .put("license", p.manifest.optString("license", "unverified")))
        for (s in syncProviders.values) out.put(JSONObject()
            .put("id", s.id).put("name", s.api.name).put("kind", "sync")
            .put("syncIdName", s.api.syncIdName?.name ?: JSONObject.NULL))
        return out
    }

    fun call(providerId: String, method: String, args: JSONObject): JSONObject {
        syncProviders[providerId]?.let { s ->
            HostNetwork.allowlist = s.networkAllowlist
            com.lagradost.cloudstream3.SessionScope.current = s.id
            try {
                return kotlinx.coroutines.runBlocking {
                    when (method) {
                        "syncSearch" -> {
                            val results = s.api.search(null, args.getString("query")) ?: emptyList<com.lagradost.cloudstream3.syncproviders.SyncAPI.SyncSearchResult>()
                            JSONObject().put("results", JSONArray().apply {
                                results.forEach { r -> put(JSONObject()
                                    .put("name", r.name).put("syncId", r.syncId).put("url", r.url)
                                    .put("type", r.type?.name).put("posterUrl", r.posterUrl ?: JSONObject.NULL)) }
                            })
                        }
                        "syncLoad" -> {
                            val r = s.api.load(null, args.getString("id"))
                                ?: return@runBlocking JSONObject().put("detail", JSONObject.NULL)
                            JSONObject().put("detail", JSONObject()
                                .put("id", r.id).put("title", r.title ?: JSONObject.NULL)
                                .put("totalEpisodes", r.totalEpisodes ?: JSONObject.NULL)
                                .put("synopsis", r.synopsis ?: JSONObject.NULL)
                                .put("genres", JSONArray(r.genres ?: emptyList<String>()))
                                .put("posterUrl", r.posterUrl ?: JSONObject.NULL))
                        }
                        else -> throw CallException(Err.METHOD_NOT_SUPPORTED, "Metode sync tidak dikenal: $method")
                    }
                }
            } catch (e: Throwable) {
                throw Err.classify(e)
            } finally {
                com.lagradost.cloudstream3.SessionScope.current = null
                HostNetwork.clearThreadAllowlist()
            }
        }
        val p = providers[providerId] ?: throw CallException(Err.PROVIDER_NOT_FOUND, "Provider tidak dikenal: $providerId")
        HostNetwork.allowlist = p.networkAllowlist
        if (p.fixtureBase.isNotEmpty())
            com.lagradost.cloudstream3.NetworkGate.rewriter = fixtureRewriter(p.fixtureBase, p.fixtureScope)
        com.lagradost.cloudstream3.SessionScope.current = p.id
        try {
            return callInner(p, method, args)
        } catch (e: Throwable) {
            throw Err.classify(e)
        } finally {
            com.lagradost.cloudstream3.NetworkGate.rewriter = null
            com.lagradost.cloudstream3.SessionScope.current = null
            HostNetwork.clearThreadAllowlist()
        }
    }

    private fun callInner(p: ProviderEntry, method: String, args: JSONObject): JSONObject {
        return kotlinx.coroutines.runBlocking {
            when (method) {
                "getMainPage" -> {
                    val first = p.api.mainPage.firstOrNull()
                    val req = MainPageRequest(first?.name ?: "", first?.data ?: "", first?.horizontalImages ?: false)
                    val resp = p.api.getMainPage(1, req)
                    JSONObject().put("sections", JSONArray().apply {
                        resp?.items?.forEach { s -> put(JSONObject().put("name", s.name).put("items", searchArray(s.list))) }
                    })
                }
                "search" -> JSONObject().put("results", searchArray(p.api.search(args.getString("query")) ?: emptyList()))
                "load" -> {
                    val r = p.api.load(args.getString("url")) ?: return@runBlocking JSONObject().put("detail", JSONObject.NULL)
                    val o = JSONObject().put("name", r.name).put("url", r.url).put("type", r.type.name)
                        .put("plot", r.plot ?: JSONObject.NULL).put("year", r.year ?: JSONObject.NULL)
                    when (r) {
                        is MovieLoadResponse -> o.put("dataUrl", r.dataUrl)
                        is TvSeriesLoadResponse -> o.put("episodes", JSONArray().apply {
                            r.episodes.forEach { e -> put(episodeJson(e)) }
                        })
                        is AnimeLoadResponse -> o.put("episodes", JSONArray().apply {
                            r.episodes.values.flatten().forEach { e -> put(episodeJson(e)) }
                        }).put("showStatus", r.showStatus?.name ?: JSONObject.NULL)
                        is LiveStreamLoadResponse -> o.put("dataUrl", r.dataUrl)
                        is TorrentLoadResponse -> o.put("magnet", r.magnet ?: JSONObject.NULL)
                    }
                    JSONObject().put("detail", o)
                }
                "loadLinks" -> {
                    // Plugin mengisi callback dari banyak coroutine paralel;
                    // daftar penampung wajib aman-utas agar tidak saling merusak.
                    val links = java.util.Collections.synchronizedList(mutableListOf<com.lagradost.cloudstream3.utils.ExtractorLink>())
                    val subs = java.util.Collections.synchronizedList(mutableListOf<SubtitleFile>())
                    val ok = p.api.loadLinks(args.getString("data"), false, { subs.add(it) }, { links.add(it) })
                    JSONObject().put("ok", ok).put("links", JSONArray().apply {
                        synchronized(links) {
                            links.forEach { l ->
                                put(JSONObject().put("name", l.name).put("source", l.source).put("url", l.url)
                                    .put("quality", l.quality).put("referer", l.referer).put("type", l.type.name)
                                    .put("headers", JSONObject(l.headers)))
                            }
                        }
                    }).put("subtitles", JSONArray().apply {
                        synchronized(subs) {
                            subs.forEach { s ->
                                put(JSONObject().put("lang", s.lang).put("url", s.url)
                                    .put("headers", s.headers?.let { JSONObject(it) } ?: JSONObject()))
                            }
                        }
                    })
                }
                else -> throw CallException(Err.METHOD_NOT_SUPPORTED, "Metode tidak dikenal: $method")
            }
        }
    }

    private fun episodeJson(e: Episode): JSONObject = JSONObject().put("data", e.data)
        .put("name", e.name ?: JSONObject.NULL).put("season", e.season ?: JSONObject.NULL)
        .put("episode", e.episode ?: JSONObject.NULL)

    private fun searchArray(list: List<SearchResponse>): JSONArray = JSONArray().apply {
        list.forEach { s ->
            val year = when (s) {
                is MovieSearchResponse -> s.year
                is TvSeriesSearchResponse -> s.year
                is AnimeSearchResponse -> s.year
                else -> null
            }
            put(JSONObject().put("name", s.name).put("url", s.url).put("type", s.type?.name ?: JSONObject.NULL)
                .put("posterUrl", s.posterUrl ?: JSONObject.NULL).put("year", year ?: JSONObject.NULL)
                .put("quality", s.quality?.name ?: JSONObject.NULL))
        }
    }
}
