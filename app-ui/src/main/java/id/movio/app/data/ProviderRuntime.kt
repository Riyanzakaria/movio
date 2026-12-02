package id.movio.app.data

import android.content.Context
import id.movio.app.BuildConfig
import id.movio.domain.IncidentKind
import id.movio.app.runtime.RuntimePrefs
import id.movio.companionclient.CompanionNotConnectedException

/**
 * Pemegang perkakas sudut Provider, dibangun dari token runtime tersimpan
 * dengan pola yang sama seperti CatalogRuntime: token bisa berganti di
 * tengah sesi, jadi perkakas dibangun dari token yang berlaku saat diminta.
 */
object ProviderRuntime {

    fun store(context: Context): RegistryStore =
        LibraryDatabase.registryStore(context.applicationContext)

    fun registryRepository(context: Context): RegistryRepository =
        RegistryRepository(store(context), client(context))

    fun seedBootstrap(context: Context): SeedBootstrap {
        val registry = registryRepository(context)
        return SeedBootstrap(store(context), registry)
    }

    fun providerUpdater(context: Context): ProviderUpdater =
        ProviderUpdater(store(context), registryRepository(context))

    fun seedSources(): List<String> =
        BuildConfig.SEED_SOURCES.split(";").map { it.trim() }.filter { it.isNotEmpty() }

    private fun client(context: Context): HttpCompanionClient {
        val token = context.applicationContext
            .getSharedPreferences(RuntimePrefs.FILE, Context.MODE_PRIVATE)
            .getString(RuntimePrefs.KEY_TOKEN, null)
            ?: throw CompanionNotConnectedException("Token runtime belum dibuat.")
        return HttpCompanionClient(token)
    }
}

/**
 * Pelari bootstrap daftar awal di latar: berjalan sekali per pemasangan
 * (sesudah itu hanya dari tombol manual di sudut Provider). Kegagalan
 * mengambil daftar awal tidak pernah mengosongkan aplikasi — inti legal
 * terbundel dipasang sebagai pengisi, dan keadaan jujurnya dicatat untuk
 * ditampilkan di sudut Provider.
 */
object BootstrapRunner {
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _settled = kotlinx.coroutines.flow.MutableStateFlow(false)
    val settled: kotlinx.coroutines.flow.StateFlow<Boolean> = _settled
    val isPending: Boolean get() = !_settled.value

    /** Inisialisasi penanda awal sebelum UI pertama membaca kesiapan katalog. */
    fun prepare(context: Context) {
        val app = context.applicationContext
        val done = SeedState.isDone(app) || ProviderRuntime.store(app).artifacts().any { it.enabled }
        _settled.value = done
        if (done) {
            id.movio.app.runtime.RuntimeRecovery.registryFillerPresent = true
            id.movio.app.runtime.RuntimeRecovery.registryRestoreSettled = true
        }
    }

    suspend fun awaitSettled(timeoutMs: Long = 35_000L): Boolean {
        if (_settled.value) return true
        return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
            _settled.collect { ready ->
                if (ready) throw SettledSignal()
            }
            true
        } ?: _settled.value
    }

    private class SettledSignal : RuntimeException()

    suspend fun runIfNeeded(context: Context) {
        val app = context.applicationContext
        if (SeedState.isDone(app)) {
            _settled.value = true
            return
        }
        if (!running.compareAndSet(false, true)) return
        try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { runInternal(app) }
            }
        } finally {
            running.set(false)
            val hasInstalled = runCatching {
                ProviderRuntime.store(app).artifacts().any { it.enabled }
            }.getOrDefault(false)
            _settled.value = true
            id.movio.app.runtime.RuntimeRecovery.notifyBootstrapSettled(hasInstalled)
        }
    }

    /** Paksa satu putaran bootstrap (tombol manual di sudut Provider). */
    suspend fun runNow(context: Context): SeedBootstrap.Outcome? {
        val app = context.applicationContext
        if (!running.compareAndSet(false, true)) return null
        return try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { bootstrapOnce(app) }.getOrNull()
            }
        } finally {
            running.set(false)
            val hasInstalled = runCatching {
                ProviderRuntime.store(app).artifacts().any { it.enabled }
            }.getOrDefault(false)
            _settled.value = true
            id.movio.app.runtime.RuntimeRecovery.notifyBootstrapSettled(hasInstalled)
        }
    }

    private fun runInternal(context: Context) {
        val outcome = bootstrapOnce(context) ?: return
        val store = ProviderRuntime.store(context)
        when {
            outcome.installedCount > 0 || store.artifacts().isNotEmpty() -> {
                SeedState.markDone(context)
            }
            else -> {
                outcome.note?.let { SeedState.markNote(context, it) }
                installBundledCoreIfNeeded(context)
                IncidentLog.record(
                    context,
                    IncidentKind.SEED_FALLBACK,
                    "Daftar awal belum terjangkau; aplikasi memakai inti terbundel dulu",
                    outcome.note ?: "",
                )
                if (store.artifacts().isNotEmpty()) {
                    // Aplikasi terisi dari inti terbundel; daftar awal tetap
                    // dicoba lagi pada buka berikutnya sampai berhasil.
                    SeedState.markNote(
                        context,
                        "Daftar awal belum bisa diambil — aplikasi memakai inti terbundel dulu. " +
                            "Bootstrap akan dicoba lagi saat aplikasi dibuka kembali.",
                    )
                }
            }
        }
    }

    private fun bootstrapOnce(context: Context): SeedBootstrap.Outcome? {
        // Runtime harus tersambung dulu; penjaga kesehatan yang membangunkannya.
        val state = id.movio.app.runtime.RuntimeStatus.fetch(context)
        if (state !is id.movio.app.runtime.RuntimeState.Connected) return null
        return ProviderRuntime.seedBootstrap(context).run(ProviderRuntime.seedSources())
    }

    private fun installBundledCoreIfNeeded(context: Context) {
        if (SeedState.bundledDone(context)) return
        // Varian bangku punya pengisinya sendiri; inti terbundel hanya
        // untuk varian produk.
        if (id.movio.app.runtime.RuntimeRecovery.hasSeedFiller) return
        val store = ProviderRuntime.store(context)
        if (store.artifacts().isNotEmpty()) return
        val registry = ProviderRuntime.registryRepository(context)
        for (file in BUNDLED_CORE_FILES) {
            runCatching {
                val bytes = context.assets.open("providers-bundled/$file").use { it.readBytes() }
                registry.importAndRecord(
                    artifactName = file,
                    bytes = bytes,
                    repositoryId = null,
                    source = "bundled",
                )
            }
        }
        SeedState.markBundledDone(context)
    }

    /** Inti legal terbundel: provider edukasi publik milik pemerintah, ter-pin hasil review. */
    private val BUNDLED_CORE_FILES = listOf("Budi.cs3")
}
