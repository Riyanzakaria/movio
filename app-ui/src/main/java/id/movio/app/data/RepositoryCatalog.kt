package id.movio.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Satu plugin dalam daftar sebuah repository format CloudStream. */
data class RepoPlugin(
    val name: String,
    val internalName: String,
    val version: Int,
    val lang: String,
    /** Status menurut repository: 0 turun, 1 baik, 2 lambat, 3 beta. */
    val status: Int,
    val url: String,
    val fileSize: Long,
    val fileHash: String?,
    val description: String,
    val authors: List<String>,
)

/** Hasil membaca satu repository: identitas + daftar pluginnya. */
data class RepoPreview(
    val repoId: String,
    val name: String,
    val description: String,
    /** URL ternormalisasi yang disimpan (alamat repo.json atau daftar plugin langsung). */
    val url: String,
    val plugins: List<RepoPlugin>,
)

/**
 * Pembaca repository format CloudStream: repo.json menunjuk satu/lebih
 * daftar plugin (plugins.json). Pengguna boleh menempel alamat repo.json,
 * alamat daftar plugin langsung, atau alamat dasar repository — ketiganya
 * dikenali dari isinya, bukan dari tebakan bentuk URL.
 *
 * Semua fungsi memblokir — panggil dari dispatcher IO.
 */
object RepositoryCatalog {

    /** Normalisasi alamat tempelan pengguna; null bila jelas bukan alamat web. */
    fun normalizeInputUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else if (trimmed.contains('.') && !trimmed.contains(' ')) {
            "https://$trimmed"
        } else {
            return null
        }
        return withScheme.trimEnd('/')
    }

    /** Id repository dari alamat sumbernya: slug host + jalur, stabil antar sesi. */
    fun deriveRepoId(url: String): String {
        val noScheme = url.removePrefix("https://").removePrefix("http://")
        val slug = noScheme.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .removeSuffix("-repo-json")
            .removeSuffix("-plugins-json")
        return slug.ifEmpty { "repository" }
    }

    fun statusLabel(status: Int): String = when (status) {
        0 -> "Sedang turun"
        1 -> "Baik"
        2 -> "Lambat"
        3 -> "Beta"
        else -> "Tidak diketahui"
    }

    /**
     * Baca repository dari alamatnya. Melempar [FetchException] untuk
     * kegagalan jaringan dan BAD_FORMAT untuk isi yang bukan repository.
     */
    fun fetch(rawUrl: String): RepoPreview {
        val url = normalizeInputUrl(rawUrl)
            ?: throw FetchException(FetchException.Kind.BAD_FORMAT, "Alamat tidak sah")
        val text = HttpFetch.getText(url, maxBytes = 4 * 1024 * 1024)
        return parseFetched(url, text)
            ?: run {
                // Alamat dasar tanpa nama berkas: coba repo.json di bawahnya.
                if (!url.endsWith(".json")) {
                    val alt = "$url/repo.json"
                    val altText = HttpFetch.getText(alt, maxBytes = 4 * 1024 * 1024)
                    parseFetched(alt, altText)
                        ?: throw FetchException(
                            FetchException.Kind.BAD_FORMAT,
                            "Alamat itu tidak terbaca sebagai repository.",
                        )
                } else {
                    throw FetchException(
                        FetchException.Kind.BAD_FORMAT,
                        "Alamat itu tidak terbaca sebagai repository.",
                    )
                }
            }
    }

    private fun parseFetched(url: String, text: String): RepoPreview? {
        val trimmed = text.trim()
        return try {
            when {
                trimmed.startsWith("[") -> {
                    // Daftar plugin langsung.
                    val plugins = parsePluginList(JSONArray(trimmed))
                    RepoPreview(
                        repoId = deriveRepoId(url),
                        name = repositoryNameFromUrl(url),
                        description = "",
                        url = url,
                        plugins = plugins,
                    )
                }
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    val lists = root.optJSONArray("pluginLists") ?: return null
                    val all = mutableListOf<RepoPlugin>()
                    for (i in 0 until lists.length()) {
                        val listUrl = lists.optString(i)
                        if (listUrl.isEmpty()) continue
                        val listText = HttpFetch.getText(listUrl, maxBytes = 8 * 1024 * 1024)
                        all += parsePluginList(JSONArray(listText.trim()))
                    }
                    RepoPreview(
                        repoId = deriveRepoId(url),
                        name = root.optString("name").ifEmpty { repositoryNameFromUrl(url) },
                        description = root.optString("description", ""),
                        url = url,
                        plugins = all,
                    )
                }
                else -> null
            }
        } catch (e: FetchException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun repositoryNameFromUrl(url: String): String {
        val host = url.removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore('.')
        return host.replaceFirstChar { it.uppercase() } + " Repository"
    }

    private fun parsePluginList(arr: JSONArray): List<RepoPlugin> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name")
            val pluginUrl = o.optString("url")
            if (name.isEmpty() || pluginUrl.isEmpty()) continue
            val authors = mutableListOf<String>()
            o.optJSONArray("authors")?.let { a ->
                for (j in 0 until a.length()) authors += a.optString(j)
            }
            add(
                RepoPlugin(
                    name = name,
                    internalName = o.optString("internalName").ifEmpty { name },
                    version = o.optInt("version", 0),
                    lang = o.optString("language").ifEmpty { o.optString("lang") },
                    status = o.optInt("status", 1),
                    url = pluginUrl,
                    fileSize = o.optLong("fileSize", 0),
                    fileHash = o.optString("fileHash").ifEmpty { null },
                    description = o.optString("description", ""),
                    authors = authors,
                ),
            )
        }
    }
}
