package id.movio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.ArtifactRecord
import id.movio.app.data.FetchException
import id.movio.app.data.ImportResultRecord
import id.movio.app.data.ProviderLabels
import id.movio.app.data.ProviderRuntime
import id.movio.app.data.RepositoryCatalog
import id.movio.app.data.RepositoryRecord
import id.movio.app.data.RepoPlugin
import id.movio.app.data.RepoPreview
import id.movio.app.data.UpdateCandidate
import id.movio.app.runtime.RuntimeState
import id.movio.app.runtime.RuntimeStatus
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.CheckCircleIcon
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.SapuanSheet
import id.movio.app.ui.components.SapuanSwitch
import id.movio.app.ui.components.SubPageHeader
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dialog Tambah Repository (desain #16 + pratinjau): tempel alamat →
 * repository dibaca dan dikenali formatnya → pilih plugin → impor.
 * Setiap keadaan gagal berhenti di kalimat manusia dengan jalan keluar,
 * bukan di layar mati.
 */
@Composable
fun AddRepositoryDialog(
    onDismiss: () -> Unit,
    onImport: (RepoPreview, List<RepoPlugin>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var urlField by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<RepoPreview?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    val context = LocalContext.current

    SapuanDialog(
        onDismissRequest = onDismiss,
        title = if (preview == null) "Tambah Repository" else "Pilih Provider",
        confirmLabel = if (preview == null) "Tambah" else "Impor ${selected.size}",
        confirmEnabled = if (preview == null) urlField.isNotBlank() && !fetching else selected.isNotEmpty(),
        onConfirm = {
            if (preview == null) {
                val normalized = RepositoryCatalog.normalizeInputUrl(urlField)
                if (normalized == null) {
                    error = "Alamatnya belum terbaca sebagai alamat web. Periksa lagi, lalu coba."
                    return@SapuanDialog
                }
                fetching = true
                error = null
                scope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { RepositoryCatalog.fetch(normalized) }
                    }
                    fetching = false
                    result.fold(
                        onSuccess = { fetched ->
                            preview = fetched
                            selected = fetched.plugins
                                .filter { it.status != 0 }
                                .map { it.internalName }
                                .toSet()
                        },
                        onFailure = { e ->
                            error = when (e) {
                                is FetchException -> when (e.kind) {
                                    FetchException.Kind.NETWORK ->
                                        "Repository tidak terjangkau. Periksa sambungan dan alamatnya, lalu coba lagi."
                                    FetchException.Kind.HTTP ->
                                        "Alamat itu menjawab dengan galat. Periksa alamat repository-nya."
                                    FetchException.Kind.TOO_LARGE ->
                                        "Isi repository terlalu besar untuk dibaca."
                                    FetchException.Kind.BAD_FORMAT ->
                                        "Alamat itu tidak terbaca sebagai repository. Periksa alamatnya, lalu coba lagi."
                                }
                                else -> "Repository tidak bisa dibaca. Coba lagi sebentar lagi."
                            }
                        },
                    )
                }
            } else {
                val chosen = preview!!.plugins.filter { it.internalName in selected }
                onImport(preview!!, chosen)
            }
        },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (preview == null) {
                Text(
                    text = "ALAMAT REPOSITORY",
                    style = MovioType.BadgeLabel,
                    color = MovioColors.TextMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = urlField,
                    onValueChange = { urlField = it; error = null },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = {
                        Text(
                            text = "https://…",
                            style = MovioType.Body,
                            color = MovioColors.TextDisabled,
                        )
                    },
                    textStyle = MovioType.Body.copy(color = MovioColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MovioColors.Bg,
                        unfocusedContainerColor = MovioColors.Bg,
                        focusedBorderColor = MovioColors.Accent,
                        unfocusedBorderColor = MovioColors.LineSheet,
                        cursorColor = MovioColors.Accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Movio akan mengambil isinya dan memeriksanya lebih dulu. " +
                        "Provider di dalamnya baru terpasang sesudah pemeriksaan selesai — " +
                        "dan bisa kamu nonaktifkan kapan saja di halaman Provider.",
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                )
                if (fetching) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    LinearProgressIndicator(
                        color = MovioColors.Accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Text(
                        text = "Membaca repository…",
                        style = MovioType.BodySmall,
                        color = MovioColors.TextSecondary,
                    )
                }
                error?.let { message ->
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Text(text = message, style = MovioType.BodySmall, color = MovioColors.TextValue)
                }
            } else {
                val p = preview!!
                Text(
                    text = p.name,
                    style = MovioType.Body,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (p.description.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                    Text(
                        text = p.description,
                        style = MovioType.BodySmall,
                        color = MovioColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                var existing by remember(p.repoId) { mutableStateOf<RepositoryRecord?>(null) }
                LaunchedEffect(p.repoId) {
                    existing = withContext(Dispatchers.IO) {
                        ProviderRuntime.store(context).repository(p.repoId)
                    }
                }
                if (existing != null) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Text(
                        text = "Repository ini sudah ada di daftarmu. Memilih provider " +
                            "di sini akan memasang atau memperbarui yang kamu centang.",
                        style = MovioType.BodySmall,
                        color = MovioColors.TextValue,
                    )
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
                for (plugin in p.plugins) {
                    val isDown = plugin.status == 0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isDown) {
                                selected = if (plugin.internalName in selected) {
                                    selected - plugin.internalName
                                } else {
                                    selected + plugin.internalName
                                }
                            }
                            .padding(vertical = MovioSpacing.Xs),
                    ) {
                        Checkbox(
                            checked = plugin.internalName in selected,
                            onCheckedChange = null,
                            enabled = !isDown,
                            colors = CheckboxDefaults.colors(
                                checkedColor = MovioColors.Accent,
                                checkmarkColor = MovioColors.OnAccent,
                                uncheckedColor = MovioColors.TextSecondary,
                            ),
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plugin.name,
                                style = MovioType.Body,
                                color = if (isDown) MovioColors.TextDisabled else MovioColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append("v${plugin.version}")
                                    append(" · ")
                                    append(RepositoryCatalog.statusLabel(plugin.status))
                                    if (plugin.fileSize > 0) {
                                        append(" · ")
                                        append("${plugin.fileSize / 1024} KB")
                                    }
                                },
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Dialog Info Otorisasi (desain #15): lima kelas, label netral + penjelasan. */
@Composable
fun AuthorizationInfoDialog(onDismiss: () -> Unit) {
    SapuanDialog(
        onDismissRequest = onDismiss,
        title = "Info Otorisasi",
        confirmLabel = "Mengerti",
        dismissLabel = null,
        onConfirm = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "Label otorisasi menjelaskan dasar pemakaian konten dari " +
                    "sebuah provider, supaya kamu bisa menilai sumber tontonanmu sendiri.",
                style = MovioType.BodySmall,
                color = MovioColors.TextSecondary,
            )
            for (cls in ProviderLabels.authorizationClasses) {
                Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (cls == "verified") CheckCircleIcon else AlertIcon,
                        contentDescription = null,
                        tint = authorizationColor(cls),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                    Text(
                        text = ProviderLabels.authorizationLabel(cls),
                        style = MovioType.Label,
                        color = authorizationColor(cls),
                    )
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = ProviderLabels.authorizationDescription(cls),
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                )
            }
        }
    }
}

/** Dialog hasil satu batch impor yang baru selesai (desain #17). */
@Composable
fun ImportBatchDialog(items: List<ImportBatchItem>, onDismiss: () -> Unit) {
    SapuanDialog(
        onDismissRequest = onDismiss,
        title = "Hasil Impor",
        confirmLabel = "Selesai",
        dismissLabel = null,
        onConfirm = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            for (item in items) {
                ImportOutcomeRow(name = item.name, outcome = item.outcome, detail = item.detail)
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
            }
        }
    }
}

/** Dialog riwayat Hasil Import dari catatan permanen. */
@Composable
fun ImportResultsDialog(results: List<ImportResultRecord>, onDismiss: () -> Unit) {
    SapuanDialog(
        onDismissRequest = onDismiss,
        title = "Hasil Impor",
        confirmLabel = "Tutup",
        dismissLabel = null,
        onConfirm = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (results.isEmpty()) {
                Text(
                    text = "Belum ada impor yang tercatat.",
                    style = MovioType.Body,
                    color = MovioColors.TextSecondary,
                )
            }
            for (result in results) {
                ImportOutcomeRow(
                    name = result.title,
                    outcome = result.outcome,
                    detail = result.detail + (result.errorCode?.let { " (kode: $it)" } ?: ""),
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
            }
        }
    }
}

@Composable
private fun ImportOutcomeRow(name: String, outcome: String, detail: String) {
    val ok = outcome == "installed" || outcome == "updated"
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = if (ok) CheckCircleIcon else AlertIcon,
            contentDescription = null,
            tint = when (outcome) {
                "installed", "updated" -> MovioColors.TextPrimary
                "rejected" -> MovioColors.TextValue
                else -> MovioColors.TextSecondary
            },
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(MovioSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MovioType.Body,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                Text(
                    text = ProviderLabels.outcomeLabel(outcome),
                    style = MovioType.Caption,
                    color = when (outcome) {
                        "installed", "updated" -> MovioColors.TextPrimary
                        "rejected" -> MovioColors.TextValue
                        else -> MovioColors.TextSecondary
                    },
                )
            }
            Text(
                text = detail,
                style = MovioType.BodySmall,
                color = MovioColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Sheet Aksi Provider sesuai Sapuan v1.4. */
@Composable
fun ProviderActionSheet(
    record: ArtifactRecord,
    update: UpdateCandidate?,
    onDismiss: () -> Unit,
    onOpenDetail: () -> Unit,
    onToggleEnabled: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
) {
    SapuanSheet(onDismissRequest = onDismiss, title = record.name) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = ProviderLabels.authorizationLabel(record.authorization) +
                    " · Bukti: " + ProviderLabels.proofStageLabel(record.proofStage),
                style = MovioType.BodySmall,
                color = MovioColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            SheetActionRow(text = "Buka Rincian", color = MovioColors.TextPrimary, onClick = onOpenDetail)
            if (record.source == "seed" || record.repoId != null) {
                SheetActionRow(
                    text = if (update != null) "Perbarui ke v${update.newVersion}" else "Perbarui",
                    color = MovioColors.TextPrimary,
                    onClick = onUpdate,
                    enabled = update != null,
                )
            }
            SheetActionRow(
                text = if (record.enabled) "Nonaktifkan" else "Aktifkan Lagi",
                color = MovioColors.TextPrimary,
                onClick = onToggleEnabled,
            )
            SheetActionRow(
                text = "Hapus Provider",
                color = MovioColors.TextPrimary,
                onClick = onDelete,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Menonaktifkan atau menghapus provider tidak menghapus judulnya " +
                    "dari Koleksimu — sumbernya saja yang berhenti tampil.",
                style = MovioType.Caption,
                color = MovioColors.TextMuted,
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MovioRadius.Button))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MovioType.ActionLabel,
            color = if (enabled) color else MovioColors.TextDisabled,
        )
    }
}

@Composable
fun DeleteProviderDialog(
    record: ArtifactRecord,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    SapuanDialog(
        onDismissRequest = onDismiss,
        title = "Hapus ${record.name}?",
        bodyText = "Provider ini dihapus dari aplikasi dan tidak akan dipulihkan otomatis. Judul-judulnya di Koleksi tetap tersimpan dan bisa dipasang lagi dari repository asalnya.",
        confirmLabel = "Hapus",
        isDestructive = true,
        onConfirm = onConfirm,
    )
}

@Composable
fun DeleteRepositoryDialog(
    repo: RepositoryRecord,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    SapuanDialog(
        onDismissRequest = onDismiss,
        title = "Hapus repository ${repo.name}?",
        bodyText = "Repository hilang dari daftar, tetapi provider yang sudah terpasang darinya tetap ada dan tetap bisa dipakai.",
        confirmLabel = "Hapus",
        isDestructive = true,
        onConfirm = onConfirm,
    )
}

/**
 * Rincian Provider (desain #19): kartu kepala + baris info + saklar aktif.
 * Satu-satunya layar yang menampilkan seluruh mesin transparansi satu provider.
 */
@Composable
fun ProviderDetailScreen(providerId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var record by remember { mutableStateOf<ArtifactRecord?>(null) }
    var registered by remember { mutableStateOf(false) }
    var repoName by remember { mutableStateOf<String?>(null) }
    var showAuthInfo by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            val store = ProviderRuntime.store(context)
            val found = withContext(Dispatchers.IO) { store.artifactByProviderId(providerId) }
            record = found
            repoName = found?.repoId?.let { id ->
                withContext(Dispatchers.IO) { store.repository(id)?.name }
            }
            val runtime = withContext(Dispatchers.IO) { RuntimeStatus.fetch(context) }
            registered = (runtime as? RuntimeState.Connected)?.providers
                ?.any { it.id == providerId } == true
            loaded = true
        }
    }
    LaunchedEffect(providerId) { reload() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MovioColors.Bg)
            .navigationBarsPadding(),
    ) {
        SubPageHeader(title = "Rincian Provider", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
        val r = record
        if (!loaded) {
            Text(text = "Memuat…", style = MovioType.Body, color = MovioColors.TextSecondary)
        } else if (r == null) {
            Text(
                text = "Provider ini sudah tidak tercatat.",
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MovioRadius.Card))
                    .background(MovioColors.SurfaceRaised)
                    .padding(MovioSpacing.Lg),
            ) {
                Text(text = r.name, style = MovioType.Title, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = "CloudStream · " + if (registered) "Compatible" else "Belum Termuat",
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { showAuthInfo = true },
                ) {
                    Icon(
                        imageVector = if (r.authorization == "verified") CheckCircleIcon else AlertIcon,
                        contentDescription = "Info otorisasi",
                        tint = authorizationColor(r.authorization),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                    Text(
                        text = ProviderLabels.authorizationLabel(r.authorization),
                        style = MovioType.Label,
                        color = authorizationColor(r.authorization),
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            DetailInfoRow("Repository", repoName ?: when (r.source) {
                "seed" -> "Daftar Awal Movio"
                "bundled" -> "Terbundel di aplikasi"
                "file" -> "Berkas lepas"
                else -> "—"
            })
            DetailInfoRow("Versi", if (r.version > 0) "v${r.version}" else "Tidak dinyatakan")
            DetailInfoRow("Kelas akses", ProviderLabels.accessLabel(r.access))
            DetailInfoRow("Hak konten", ProviderLabels.rightsLabel(r.rights))
            DetailInfoRow("Tingkat bukti", ProviderLabels.proofStageLabel(r.proofStage))
            DetailInfoRow(
                "Sumber pemasangan",
                when (r.source) {
                    "seed" -> "Daftar awal bertanda tangan"
                    "repository" -> "Repository"
                    "bundled" -> "Inti terbundel aplikasi"
                    else -> "Berkas"
                },
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MovioRadius.Card))
                    .background(MovioColors.Surface)
                    .padding(MovioSpacing.Lg),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Aktif", style = MovioType.Body, color = MovioColors.TextPrimary)
                    Text(
                        text = if (r.enabled) {
                            "Provider ini melayani katalog dan pencarian."
                        } else {
                            "Provider ini berhenti melayani; judulnya di Koleksi tetap ada."
                        },
                        style = MovioType.BodySmall,
                        color = MovioColors.TextSecondary,
                    )
                }
                SapuanSwitch(
                    checked = r.enabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                ProviderRuntime.registryRepository(context).setEnabled(r, enabled)
                                if (enabled) {
                                    id.movio.app.data.RegistryRestorer.restoreIfNeeded(context)
                                }
                            }
                            reload()
                        }
                    },
                )
            }
        }
        }
    }
    if (showAuthInfo) {
        AuthorizationInfoDialog(onDismiss = { showAuthInfo = false })
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MovioSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MovioType.BodySmall,
            color = MovioColors.TextSecondary,
            modifier = Modifier.width(140.dp),
        )
        Text(
            text = value,
            style = MovioType.Body,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
