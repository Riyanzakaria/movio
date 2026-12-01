package id.movio.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.ArtifactRecord
import id.movio.app.data.FetchException
import id.movio.app.data.HttpFetch
import id.movio.app.data.ImportResultRecord
import id.movio.app.data.ProviderLabels
import id.movio.app.data.ProviderRuntime
import id.movio.app.data.RegistryRestorer
import id.movio.app.data.RepositoryRecord
import id.movio.app.data.RepoPlugin
import id.movio.app.data.RepoPreview
import id.movio.app.data.SeedState
import id.movio.app.data.UpdateCandidate
import id.movio.domain.PosterMachine
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.runtime.RuntimeState
import id.movio.app.runtime.RuntimeStatus
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.CheckCircleIcon
import id.movio.app.ui.components.HistoryIcon
import id.movio.app.ui.components.PlusIcon
import id.movio.app.ui.components.ProviderSkeleton
import id.movio.app.ui.components.RefreshIcon
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Satu baris provider di sudut: catatan permanen digabung kehadiran runtime. */
data class ProviderRowUi(
    val record: ArtifactRecord,
    val registered: Boolean,
    val update: UpdateCandidate?,
)

/** Satu butir hasil impor yang baru selesai, untuk Dialog Hasil Import. */
data class ImportBatchItem(
    val name: String,
    val outcome: String,
    val detail: String,
)

data class ProviderCornerState(
    val loading: Boolean = true,
    val runtime: RuntimeState = RuntimeState.Loading,
    val rows: List<ProviderRowUi> = emptyList(),
    val repositories: List<RepositoryRecord> = emptyList(),
    val results: List<ImportResultRecord> = emptyList(),
    val seedNote: String? = null,
    val busyLabel: String? = null,
    val toast: String? = null,
    val lastBatch: List<ImportBatchItem>? = null,
)

/**
 * Pemegang keadaan sudut Provider. Semua pekerjaan (baca runtime, selaraskan
 * registry, impor, pembaruan) berjalan di dispatcher IO; layar hanya membaca
 * [state]. Kegagalan apa pun diterjemahkan ke kalimat manusia di sini,
 * sebelum sampai ke tampilan.
 */
class ProviderCornerModel(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ProviderCornerState())
    val state: StateFlow<ProviderCornerState> = _state.asStateFlow()

    private val updates = mutableMapOf<String, UpdateCandidate>()

    fun refresh() {
        scope.launch { refreshInternal() }
    }

    private suspend fun refreshInternal() {
        val runtime = RuntimeStatus.fetch(app)
        if (runtime is RuntimeState.Connected) {
            runCatching { ProviderRuntime.registryRepository(app).syncWithRuntime() }
        }
        val store = ProviderRuntime.store(app)
        val artifacts = runCatching { store.artifacts() }.getOrDefault(emptyList())
        val runtimeIds = (runtime as? RuntimeState.Connected)?.providers?.map { it.id }?.toSet()
            ?: emptySet()
        _state.value = _state.value.copy(
            loading = false,
            runtime = runtime,
            rows = artifacts.map { record ->
                ProviderRowUi(
                    record = record,
                    registered = record.providerId in runtimeIds,
                    update = updates[record.providerId],
                )
            },
            repositories = runCatching { store.repositories() }.getOrDefault(emptyList()),
            results = runCatching { store.importResults() }.getOrDefault(emptyList()),
            seedNote = SeedState.note(app),
        )
    }

    fun consumeToast() {
        _state.value = _state.value.copy(toast = null)
    }

    fun consumeBatch() {
        _state.value = _state.value.copy(lastBatch = null)
    }

    /** Jalankan bootstrap daftar awal secara manual dari sudut ini. */
    fun runBootstrap() {
        scope.launch {
            _state.value = _state.value.copy(busyLabel = "Mengambil daftar awal…")
            val outcome = id.movio.app.data.BootstrapRunner.runNow(app)
            if (outcome != null && (outcome.installedCount > 0 ||
                    ProviderRuntime.store(app).artifacts().isNotEmpty())
            ) {
                SeedState.markDone(app)
            }
            _state.value = _state.value.copy(
                busyLabel = null,
                toast = when {
                    outcome == null -> "Bootstrap sedang berjalan — tunggu sebentar."
                    outcome.installedCount > 0 -> "${outcome.installedCount} provider dari daftar awal terpasang."
                    outcome.note != null -> outcome.note
                    else -> "Daftar awal sudah terpasang semua."
                },
            )
            refreshInternal()
        }
    }

    /** Impor plugin terpilih dari pratinjau repository; hasil tampil sebagai batch. */
    fun importFromRepository(preview: RepoPreview, selected: List<RepoPlugin>) {
        scope.launch {
            _state.value = _state.value.copy(busyLabel = "Mengimpor dari ${preview.name}…")
            val store = ProviderRuntime.store(app)
            val existing = store.repository(preview.repoId)
            store.upsertRepository(
                RepositoryRecord(
                    repoId = preview.repoId,
                    name = preview.name,
                    url = preview.url,
                    kind = "cloudstream",
                    addedSeq = existing?.addedSeq ?: System.currentTimeMillis(),
                    lastCheckMs = System.currentTimeMillis(),
                    lastResult = "Repository ditambahkan dari sudut Provider.",
                ),
            )
            val registry = ProviderRuntime.registryRepository(app)
            val batch = mutableListOf<ImportBatchItem>()
            for (plugin in selected) {
                val bytes = try {
                    HttpFetch.getBytes(plugin.url, maxBytes = 16 * 1024 * 1024)
                } catch (e: FetchException) {
                    batch += ImportBatchItem(
                        plugin.name, "rejected",
                        "Berkas provider tidak bisa diambil dari repository.",
                    )
                    continue
                }
                if (plugin.fileHash != null) {
                    val actual = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(bytes).joinToString("") { "%02x".format(it) }
                    if (!actual.equals(plugin.fileHash, true)) {
                        batch += ImportBatchItem(
                            plugin.name, "rejected",
                            "Isi berkas tidak cocok dengan sidik yang dinyatakan repository — berkas ditolak.",
                        )
                        continue
                    }
                }
                val before = store.artifactByProviderId(plugin.internalName)
                val report = registry.importAndRecord(
                    artifactName = plugin.internalName + ".cs3",
                    bytes = bytes,
                    repositoryId = null,
                    recordRepoId = preview.repoId,
                    source = "repository",
                )
                batch += if (report.ok) {
                    ImportBatchItem(
                        plugin.name,
                        if (before != null) "updated" else "installed",
                        if (before != null) "Sudah terdaftar — versi runtime diperbarui."
                        else "Terpasang dari ${preview.name}.",
                    )
                } else {
                    ImportBatchItem(
                        plugin.name, "rejected",
                        ProviderLabels.importErrorReason(report.errorCode),
                    )
                }
            }
            _state.value = _state.value.copy(busyLabel = null, lastBatch = batch)
            refreshInternal()
        }
    }

    fun setEnabled(record: ArtifactRecord, enabled: Boolean) {
        scope.launch {
            ProviderRuntime.registryRepository(app).setEnabled(record, enabled)
            if (enabled && record.providerId !in runtimeProviderIds()) {
                // Mengaktifkan provider yang belum termuat: pulihkan dari
                // artefak tersimpan, jangan menyuruh pengguna impor ulang.
                RegistryRestorer.restoreIfNeeded(app)
            }
            _state.value = _state.value.copy(
                toast = if (enabled) "${record.name} diaktifkan lagi."
                else "${record.name} dinonaktifkan. Judulnya di Koleksi tetap ada.",
            )
            refreshInternal()
        }
    }

    fun deleteProvider(record: ArtifactRecord) {
        scope.launch {
            ProviderRuntime.registryRepository(app).forget(record)
            updates.remove(record.providerId)
            _state.value = _state.value.copy(toast = "${record.name} dihapus.")
            refreshInternal()
        }
    }

    fun deleteRepository(repo: RepositoryRecord) {
        scope.launch {
            ProviderRuntime.store(app).deleteRepository(repo.repoId)
            _state.value = _state.value.copy(
                toast = "Repository ${repo.name} dihapus dari daftar. Providernya tetap terpasang.",
            )
            refreshInternal()
        }
    }

    /** Periksa pembaruan semua provider yang punya sumber; hasilnya lencana per baris. */
    fun checkUpdates() {
        scope.launch {
            _state.value = _state.value.copy(busyLabel = "Memeriksa pembaruan…")
            val updater = ProviderRuntime.providerUpdater(app)
            val sources = ProviderRuntime.seedSources()
            var found = 0
            for (record in ProviderRuntime.store(app).artifacts()) {
                val candidate = runCatching { updater.check(record, sources) }.getOrNull()
                if (candidate != null) {
                    updates[record.providerId] = candidate
                    found++
                }
            }
            _state.value = _state.value.copy(
                busyLabel = null,
                toast = if (found > 0) "$found pembaruan tersedia."
                else "Semua provider sudah versi terbaru yang dikenal sumbernya.",
            )
            refreshInternal()
        }
    }

    fun applyUpdate(record: ArtifactRecord) {
        val candidate = updates[record.providerId] ?: return
        scope.launch {
            _state.value = _state.value.copy(busyLabel = "Memperbarui ${record.name}…")
            val message = ProviderRuntime.providerUpdater(app).apply(candidate)
            updates.remove(record.providerId)
            _state.value = _state.value.copy(busyLabel = null, toast = message)
            refreshInternal()
        }
    }

    private fun runtimeProviderIds(): Set<String> =
        (_state.value.runtime as? RuntimeState.Connected)?.providers?.map { it.id }?.toSet()
            ?: emptySet()
}

/** Warna token otorisasi untuk satu kelas otorisasi. */
fun authorizationColor(authorization: String?): Color = when (authorization) {
    "verified" -> MovioColors.Authorization.Verified
    "declared" -> MovioColors.Authorization.Declared
    "restricted" -> MovioColors.Authorization.Restricted
    "public-repository" -> MovioColors.Authorization.PublicRepository
    else -> MovioColors.Authorization.Unknown
}

@Composable
fun ProviderScreen(
    onOpenBeranda: () -> Unit,
    onOpenProvider: (String) -> Unit,
) {
    val context = LocalContext.current
    val model = remember { ProviderCornerModel(context) }
    val state by model.state.collectAsState()
    var showAddRepo by remember { mutableStateOf(false) }
    var showAuthInfo by remember { mutableStateOf(false) }
    var showResults by remember { mutableStateOf(false) }
    var sheetRecord by remember { mutableStateOf<ArtifactRecord?>(null) }
    var deleteRecord by remember { mutableStateOf<ArtifactRecord?>(null) }
    var deleteRepo by remember { mutableStateOf<RepositoryRecord?>(null) }

    LaunchedEffect(Unit) { model.refresh() }
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()
    LaunchedEffect(recoveredTick) {
        if (recoveredTick > 0) model.refresh()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MovioSpacing.ScreenPadding),
    ) {
        Text(text = "Provider", style = MovioType.Display, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = "Sumber tontonan yang terpasang di aplikasi ini, beserta label hak kontennya. " +
                "Ini satu-satunya tempat istilah teknis provider tampil.",
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))

        when (val runtime = state.runtime) {
            RuntimeState.Loading -> ProviderSkeleton(embedded = true)
            is RuntimeState.Unreachable -> {
                Text(
                    text = "Runtime belum tersambung",
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(text = runtime.reason, style = MovioType.BodySmall, color = MovioColors.TextSecondary)
                Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                Button(
                    onClick = { model.refresh() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.Bg,
                    ),
                ) { Text(text = "Coba lagi") }
            }
            is RuntimeState.Connected -> {
                ProviderSummaryCard(state = state, onRefresh = { model.refresh() })
                state.seedNote?.let { note ->
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MovioRadius.Card))
                            .background(MovioColors.Surface)
                            .padding(MovioSpacing.Lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = AlertIcon,
                            contentDescription = null,
                            tint = MovioColors.Warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Md))
                        Text(
                            text = note,
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showAddRepo = true }) {
                        Icon(
                            imageVector = PlusIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                        Text(text = "Tambah Repository", color = MovioColors.Accent)
                    }
                    Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                    TextButton(onClick = { showResults = true }) {
                        Icon(
                            imageVector = HistoryIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                        Text(text = "Hasil Import", color = MovioColors.TextPrimary)
                    }
                }
                if (state.rows.isEmpty() && state.loading) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                    Text(
                        text = "Memuat provider…",
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Text(
                        text = "Daftar tersimpan sedang dibaca dan runtime diperiksa.",
                        style = MovioType.Body,
                        color = MovioColors.TextSecondary,
                    )
                }
                if (state.rows.isEmpty() && !state.loading) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                    Text(
                        text = "Belum ada provider terpasang.",
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Text(
                        text = "Ambil daftar awal untuk mengisi aplikasi dari sumber resminya, " +
                            "atau tambahkan repository sendiri.",
                        style = MovioType.Body,
                        color = MovioColors.TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Button(
                        onClick = { model.runBootstrap() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MovioColors.Accent,
                            contentColor = MovioColors.Bg,
                        ),
                    ) { Text(text = "Ambil Daftar Awal") }
                }
                state.busyLabel?.let { label ->
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Text(text = label, style = MovioType.BodySmall, color = MovioColors.TextSecondary)
                }
                state.toast?.let { toast ->
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Text(text = toast, style = MovioType.BodySmall, color = MovioColors.Success)
                }
                if (state.repositories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Xl))
                    Text(text = "Repository", style = MovioType.Headline, color = MovioColors.TextPrimary)
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    for (repo in state.repositories) {
                        RepositoryRow(repo = repo, onDelete = { deleteRepo = repo })
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    }
                }
                if (state.rows.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Xl))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Provider",
                            style = MovioType.Headline,
                            color = MovioColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { model.checkUpdates() }) {
                            Text(text = "Periksa Pembaruan", color = MovioColors.Accent)
                        }
                    }
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    for (row in state.rows) {
                        ProviderRow(
                            row = row,
                            onClick = { sheetRecord = row.record },
                            onAuthInfo = { showAuthInfo = true },
                        )
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    }
                }
            }
        }
    }

    if (showAddRepo) {
        AddRepositoryDialog(
            onDismiss = { showAddRepo = false },
            onImport = { preview, selected ->
                showAddRepo = false
                model.importFromRepository(preview, selected)
            },
        )
    }
    if (showAuthInfo) {
        AuthorizationInfoDialog(onDismiss = { showAuthInfo = false })
    }
    if (showResults) {
        ImportResultsDialog(results = state.results, onDismiss = { showResults = false })
    }
    state.lastBatch?.let { batch ->
        ImportBatchDialog(items = batch, onDismiss = { model.consumeBatch() })
    }
    sheetRecord?.let { record ->
        val row = state.rows.firstOrNull { it.record.providerId == record.providerId }
        ProviderActionSheet(
            record = record,
            update = row?.update,
            onDismiss = { sheetRecord = null },
            onOpenDetail = {
                sheetRecord = null
                onOpenProvider(record.providerId)
            },
            onToggleEnabled = {
                sheetRecord = null
                model.setEnabled(record, !record.enabled)
            },
            onUpdate = {
                sheetRecord = null
                model.applyUpdate(record)
            },
            onDelete = {
                sheetRecord = null
                deleteRecord = record
            },
        )
    }
    deleteRecord?.let { record ->
        DeleteProviderDialog(
            record = record,
            onDismiss = { deleteRecord = null },
            onConfirm = {
                deleteRecord = null
                model.deleteProvider(record)
            },
        )
    }
    deleteRepo?.let { repo ->
        DeleteRepositoryDialog(
            repo = repo,
            onDismiss = { deleteRepo = null },
            onConfirm = {
                deleteRepo = null
                model.deleteRepository(repo)
            },
        )
    }
}

@Composable
private fun ProviderSummaryCard(state: ProviderCornerState, onRefresh: () -> Unit) {
    val total = state.rows.size
    val active = state.rows.count { it.record.enabled }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.SurfaceRaised)
            .padding(MovioSpacing.Lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$total provider terdaftar · $active aktif",
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = "Runtime tersambung",
                    style = MovioType.BodySmall,
                    color = MovioColors.Success,
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = RefreshIcon,
                    contentDescription = "Segarkan daftar provider",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun RepositoryRow(repo: RepositoryRecord, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.Surface)
            .padding(MovioSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repo.name,
                style = MovioType.Body,
                color = MovioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
            Text(
                text = repo.url.removePrefix("https://").removePrefix("http://").substringBefore('/'),
                style = MovioType.Caption,
                color = MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            repo.lastResult?.let { result ->
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = result,
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (repo.kind != "seed") {
            TextButton(onClick = onDelete) {
                Text(text = "Hapus", color = MovioColors.Danger)
            }
        }
    }
}

@Composable
private fun ProviderRow(
    row: ProviderRowUi,
    onClick: () -> Unit,
    onAuthInfo: () -> Unit,
) {
    val record = row.record
    val palettes = remember { PosterMachine.genrePalettes.values.toList() }
    val palette = palettes[(PosterMachine.fnv1a(record.name) % palettes.size).toInt()]
    val avatarBg = remember(palette) { Color(android.graphics.Color.parseColor(palette.first)) }
    val tint = PosterMachine.lighten(palette.first, 0.30)
    val badgeText = when {
        !record.enabled -> "Nonaktif"
        row.registered -> "Compatible"
        else -> "Belum Termuat"
    }
    val badgeColor = when {
        !record.enabled -> MovioColors.TextDisabled
        row.registered -> MovioColors.Success
        else -> MovioColors.Warning
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.Surface)
            .clickable(onClick = onClick)
            .padding(MovioSpacing.Lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(avatarBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = record.name.trim().firstOrNull()?.uppercase() ?: "?",
                    style = MovioType.Title,
                    color = Color(tint.r, tint.g, tint.b),
                )
            }
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.name,
                        style = MovioType.Body,
                        color = if (record.enabled) MovioColors.TextPrimary else MovioColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(MovioColors.SurfaceRaised)
                            .padding(horizontal = MovioSpacing.Sm, vertical = 2.dp),
                    ) {
                        Text(text = "CloudStream", style = MovioType.Caption, color = MovioColors.TextSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onAuthInfo),
                ) {
                    Icon(
                        imageVector = if (record.authorization == "verified") CheckCircleIcon else AlertIcon,
                        contentDescription = "Info otorisasi",
                        tint = authorizationColor(record.authorization),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Xs))
                    Text(
                        text = ProviderLabels.authorizationLabel(record.authorization),
                        style = MovioType.Caption,
                        color = authorizationColor(record.authorization),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                val meta = buildList {
                    record.access?.let { add("Akses " + ProviderLabels.accessLabel(it)) }
                    add("Bukti: " + ProviderLabels.proofStageLabel(record.proofStage))
                    if (record.version > 0) add("v${record.version}")
                }
                Text(
                    text = meta.joinToString(" · "),
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                row.update?.let { candidate ->
                    Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                    Text(
                        text = "Versi baru tersedia: v${candidate.newVersion}",
                        style = MovioType.Caption,
                        color = MovioColors.Info,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(MovioSpacing.Sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (badgeText == "Compatible") CheckCircleIcon else AlertIcon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(MovioSpacing.Xs))
                Text(text = badgeText, style = MovioType.Caption, color = badgeColor)
            }
        }
    }
}
