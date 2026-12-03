package id.movio.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import id.movio.app.data.RegistryRepository.Companion.SEED_REPO_ID
import id.movio.app.data.SeedState
import id.movio.app.data.UpdateCandidate
import id.movio.app.player.PlayerSession
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.runtime.RuntimeState
import id.movio.app.runtime.RuntimeStatus
import id.movio.app.ui.components.movioTabContentClearance
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.InfoIcon
import id.movio.app.ui.components.LayersIcon
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.components.MovioTabHeader
import id.movio.app.ui.components.ProviderSkeleton
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.SapuanPrimaryButton
import id.movio.app.ui.components.SapuanSecondaryButton
import id.movio.app.ui.components.SapuanSwitch
import id.movio.app.ui.components.TrashIcon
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
    val supportedTypes: List<String> = emptyList(),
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
        val runtimeEntries = (runtime as? RuntimeState.Connected)?.providers.orEmpty()
        val runtimeById = runtimeEntries.associateBy { it.id }
        val runtimeIds = runtimeById.keys
        _state.value = _state.value.copy(
            loading = false,
            runtime = runtime,
            rows = artifacts.map { record ->
                ProviderRowUi(
                    record = record,
                    registered = record.providerId in runtimeIds,
                    update = updates[record.providerId],
                    supportedTypes = runtimeById[record.providerId]?.supportedTypes.orEmpty(),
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
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val model = remember { ProviderCornerModel(context) }
    val state by model.state.collectAsState()

    var showAddRepo by remember { mutableStateOf(false) }
    var showAuthInfo by remember { mutableStateOf(false) }
    var showResults by remember { mutableStateOf(false) }
    var showSeedAbout by remember { mutableStateOf(false) }
    var sheetRecord by remember { mutableStateOf<ArtifactRecord?>(null) }
    var deleteRecord by remember { mutableStateOf<ArtifactRecord?>(null) }
    var deleteRepo by remember { mutableStateOf<RepositoryRecord?>(null) }

    val expandedRepos = remember {
        mutableStateMapOf(SEED_REPO_ID to true)
    }

    LaunchedEffect(Unit) { model.refresh() }
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()
    LaunchedEffect(recoveredTick) {
        if (recoveredTick > 0) model.refresh()
    }

    state.toast?.let {
        LaunchedEffect(it) {
            kotlinx.coroutines.delay(3_500)
            model.consumeToast()
        }
    }

    val bottomClearance = movioTabContentClearance(hasMiniPlayer = PlayerSession.sessionTitle != null)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg),
    ) {
        MovioTabHeader(title = "Provider", onOpenSettings = onOpenSettings)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomClearance),
        ) {
            Text(
                text = "Semua sumber berasal dari daftar plugin di bawah ini — pilih repository dan nyalakan sumber yang mau kamu tampilkan. Di Beranda dan Cari kamu cukup melihat judulnya — nama sumber hanya tampil di sini dan saat kamu memilih sumber.",
                style = MovioType.BodySmall,
                color = MovioColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            when (val runtime = state.runtime) {
                RuntimeState.Loading -> {
                    Box(modifier = Modifier.padding(16.dp)) {
                        ProviderSkeleton(embedded = true)
                    }
                }
                is RuntimeState.Unreachable -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Layanan sumber belum siap",
                            style = MovioType.Headline,
                            color = MovioColors.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = runtime.reason,
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        SapuanPrimaryButton(
                            text = "Coba Lagi",
                            onClick = { model.refresh() },
                        )
                    }
                }
                is RuntimeState.Connected -> {
                    state.seedNote?.let { note ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(MovioRadius.Card))
                                .background(MovioColors.Surface)
                                .border(1.dp, MovioColors.SurfaceChip, RoundedCornerShape(MovioRadius.Card))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = AlertIcon,
                                contentDescription = null,
                                tint = MovioColors.TextValue,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = note,
                                style = MovioType.BodySmall,
                                color = MovioColors.TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    state.busyLabel?.let { label ->
                        Text(
                            text = label,
                            style = MovioType.Caption,
                            color = MovioColors.TextValue,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    state.toast?.let { toast ->
                        Text(
                            text = toast,
                            style = MovioType.Caption,
                            color = MovioColors.TextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(MovioRadius.Button))
                                .background(MovioColors.SurfaceRaised)
                                .border(1.dp, MovioColors.LineStrong, RoundedCornerShape(MovioRadius.Button))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }

                    if (state.rows.isEmpty() && !state.loading) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MovioColors.Surface)
                                .border(1.dp, MovioColors.SurfaceChip, RoundedCornerShape(16.dp))
                                .padding(18.dp),
                        ) {
                            Text(
                                text = "Belum ada sumber terpasang",
                                style = MovioType.Headline,
                                color = MovioColors.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ambil daftar awal bawaan Movio atau tambahkan alamat repository plugin sendiri.",
                                style = MovioType.BodySmall,
                                color = MovioColors.TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            SapuanPrimaryButton(
                                text = "Ambil Daftar Awal",
                                onClick = { model.runBootstrap() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        val seedRows = state.rows.filter {
                            it.record.source == "seed" || it.record.source == "bundled" || it.record.repoId == SEED_REPO_ID
                        }
                        val repoById = state.repositories.associateBy { it.repoId }
                        val customRepoIds = (state.repositories.map { it.repoId } + state.rows.mapNotNull { it.record.repoId })
                            .filter { it != SEED_REPO_ID }
                            .distinct()
                        val looseFileRows = state.rows.filter {
                            it.record.source == "file" && it.record.repoId == null
                        }

                        if (seedRows.isNotEmpty()) {
                            val seedRepo = repoById[SEED_REPO_ID]
                            val seedSubtitle = seedRepo?.url
                                ?.removePrefix("https://")
                                ?.removePrefix("http://")
                                ?.substringBefore("/seed.json")
                                ?.ifBlank { null }
                                ?: "github.com/Riyanzakaria/movio-seed"
                            GroupLabel("Repository")
                            CollapsibleRepositoryCard(
                                title = "Movio Seed",
                                subtitle = seedSubtitle,
                                rows = seedRows,
                                expanded = expandedRepos.getOrDefault(SEED_REPO_ID, true),
                                onToggleExpand = {
                                    expandedRepos[SEED_REPO_ID] = !expandedRepos.getOrDefault(SEED_REPO_ID, true)
                                },
                                onToggleProvider = { rec, on -> model.setEnabled(rec, on) },
                                onClickProvider = { rec -> sheetRecord = rec },
                                onRetryRestore = { model.refresh() },
                            )
                        }

                        if (customRepoIds.isNotEmpty()) {
                            GroupLabel("Repository Tambahan")
                            for (repoId in customRepoIds) {
                                val repo = repoById[repoId]
                                val repoRows = state.rows.filter { it.record.repoId == repoId }
                                val isExpanded = expandedRepos.getOrPut(repoId) { false }
                                val hostUrl = repo?.url
                                    ?.removePrefix("https://")
                                    ?.removePrefix("http://")
                                    ?.substringBefore('/')
                                CollapsibleRepositoryCard(
                                    title = repo?.name ?: repoId,
                                    subtitle = hostUrl ?: "${repoRows.size} sumber terpasang",
                                    rows = repoRows,
                                    expanded = isExpanded,
                                    onToggleExpand = { expandedRepos[repoId] = !isExpanded },
                                    onToggleProvider = { rec, on -> model.setEnabled(rec, on) },
                                    onClickProvider = { rec -> sheetRecord = rec },
                                    onRetryRestore = { model.refresh() },
                                    onDeleteRepo = repo?.takeIf { it.kind != "seed" }?.let { r -> { deleteRepo = r } },
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }

                        if (looseFileRows.isNotEmpty()) {
                            GroupLabel("Dari Berkas")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MovioColors.Surface)
                                    .border(1.dp, MovioColors.SurfaceChip, RoundedCornerShape(16.dp)),
                            ) {
                                looseFileRows.forEachIndexed { idx, row ->
                                    if (idx > 0) HorizontalDivider(color = Color(0xFF1B1B22))
                                    ProviderSwitchRow(
                                        row = row,
                                        onToggle = { enabled -> model.setEnabled(row.record, enabled) },
                                        onClick = { sheetRecord = row.record },
                                        onRetry = { model.refresh() },
                                    )
                                }
                            }
                        }
                    }

                    if (state.rows.isNotEmpty()) {
                        Text(
                            text = "Menonaktifkan provider menyembunyikan seluruh isinya dari Beranda, pencarian, dan pilihan sumber — tanpa menghapusnya. Kamu bisa mengaktifkannya lagi kapan saja.",
                            style = MovioType.CardState,
                            color = MovioColors.TextMuted,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        SapuanPrimaryButton(
                            text = "Tambah Repository",
                            onClick = { showAddRepo = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SapuanSecondaryButton(
                                text = "Periksa Pembaruan",
                                onClick = { model.checkUpdates() },
                                modifier = Modifier.weight(1f),
                            )
                            SapuanSecondaryButton(
                                text = "Hasil Impor",
                                onClick = { showResults = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    GroupLabel("Tentang Seed")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MovioColors.Surface)
                            .border(1.dp, MovioColors.SurfaceChip, RoundedCornerShape(16.dp))
                            .clickable { showSeedAbout = true }
                            .padding(horizontal = 14.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        MovioMark(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(28.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Seed resmi Movio",
                                style = MovioType.ActionLabel,
                                color = MovioColors.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Provider dari seed terpasang sendiri saat pertama dibuka dan bisa diperbarui tanpa menunggu rilis aplikasi baru. Hanya provider yang terbukti bisa memutar yang masuk ke seed.",
                                style = MovioType.CardState,
                                color = MovioColors.TextSecondary,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.navigationBarsPadding())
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
    if (showSeedAbout) {
        SapuanDialog(
            onDismissRequest = { showSeedAbout = false },
            title = "Tentang Daftar Awal (Movio Seed)",
            bodyText = "Movio Seed adalah kumpulan plugin terverifikasi tanda tangan digitalnya yang dipasang otomatis saat pemasangan baru. Semua konten tetap mengalir langsung dari masing-masing sumber; kamu bebas menyalakan, mematikan, atau menggantinya kapan pun.",
            confirmLabel = "Mengerti",
            dismissLabel = null,
            onConfirm = { showSeedAbout = false },
        )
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
private fun GroupLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MovioType.Caption.copy(
            letterSpacing = androidx.compose.ui.unit.TextUnit(0.06f, androidx.compose.ui.unit.TextUnitType.Em),
        ),
        color = MovioColors.TextMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun CollapsibleRepositoryCard(
    title: String,
    subtitle: String,
    rows: List<ProviderRowUi>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleProvider: (ArtifactRecord, Boolean) -> Unit,
    onClickProvider: (ArtifactRecord) -> Unit,
    onRetryRestore: () -> Unit,
    onDeleteRepo: (() -> Unit)? = null,
) {
    val activeCount = rows.count { it.record.enabled }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(MovioColors.Surface)
            .border(1.dp, MovioColors.SurfaceChip, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MovioColors.SurfaceChip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LayersIcon,
                    contentDescription = null,
                    tint = MovioColors.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MovioType.CardState,
                    color = MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.SurfaceChip)
                    .border(1.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Chip))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "${rows.size} provider",
                    style = MovioType.Caption,
                    color = MovioColors.TextValue,
                )
            }
            if (onDeleteRepo != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDeleteRepo),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TrashIcon,
                        contentDescription = "Hapus repository",
                        tint = MovioColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (expanded) {
            for (row in rows) {
                HorizontalDivider(color = Color(0xFF1B1B22))
                ProviderSwitchRow(
                    row = row,
                    onToggle = { onToggleProvider(row.record, it) },
                    onClick = { onClickProvider(row.record) },
                    onRetry = onRetryRestore,
                )
            }
        }
    }
}

@Composable
private fun ProviderSwitchRow(
    row: ProviderRowUi,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onRetry: () -> Unit,
) {
    val record = row.record
    val failedToRegister = record.enabled && !row.registered
    val contentBadge = remember(record.name, record.providerId, row.supportedTypes, record.version) {
        providerCategoryBadge(record, row.supportedTypes)
    }
    val stateSentence = when {
        failedToRegister -> "Belum termuat di runtime — ketuk Coba Lagi"
        row.update != null -> "Pembaruan v${row.update.newVersion} tersedia"
        !record.enabled -> "Nonaktif — isinya disembunyikan dari Beranda & pencarian"
        else -> "Terpasang dan aktif"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = record.name,
                    style = MovioType.CardTitle,
                    color = if (record.enabled) MovioColors.TextPrimary else MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!contentBadge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MovioColors.SurfaceChip)
                            .border(1.dp, MovioColors.Line, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = contentBadge,
                            style = MovioType.BadgeLabel,
                            color = MovioColors.TextValue,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = stateSentence,
                style = MovioType.CardState,
                color = if (failedToRegister) MovioColors.TextValue else MovioColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (failedToRegister) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.LineStrong)
                    .border(1.dp, Color(0xFF34343F), RoundedCornerShape(MovioRadius.Chip))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "Coba Lagi",
                    style = MovioType.Label,
                    color = MovioColors.TextPrimary,
                )
            }
        } else {
            SapuanSwitch(
                checked = record.enabled,
                onCheckedChange = onToggle,
            )
        }
    }
}

private fun providerCategoryBadge(record: ArtifactRecord, supportedTypes: List<String>): String? {
    val nameLower = record.name.lowercase()
    val idLower = record.providerId.lowercase()
    if ("anichin" in nameLower || "anichin" in idLower) return "DONGHUA"
    val lowerTypes = supportedTypes.map { it.lowercase() }.toSet()
    if (lowerTypes.isNotEmpty()) {
        val hasMovie = "movie" in lowerTypes
        val hasSeries = "tvseries" in lowerTypes || "series" in lowerTypes
        val hasAnime = "anime" in lowerTypes || "animemovie" in lowerTypes || "ova" in lowerTypes
        val hasDrama = "asiandrama" in lowerTypes
        return when {
            hasMovie && hasSeries -> "FILM & SERIAL"
            hasAnime && !hasMovie && !hasSeries -> "ANIME"
            hasDrama && !hasMovie && !hasSeries -> "DRAMA ASIA"
            hasMovie -> "FILM"
            hasSeries -> "SERIAL"
            hasAnime -> "ANIME"
            else -> null
        }
    }
    return when {
        "otakudesu" in nameLower || "samehadaku" in nameLower || "kuramanime" in nameLower || "dubbindo" in nameLower -> "ANIME"
        "budi" in nameLower || "kawanfilm" in nameLower -> "FILM & SERIAL"
        record.version > 0 -> "v${record.version}"
        else -> null
    }
}
