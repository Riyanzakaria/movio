package id.movio.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.IdentityRuntime
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioTouch
import id.movio.app.ui.theme.MovioType

/**
 * Ekspor kode cadangan: satu kode teks berisi profil dan kontak Teman
 * Room. Kode bisa disalin atau dibagikan; tidak ada kode QR di layar
 * ini karena jalur teks adalah jalur yang bekerja penuh.
 */
@Composable
fun KodeCadanganScreen(
    onBack: () -> Unit,
    onOpenImpor: () -> Unit,
) {
    val context = LocalContext.current
    var code by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var copyMessage by remember { mutableStateOf<String?>(null) }
    var copyFailed by remember { mutableStateOf(false) }
    var shareMessage by remember { mutableStateOf<String?>(null) }

    val identityVersion by IdentityRuntime.version.collectAsState()
    LaunchedEffect(identityVersion) {
        code = IdentityRuntime.read(context) { it.exportCode() }
    }

    fun copyCode() {
        val current = code ?: return
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Kode cadangan Movio", current))
            copyFailed = false
            copyMessage = "Kode tersalin."
        } catch (e: Exception) {
            copyFailed = true
            copyMessage = "Tidak bisa menyalin otomatis. Tahan kode di atas, lalu salin manual."
        }
    }

    fun shareCode() {
        val current = code ?: return
        shareMessage = null
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, current)
        }
        try {
            context.startActivity(Intent.createChooser(send, "Bagikan kode cadangan"))
        } catch (e: ActivityNotFoundException) {
            shareMessage = "Tidak ada aplikasi untuk membagikan kode. Pakai Salin Kode."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg)
            .navigationBarsPadding(),
    ) {
        IdentityHeader(title = "Kode Cadangan", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MovioSpacing.ScreenPadding, vertical = 8.dp),
        ) {
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = "Satu kode berisi profil dan kontak Teman Room-mu. Simpan kode ini untuk pindah HP.",
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
        )
        val current = code
        if (current != null) {
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Surface(
                color = MovioColors.Surface,
                shape = RoundedCornerShape(MovioRadius.Card),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(MovioSpacing.Lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = { copyCode() },
                            modifier = Modifier.heightIn(min = MovioTouch.MinTarget),
                        ) {
                            Text(text = "Salin", style = MovioType.Label, color = MovioColors.Accent)
                        }
                    }
                    SelectionContainer {
                        Text(
                            text = current,
                            style = MovioType.BodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MovioColors.TextPrimary,
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.heightIn(min = MovioTouch.MinTarget),
            ) {
                Text(
                    text = if (expanded) "Tutup kode lengkap" else "Lihat kode lengkap",
                    style = MovioType.Label,
                    color = MovioColors.Accent,
                )
            }
            Button(
                onClick = { copyCode() },
                shape = RoundedCornerShape(MovioRadius.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MovioColors.Accent,
                    contentColor = MovioColors.OnAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Text(text = "Salin Kode", style = MovioType.Label)
            }
            copyMessage?.let { message ->
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(
                    text = message,
                    style = MovioType.Caption,
                    color = if (copyFailed) MovioColors.TextValue else MovioColors.TextPrimary,
                )
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            OutlinedButton(
                onClick = { shareCode() },
                shape = RoundedCornerShape(MovioRadius.Button),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MovioColors.TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Text(text = "Bagikan Kode", style = MovioType.Label)
            }
            shareMessage?.let { message ->
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(text = message, style = MovioType.Caption, color = MovioColors.TextValue)
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Surface(
                color = MovioColors.SurfaceRaised,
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
                        tint = MovioColors.TextValue,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.size(MovioSpacing.Md))
                    Text(
                        text = "Siapa pun dengan kode ini dapat memulihkan profilmu. Simpan baik-baik.",
                        style = MovioType.BodySmall,
                        color = MovioColors.TextPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            TextButton(
                onClick = onOpenImpor,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = MovioTouch.MinTarget),
            ) {
                Text(
                    text = "Punya kode dari perangkat lain? Impor kode",
                    style = MovioType.Label,
                    color = MovioColors.Accent,
                )
            }
        }
        }
    }
}
