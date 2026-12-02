package id.movio.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.movio.app.data.IncidentLog
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioTouch
import id.movio.app.ui.theme.MovioType
import id.movio.domain.IncidentEntry
import id.movio.domain.Incidents

/**
 * Log insiden: catatan kejadian penting yang tersimpan hanya di
 * perangkat ini — aplikasi berhenti, pemulihan data, dan kegagalan
 * besar lain — supaya pengguna (atau siapa pun yang membantunya) bisa
 * melihat apa yang terjadi tanpa menebak. Dari sini log bisa dibagikan
 * sebagai teks atau dihapus seluruhnya. Tidak ada yang dikirim ke mana
 * pun oleh aplikasi.
 */
@Composable
fun LogInsidenScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(IncidentLog.readAll(context)) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Sm),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = ChevronLeftIcon,
                    contentDescription = "Kembali",
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(text = "Log insiden", style = MovioType.Title, color = MovioColors.TextPrimary)
        }

        if (entries.isEmpty()) {
            EmptyState(
                title = "Belum ada insiden",
                message = "Tidak ada kejadian penting yang tercatat di perangkat ini. Bila nanti aplikasi berhenti mendadak atau data dipulihkan, catatannya muncul di sini.",
                actionLabel = "Kembali",
                onAction = onBack,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MovioSpacing.ScreenPadding),
            ) {
                Text(
                    text = "${entries.size} catatan · hanya tersimpan di perangkat ini",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, IncidentLog.exportText(context))
                    }
                    context.startActivity(Intent.createChooser(send, "Bagikan log insiden"))
                }) {
                    Text(text = "Bagikan", style = MovioType.Label, color = MovioColors.Accent)
                }
                TextButton(onClick = { confirmClear = true }) {
                    Text(text = "Hapus semua", style = MovioType.Label, color = MovioColors.Danger)
                }
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(entries) { entry ->
                    IncidentRow(entry)
                    HorizontalDivider(color = MovioColors.Line)
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(text = "Hapus semua catatan insiden?") },
            text = {
                Text(
                    text = "Seluruh log insiden di perangkat ini dihapus dan tidak bisa dikembalikan. Kejadian baru sesudah ini tetap dicatat seperti biasa.",
                    style = MovioType.Body,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    IncidentLog.clear(context)
                    entries = emptyList()
                    confirmClear = false
                }) {
                    Text(text = "Hapus", color = MovioColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(text = "Batal")
                }
            },
        )
    }
}

/** Satu catatan: jenis + waktu, judul, rincian yang bisa dibuka-tutup. */
@Composable
private fun IncidentRow(entry: IncidentEntry) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = entry.detail.isNotBlank()) { expanded = !expanded }
            .heightIn(min = MovioTouch.MinTarget)
            .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Md),
    ) {
        Text(
            text = "${Incidents.kindLabel(entry.kind)} · ${IncidentLog.formatTime(entry.atMs)}",
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Xs))
        Text(text = entry.title, style = MovioType.Body, color = MovioColors.TextPrimary)
        if (expanded && entry.detail.isNotBlank()) {
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(text = entry.detail, style = MovioType.BodySmall, color = MovioColors.TextSecondary)
        } else if (entry.detail.isNotBlank()) {
            Text(
                text = "Ketuk untuk rincian",
                style = MovioType.Caption,
                color = MovioColors.TextDisabled,
            )
        }
    }
}
