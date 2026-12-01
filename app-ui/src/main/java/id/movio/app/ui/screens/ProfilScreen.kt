package id.movio.app.ui.screens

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.IdentityRuntime
import id.movio.app.data.LibraryRuntime
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioTouch
import id.movio.app.ui.theme.MovioType
import id.movio.domain.LocalProfile
import kotlinx.coroutines.launch

/** Kepala layar identitas: chevron kembali + judul. */
@Composable
internal fun IdentityHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = ChevronLeftIcon,
                contentDescription = "Kembali",
                modifier = Modifier.size(22.dp),
            )
        }
        Text(text = title, style = MovioType.Title, color = MovioColors.TextPrimary)
    }
}

@Composable
private fun StatColumn(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value.toString(), style = MovioType.Title, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Xs))
        Text(
            text = label,
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileNavRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = MovioTouch.MinTarget)
            .padding(vertical = MovioSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MovioType.Body, color = MovioColors.TextPrimary)
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = subtitle,
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = ChevronRightIcon,
            contentDescription = null,
            tint = MovioColors.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Profil lokal: marka sebagai avatar, nama yang bisa diubah, statistik
 * nyata dari perpustakaan dan kontak, dan pintu ke Kode Cadangan,
 * Teman Room, dan Pengaturan. Identitas ini hanya hidup di perangkat.
 */
@Composable
fun ProfilScreen(
    onBack: () -> Unit,
    onOpenKodeCadangan: () -> Unit,
    onOpenTemanRoom: () -> Unit,
    onOpenPengaturan: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<LocalProfile?>(null) }
    var watchedCount by remember { mutableStateOf(0) }
    var watchlistCount by remember { mutableStateOf(0) }
    var contactCount by remember { mutableStateOf(0) }
    var showRename by remember { mutableStateOf(false) }
    var nameField by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }

    val identityVersion by IdentityRuntime.version.collectAsState()
    val libraryVersion by LibraryRuntime.version.collectAsState()
    LaunchedEffect(identityVersion, libraryVersion) {
        val identity = IdentityRuntime.read(context) { repo ->
            repo.profile() to repo.contacts().size
        }
        profile = identity.first
        contactCount = identity.second
        val library = LibraryRuntime.read(context) { repo ->
            repo.historyTitles().size to repo.watchlist().size
        }
        watchedCount = library.first
        watchlistCount = library.second
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MovioSpacing.ScreenPadding),
    ) {
        IdentityHeader(title = "Profil", onBack = onBack)
        val current = profile
        if (current != null) {
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MovioColors.SurfaceRaised)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center,
            ) {
                MovioMark(modifier = Modifier.size(48.dp))
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Text(
                text = current.displayName,
                style = MovioType.Title,
                color = MovioColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            OutlinedButton(
                onClick = {
                    nameField = current.displayName
                    renameError = null
                    showRename = true
                },
                shape = RoundedCornerShape(MovioRadius.Chip),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MovioColors.Accent),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = MovioTouch.MinTarget),
            ) {
                Text(text = "Ubah Nama", style = MovioType.Label)
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Text(
                text = "Profil tersimpan di perangkat ini. Bukan akun, tanpa email dan kata sandi.",
                style = MovioType.BodySmall,
                color = MovioColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            Surface(
                color = MovioColors.Surface,
                shape = RoundedCornerShape(MovioRadius.Card),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(vertical = MovioSpacing.Lg)) {
                    StatColumn(watchedCount, "Judul ditonton", Modifier.weight(1f))
                    StatColumn(watchlistCount, "Watchlist", Modifier.weight(1f))
                    StatColumn(contactCount, "Teman Room", Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            ProfileNavRow(
                title = "Kode Cadangan",
                subtitle = "Ekspor dan impor profil",
                onClick = onOpenKodeCadangan,
            )
            HorizontalDivider(color = MovioColors.Line)
            ProfileNavRow(
                title = "Teman Room",
                subtitle = if (contactCount > 0) "$contactCount kontak tersimpan" else "Belum ada kontak",
                onClick = onOpenTemanRoom,
            )
            HorizontalDivider(color = MovioColors.Line)
            ProfileNavRow(
                title = "Pengaturan",
                subtitle = null,
                onClick = onOpenPengaturan,
            )
            HorizontalDivider(color = MovioColors.Line)
        }
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            containerColor = MovioColors.Surface,
            title = {
                Text(text = "Ubah Nama", style = MovioType.Headline, color = MovioColors.TextPrimary)
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = {
                            nameField = it.take(60)
                            renameError = null
                        },
                        singleLine = true,
                        textStyle = MovioType.Body.copy(color = MovioColors.TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MovioColors.Accent,
                            unfocusedBorderColor = MovioColors.Line,
                            cursorColor = MovioColors.Accent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (nameField.length >= 60) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        Text(
                            text = "Maksimal 60 huruf.",
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                        )
                    }
                    renameError?.let { error ->
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        Text(text = error, style = MovioType.BodySmall, color = MovioColors.Danger)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val error = try {
                                IdentityRuntime.read(context) { it.rename(nameField) }
                            } catch (e: Exception) {
                                "Nama belum tersimpan. Coba lagi."
                            }
                            if (error == null) {
                                showRename = false
                            } else {
                                renameError = error
                            }
                        }
                    },
                ) {
                    Text(text = "Simpan", style = MovioType.Label, color = MovioColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) {
                    Text(text = "Batal", style = MovioType.Label, color = MovioColors.TextSecondary)
                }
            },
        )
    }
}
