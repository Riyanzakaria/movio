package id.movio.app.ui.screens

import android.content.ClipboardManager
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import id.movio.app.data.IdentityRepository
import id.movio.app.data.IdentityRuntime
import id.movio.app.data.ImportCodeLaunchStore
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.CheckCircleIcon
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioTouch
import id.movio.app.ui.theme.MovioType
import id.movio.domain.BackupCode
import kotlinx.coroutines.launch

/** Kalimat pengguna untuk tiap jenis kode yang ditolak saat pemeriksaan. */
private fun importErrorMessage(kind: BackupCode.Kind): String = when (kind) {
    BackupCode.Kind.EMPTY -> "Tempel kode cadangan dulu."
    BackupCode.Kind.NOT_A_CODE -> "Ini bukan kode cadangan Movio. Periksa lagi kode yang kamu tempel."
    BackupCode.Kind.UNKNOWN_VERSION ->
        "Kode ini dibuat oleh Movio yang lebih baru. Perbarui Movio untuk memulihkannya."
    BackupCode.Kind.BAD_ENCODING, BackupCode.Kind.CHECKSUM_MISMATCH ->
        "Kode ini rusak atau terpotong. Salin ulang kode lengkapnya dari perangkat asal."
    BackupCode.Kind.DAMAGED_PAYLOAD -> "Isi kode ini tidak bisa dibaca. Periksa lagi kode yang kamu tempel."
}

@Composable
private fun ImportErrorCard(message: String) {
    Surface(
        color = MovioColors.Surface,
        shape = RoundedCornerShape(MovioRadius.Card),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(MovioSpacing.Lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AlertIcon,
                contentDescription = null,
                tint = MovioColors.Danger,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.size(MovioSpacing.Md))
            Text(text = message, style = MovioType.BodySmall, color = MovioColors.TextPrimary)
        }
    }
}

@Composable
private fun ImportModeRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .heightIn(min = MovioTouch.MinTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(
                selectedColor = MovioColors.Accent,
                unselectedColor = MovioColors.TextSecondary,
            ),
        )
        Text(text = label, style = MovioType.Body, color = MovioColors.TextPrimary)
    }
}

/**
 * Impor kode cadangan: tempel, periksa tanpa menulis apa pun, lihat
 * pratinjau, pilih Gabungkan atau Timpa, lalu pulihkan dalam satu
 * terapan. Kode rusak ditolak dengan kalimat sesuai jenis kerusakannya
 * dan data perangkat ini tidak berubah.
 */
@Composable
fun ImporKodeScreen(
    onBack: () -> Unit,
    onOpenProfil: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var field by remember {
        mutableStateOf(ImportCodeLaunchStore.pending ?: "")
    }
    // Nilai awal dari jalur uji sudah diambil; kosongkan simpanan supaya
    // tidak terisi ulang pada kunjungan berikutnya.
    remember { ImportCodeLaunchStore.pending = null }
    var fieldMessage by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf<IdentityRepository.ImportInspection.Ready?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var replaceProfile by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    var currentName by remember { mutableStateOf("") }
    var successSummary by remember { mutableStateOf<String?>(null) }
    var applyFailed by remember { mutableStateOf(false) }

    fun invalidateCheck() {
        ready = null
        errorMessage = null
        successSummary = null
        applyFailed = false
    }

    fun applyImport() {
        val inspection = ready ?: return
        scope.launch {
            try {
                IdentityRuntime.read(context) {
                    it.applyImport(inspection.payload, replaceProfile)
                }
                val now = IdentityRuntime.read(context) { repo ->
                    repo.profile().displayName to repo.contacts().size
                }
                successSummary = "Nama sekarang: ${now.first} · Kontak: ${now.second}"
                ready = null
                errorMessage = null
                applyFailed = false
            } catch (e: Exception) {
                applyFailed = true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MovioSpacing.ScreenPadding),
    ) {
        IdentityHeader(title = "Impor Kode", onBack = onBack)
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        Text(
            text = "Pulihkan profil dan kontak dari kode cadangan perangkat lain.",
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        OutlinedTextField(
            value = field,
            onValueChange = {
                field = it
                fieldMessage = null
                invalidateCheck()
            },
            placeholder = {
                Text(
                    text = "Tempel kode cadangan di sini",
                    style = MovioType.Body,
                    color = MovioColors.TextSecondary,
                )
            },
            textStyle = MovioType.Body.copy(color = MovioColors.TextPrimary),
            minLines = 5,
            maxLines = 8,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MovioColors.Accent,
                unfocusedBorderColor = MovioColors.Line,
                cursorColor = MovioColors.Accent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        fieldMessage?.let { message ->
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(text = message, style = MovioType.BodySmall, color = MovioColors.Danger)
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Md))
        Row(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    fieldMessage = null
                    if (field.isBlank()) {
                        fieldMessage = importErrorMessage(BackupCode.Kind.EMPTY)
                        ready = null
                        errorMessage = null
                        return@Button
                    }
                    scope.launch {
                        when (val result = IdentityRuntime.read(context) { it.inspectImport(field) }) {
                            is IdentityRepository.ImportInspection.Rejected -> {
                                ready = null
                                successSummary = null
                                errorMessage = importErrorMessage(result.kind)
                            }
                            is IdentityRepository.ImportInspection.Ready -> {
                                ready = result
                                errorMessage = null
                                successSummary = null
                                applyFailed = false
                                replaceProfile = false
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(MovioRadius.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MovioColors.Accent,
                    contentColor = MovioColors.OnAccent,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
            ) {
                Text(text = "Periksa Kode", style = MovioType.Label)
            }
            Spacer(modifier = Modifier.size(MovioSpacing.Sm))
            OutlinedButton(
                onClick = {
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clipText = clipboard?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (clipText.isNullOrEmpty()) {
                        fieldMessage = "Papan klip kosong. Salin dulu kode dari perangkat asal."
                    } else {
                        field = clipText
                        fieldMessage = null
                        invalidateCheck()
                    }
                },
                shape = RoundedCornerShape(MovioRadius.Button),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MovioColors.TextPrimary),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
            ) {
                Text(text = "Tempel", style = MovioType.Label)
            }
        }

        errorMessage?.let { message ->
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            ImportErrorCard(message)
        }

        if (applyFailed) {
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            ImportErrorCard("Pemulihan gagal. Data di perangkat ini tidak berubah.")
        }

        ready?.let { inspection ->
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Surface(
                color = MovioColors.Surface,
                shape = RoundedCornerShape(MovioRadius.Card),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(MovioSpacing.Lg)) {
                    Text(
                        text = "KODE DITEMUKAN",
                        style = MovioType.Label,
                        color = MovioColors.TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MovioColors.SurfaceRaised),
                            contentAlignment = Alignment.Center,
                        ) {
                            MovioMark(modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.size(MovioSpacing.Md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = inspection.payload.profileName,
                                style = MovioType.Headline,
                                color = MovioColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                            val total = inspection.payload.contacts.size
                            Text(
                                text = if (total == 0) {
                                    "Tidak ada kontak di kode ini."
                                } else {
                                    "$total kontak · ${inspection.newContacts} baru, " +
                                        "${inspection.existingContacts} sudah ada"
                                },
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    ImportModeRow(
                        label = "Gabungkan dengan profil ini",
                        selected = !replaceProfile,
                        onSelect = { replaceProfile = false },
                    )
                    ImportModeRow(
                        label = "Timpa profil ini",
                        selected = replaceProfile,
                        onSelect = { replaceProfile = true },
                    )
                    if (!replaceProfile) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        Text(
                            text = "Penggabungan tidak menghapus data yang sudah ada di perangkat ini.",
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Button(
                onClick = {
                    if (replaceProfile) {
                        scope.launch {
                            currentName = IdentityRuntime.read(context) { it.profile().displayName }
                            showOverwriteConfirm = true
                        }
                    } else {
                        applyImport()
                    }
                },
                shape = RoundedCornerShape(MovioRadius.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MovioColors.Accent,
                    contentColor = MovioColors.OnAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Text(text = "Pulihkan Profil", style = MovioType.Label)
            }
        }

        successSummary?.let { summaryText ->
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Surface(
                color = MovioColors.Surface,
                shape = RoundedCornerShape(MovioRadius.Card),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(MovioSpacing.Lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = CheckCircleIcon,
                            contentDescription = null,
                            tint = MovioColors.Success,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.size(MovioSpacing.Md))
                        Text(
                            text = "Profil dipulihkan.",
                            style = MovioType.Headline,
                            color = MovioColors.TextPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Text(
                        text = summaryText,
                        style = MovioType.Caption,
                        color = MovioColors.TextSecondary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Button(
                onClick = onOpenProfil,
                shape = RoundedCornerShape(MovioRadius.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MovioColors.Accent,
                    contentColor = MovioColors.OnAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Text(text = "Lihat Profil", style = MovioType.Label)
            }
        }
    }

    if (showOverwriteConfirm) {
        val codeName = ready?.payload?.profileName ?: ""
        AlertDialog(
            onDismissRequest = { showOverwriteConfirm = false },
            containerColor = MovioColors.Surface,
            title = {
                Text(text = "Timpa profil ini?", style = MovioType.Headline, color = MovioColors.TextPrimary)
            },
            text = {
                Text(
                    text = "Nama profilmu sekarang “$currentName” akan diganti menjadi " +
                        "“$codeName”. Kontak akan digabungkan.",
                    style = MovioType.Body,
                    color = MovioColors.TextPrimary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverwriteConfirm = false
                        applyImport()
                    },
                ) {
                    Text(text = "Timpa", style = MovioType.Label, color = MovioColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteConfirm = false }) {
                    Text(text = "Batal", style = MovioType.Label, color = MovioColors.TextSecondary)
                }
            },
        )
    }
}
