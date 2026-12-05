package id.streamingmodular.companion

import android.content.Context
import com.lagradost.cloudstream3.*
import dalvik.system.DexClassLoader
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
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
    data class ProviderEntry(
        val id: String, val api: MainAPI, val manifest: JSONObject, val networkAllowlist: Set<String>,
        val fixtureBase: String = "", val fixtureScope: String = "",
        /** Hash berkas .cs3 persis seperti terimpor (jangkar pin hibah). */
        val fileSha256: String = "",
        /** Hash isi: SHA-256 atas (manifest || dex) — tetap sama saat artefak ditandatangani ulang. */
        val contentSha256: String = "",
        /** Repository asal impor bernama, bila ada; null untuk impor berkas/pin lepas. */
        val repoId: String? = null,
        /** Tingkat bukti yang diamati runtime sendiri untuk provider ini:
         *  loaded -> executed (panggilan pertama berhasil) -> resolved (loadLinks pertama berhasil). */
        @Volatile var proofStage: String = "loaded",
    )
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
            // Hash isi atas byte persis yang ditandatangani plugin.sig —
            // identitas artefak yang bertahan melewati penandatanganan ulang.
            val contentSha = MessageDigest.getInstance("SHA-256")
                .apply { update(manifestBytes); update(dexBytes) }
                .digest().joinToString("") { "%02x".format(it) }
            report.put("contentSha256", contentSha)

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
            //     tambahan hasil review manual atas build spesifik ini. Artefak
            //     yang ditandatangani ulang operator (mis. daftar awal) berubah
            //     hash berkasnya, jadi hibah juga dicari lewat hash isi.
            val grant = Keys.GRANTS[sha] ?: Keys.GRANTS[contentSha]
            if (grant != null) {
                grant.networkCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { allowlist.add(it) }
                report.put("grantNetwork", grant.networkCsv)
                if (grant.fixtureBase.isNotEmpty()) report.put("fixtureScope", grant.fixtureScope)
            }
            report.put("networkAllowlist", JSONArray(allowlist.toList()))

            // 4) Muat DEX dalam proses terisolasi ini. Android 14+: berkas harus read-only (W^X).
            val dest = File(ctx.filesDir, "extensions/${manifest.getString("name").replace(Regex("[^A-Za-z0-9_.-]"), "_")}.cs3")
            dest.parentFile?.mkdirs()
            // Pemulihan registry mengimpor berkas dari tempatnya sendiri —
            // menyalin berkas ke dirinya sendiri akan menghancurkannya.
            // Pembaruan menimpa berkas lama yang read-only, jadi izin tulis
            // dikembalikan dulu sebelum menyalin.
            if (file.absolutePath != dest.absolutePath) {
                dest.setWritable(true)
                file.copyTo(dest, overwrite = true)
            }
            dest.setReadOnly()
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
                providers[id] = ProviderEntry(
                    id, api, manifest, allowlist, grant?.fixtureBase ?: "", grant?.fixtureScope ?: "",
                    fileSha256 = sha, contentSha256 = contentSha, repoId = repoId,
                )
                HostNetwork.register(id, allowlist)
                ids.put(id)
            }
            // Sidecar metadata di samping artefak: bahan pemulihan registry
            // saat proses ini lahir kembali — tanpa sidecar, berkas tersimpan
            // tidak tahu ia dulu diimpor atas nama repository apa.
            runCatching {
                val sidecar = JSONObject()
                    .put("fileSha256", sha)
                    .put("contentSha256", contentSha)
                    .put("repoId", repoId ?: JSONObject.NULL)
                    .put("name", manifest.getString("name"))
                    .put("version", manifest.optInt("version", 0))
                    .put("importedAtMs", System.currentTimeMillis())
                File(dest.parentFile, dest.nameWithoutExtension + ".json").writeText(sidecar.toString())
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
        for (p in providers.values) {
            val o = JSONObject()
                .put("id", p.id).put("name", p.api.name).put("mainUrl", p.api.mainUrl).put("lang", p.api.lang)
                .put("supportedTypes", JSONArray(p.api.supportedTypes.map { it.name }))
                .put("license", p.manifest.optString("license", "unverified"))
                .put("version", p.manifest.optInt("version", 0))
                .put("fileSha256", p.fileSha256)
                .put("contentSha256", p.contentSha256)
                .put("repoId", p.repoId ?: JSONObject.NULL)
                .put("proofStage", p.proofStage)
            // Klasifikasi menyeberang hanya bila datanya ada (tabel build
            // per hash berkas/isi) — field yang hilang berarti "belum
            // diklasifikasikan", bukan tebakan runtime.
            val cls = Keys.CLASSIFICATION[p.fileSha256] ?: Keys.CLASSIFICATION[p.contentSha256]
            if (cls != null) {
                if (cls.access.isNotEmpty()) o.put("access", cls.access)
                if (cls.authorization.isNotEmpty()) o.put("authorization", cls.authorization)
                if (cls.rights.isNotEmpty()) o.put("rights", cls.rights)
            }
            out.put(o)
        }
        for (s in syncProviders.values) out.put(JSONObject()
            .put("id", s.id).put("name", s.api.name).put("kind", "sync")
            .put("syncIdName", s.api.syncIdName?.name ?: JSONObject.NULL))
        return out
    }

    /**
     * Memulihkan registry dari artefak tersimpan: setiap .cs3 di folder
     * extensions diimpor ulang lewat jalur verifikasi yang sama seperti
     * impor baru — tanda tangan/pin diperiksa lagi, jadi berkas yang
     * berubah sejak impor akan ditolak, bukan dimuat membabi buta.
     * Artefak yang hash isinya ada di [disabledContentShas] dilewati
     * tanpa dimuat (keadaan nonaktif diputuskan aplikasi, ditegakkan di
     * sini). Mengembalikan laporan per berkas untuk dicatat aplikasi.
     */
    fun restoreArtifacts(disabledContentShas: Set<String>): JSONObject {
        val results = JSONArray()
        val dir = File(ctx.filesDir, "extensions")
        val files = dir.listFiles { f -> f.extension == "cs3" }?.sortedBy { it.name } ?: emptyList()
        for (f in files) {
            val item = JSONObject().put("file", f.name)
            try {
                // Hash isi dibaca lebih dulu supaya keadaan nonaktif bisa
                // ditegakkan tanpa memuat artefaknya sama sekali.
                val contentSha = readContentSha(f)
                item.put("contentSha256", contentSha ?: JSONObject.NULL)
                if (contentSha != null && contentSha in disabledContentShas) {
                    item.put("ok", false).put("errorCode", "DISABLED").put("error", "Provider dinonaktifkan")
                    results.put(item)
                    continue
                }
                val sidecar = runCatching {
                    val sc = File(dir, f.nameWithoutExtension + ".json")
                    if (sc.exists()) JSONObject(sc.readText()) else null
                }.getOrNull()
                val repoId = sidecar?.optString("repoId")?.takeIf { it.isNotEmpty() && it != "null" }
                val expectedSha = sidecar?.optString("fileSha256")?.takeIf { it.isNotEmpty() }
                val r = importCs3(f, expectedSha, repoId)
                item.put("ok", r.optBoolean("ok", false))
                if (r.has("errorCode")) item.put("errorCode", r.getString("errorCode"))
                if (r.has("error")) item.put("error", r.getString("error"))
                if (r.has("providers")) item.put("providers", r.getJSONArray("providers"))
            } catch (e: Exception) {
                item.put("ok", false).put("errorCode", Err.INTERNAL)
                    .put("error", "${e.javaClass.simpleName}: ${e.message}")
            }
            results.put(item)
        }
        return JSONObject().put("ok", true).put("results", results)
    }

    /**
     * Menghapus satu artefak tersimpan beserta provider yang berasal
     * darinya. Dipakai aksi Hapus Provider: tanpa ini, berkas yang tertinggal
     * akan didaftarkan lagi oleh pemulihan registry berikutnya — penghapusan
     * yang tidak bertahan bukan penghapusan.
     */
    fun deleteArtifact(fileName: String): JSONObject {
        val safe = fileName.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val dir = File(ctx.filesDir, "extensions")
        val removed = mutableListOf<String>()
        val iter = providers.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val manifestName = e.value.manifest.optString("name", "")
            if (manifestName.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".cs3" == safe) {
                iter.remove()
                removed += e.key
            }
        }
        val f = File(dir, safe)
        val fileDeleted = if (f.exists()) { f.setWritable(true); f.delete() } else false
        File(dir, safe.removeSuffix(".cs3") + ".json").delete()
        return JSONObject()
            .put("ok", true)
            .put("removedProviders", JSONArray(removed))
            .put("fileDeleted", fileDeleted)
    }

    /** Hash isi (manifest||dex) sebuah .cs3 tanpa memuatnya; null bila paket tak terbaca. */
    private fun readContentSha(file: File): String? = try {
        ZipFile(file).use { zip ->
            val m = zip.getEntry("manifest.json")
            val d = zip.getEntry("classes.dex")
            if (m == null || d == null) null else {
                val md = MessageDigest.getInstance("SHA-256")
                md.update(zip.getInputStream(m).readBytes())
                md.update(zip.getInputStream(d).readBytes())
                md.digest().joinToString("") { "%02x".format(it) }
            }
        }
    } catch (e: Exception) { null }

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
            val result = callInner(p, method, args)
            // Tingkat bukti yang diamati runtime: panggilan berhasil pertama
            // menaikkan loaded -> executed; loadLinks berhasil -> resolved.
            if (p.proofStage == "loaded") p.proofStage = "executed"
            if (method == "loadLinks" && result.optBoolean("ok", false)) p.proofStage = "resolved"
            return result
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
                    val entries = p.api.mainPage
                        .distinctBy { it.name.trim() to it.data.trim() }
                        .take(6)
                        .ifEmpty { listOf(MainPageData("", "", false)) }

                    data class SectionFetchResult(
                        val entryName: String,
                        val resp: HomePageResponse?,
                        val err: Throwable?,
                    )

                    val fetched = supervisorScope {
                        if (p.api.sequentialMainPage) {
                            val list = mutableListOf<SectionFetchResult>()
                            for (entry in entries.take(3)) {
                                val req = MainPageRequest(entry.name, entry.data, entry.horizontalImages)
                                val r = try {
                                    withTimeoutOrNull(10_000L) { p.api.getMainPage(1, req) } to null
                                } catch (t: Throwable) {
                                    null to t
                                }
                                list += SectionFetchResult(entry.name, r.first, r.second)
                            }
                            list
                        } else {
                            entries.map { entry ->
                                async {
                                    val req = MainPageRequest(entry.name, entry.data, entry.horizontalImages)
                                    try {
                                        val resp = withTimeoutOrNull(14_000L) { p.api.getMainPage(1, req) }
                                        SectionFetchResult(entry.name, resp, null)
                                    } catch (t: Throwable) {
                                        SectionFetchResult(entry.name, null, t)
                                    }
                                }
                            }.awaitAll()
                        }
                    }

                    val sectionsOut = mutableListOf<Pair<String, List<SearchResponse>>>()
                    val seenKeys = mutableSetOf<String>()
                    var firstError: Throwable? = null
                    for (res in fetched) {
                        if (res.err != null && firstError == null) firstError = res.err
                        val items = res.resp?.items ?: continue
                        for (s in items) {
                            if (s.list.isEmpty()) continue
                            val resolvedName = s.name.trim().let { rawName ->
                                if (rawName.isBlank() || rawName.equals("Main", ignoreCase = true)) {
                                    res.entryName.trim()
                                } else {
                                    rawName
                                }
                            }
                            val dedupeKey = "${resolvedName.lowercase()}|${s.list.firstOrNull()?.url.orEmpty()}"
                            if (seenKeys.add(dedupeKey)) {
                                sectionsOut += resolvedName to s.list
                            }
                        }
                    }
                    if (sectionsOut.isEmpty() && firstError != null) {
                        throw firstError
                    }
                    JSONObject().put("sections", JSONArray().apply {
                        for ((name, list) in sectionsOut) {
                            put(JSONObject().put("name", name).put("items", searchArray(list)))
                        }
                    })
                }
                "search" -> JSONObject().put("results", searchArray(p.api.search(args.getString("query")) ?: emptyList()))
                "load" -> {
                    val r = p.api.load(args.getString("url")) ?: return@runBlocking JSONObject().put("detail", JSONObject.NULL)
                    val o = JSONObject().put("name", r.name).put("url", r.url).put("type", r.type.name)
                        .put("plot", r.plot ?: JSONObject.NULL).put("year", r.year ?: JSONObject.NULL)
                        .put("posterUrl", r.posterUrl ?: JSONObject.NULL)
                        .put("backgroundPosterUrl", r.backgroundPosterUrl ?: JSONObject.NULL)
                        .put("score", r.score?.value?.toDouble() ?: JSONObject.NULL)
                        .put("genres", JSONArray().apply {
                            r.tags?.forEach { t -> put(t) }
                        })
                        .put("actors", JSONArray().apply {
                            r.actors?.take(15)?.forEach { a ->
                                put(
                                    JSONObject()
                                        .put("name", a.actor.name)
                                        .put("role", a.roleString ?: JSONObject.NULL)
                                        .put("image", a.actor.image ?: JSONObject.NULL),
                                )
                            }
                        })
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
        .put("posterUrl", e.posterUrl ?: JSONObject.NULL)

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
