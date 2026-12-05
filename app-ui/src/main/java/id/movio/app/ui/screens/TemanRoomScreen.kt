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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.SapuanPrimaryButton
import id.movio.app.ui.components.SapuanSecondaryButton
import id.movio.app.ui.components.SapuanSheet
import id.movio.app.data.IdentityRepository
import id.movio.app.data.IdentityRuntime
import id.movio.app.data.RoomContactRow
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import kotlinx.coroutines.launch

/** Keadaan sheet kontak: tertutup, tambah baru, atau ubah kontak yang ada. */
private sealed interface ContactSheetState {
    data object Closed : ContactSheetState
    data object Add : ContactSheetState
    data class Edit(val contact: RoomContactRow) : ContactSheetState
}

/**
 * Teman Room: buku alamat lokal berisi nama dan kode teman. Kontak
 * ditambah, diubah, dan dihapus dari sini; tidak ada undangan yang
 * dikirim dan tidak ada jaringan yang dipakai.
 */
@Composable
fun TemanRoomScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<RoomContactRow>?>(null) }
    var sheet by remember { mutableStateOf<ContactSheetState>(ContactSheetState.Closed) }
    var nameField by remember { mutableStateOf("") }
    var codeField by remember { mutableStateOf("") }
    var sheetError by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<RoomContactRow?>(null) }

    val identityVersion by IdentityRuntime.version.collectAsState()
    LaunchedEffect(identityVersion) {
        contacts = IdentityRuntime.read(context) { it.contacts() }
    }

    fun openSheet(next: ContactSheetState) {
        sheet = next
        sheetError = null
        when (next) {
            ContactSheetState.Closed, ContactSheetState.Add -> {
                nameField = ""
                codeField = ""
            }
            is ContactSheetState.Edit -> {
                nameField = next.contact.name
                codeField = next.contact.friendCode
            }
        }
    }

    fun saveContact() {
        val current = sheet
        scope.launch {
            val result = try {
                IdentityRuntime.read(context) { repo ->
                    when (current) {
                        is ContactSheetState.Edit ->
                            repo.updateContact(current.contact.contactId, nameField, codeField)
                        else -> repo.addContact(nameField, codeField)
                    }
                }
            } catch (e: Exception) {
                IdentityRepository.ContactResult.Rejected("Kontak belum tersimpan. Coba lagi.")
            }
            when (result) {
                IdentityRepository.ContactResult.Ok -> sheet = ContactSheetState.Closed
                is IdentityRepository.ContactResult.Rejected -> sheetError = result.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg)
            .navigationBarsPadding(),
    ) {
        IdentityHeader(title = "Teman Room", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding, vertical = 6.dp)) {
            Text(
                text = "Kontak dari kode teman yang kamu terima. Tersimpan di perangkat ini, bukan akun.",
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
        }
        val list = contacts
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyState(
                title = "Belum ada Teman Room",
                message = "Tambahkan kontak dari kode teman yang kamu terima, supaya mudah ditemukan lagi.",
                actionLabel = "Tambah Kontak",
                onAction = { openSheet(ContactSheetState.Add) },
                modifier = Modifier.weight(1f),
            )
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = MovioSpacing.ScreenPadding),
                ) {
                    items(list, key = { it.contactId }) { contact ->
                        Surface(
                            color = MovioColors.Surface,
                            shape = RoundedCornerShape(MovioRadius.Card),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openSheet(ContactSheetState.Edit(contact)) },
                        ) {
                            Row(
                                modifier = Modifier.padding(MovioSpacing.Lg),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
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
                                        text = contact.name,
                                        style = MovioType.Body,
                                        color = MovioColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                                    Text(
                                        text = contact.friendCode,
                                        style = MovioType.Caption,
                                        color = MovioColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    }
                    item {
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        SapuanSecondaryButton(
                            text = "+ Tambah via Kode Teman",
                            onClick = { openSheet(ContactSheetState.Add) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                        Text(
                            text = "Teman Room tersimpan di perangkat ini, bukan akun.",
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                    }
                }
            }
        }
    }

    if (sheet != ContactSheetState.Closed) {
        val editing = (sheet as? ContactSheetState.Edit)?.contact
        SapuanSheet(
            onDismissRequest = { sheet = ContactSheetState.Closed },
            title = if (editing == null) "Tambah Kontak" else "Ubah Kontak",
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                OutlinedTextField(
                    value = nameField,
                    onValueChange = {
                        nameField = it.take(60)
                        sheetError = null
                    },
                    label = {
                        Text(text = "Nama", style = MovioType.BodySmall, color = MovioColors.TextSecondary)
                    },
                    singleLine = true,
                    textStyle = MovioType.Body.copy(color = MovioColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MovioColors.Accent,
                        unfocusedBorderColor = MovioColors.LineStrong,
                        cursorColor = MovioColors.Accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
                OutlinedTextField(
                    value = codeField,
                    onValueChange = {
                        codeField = it.take(64)
                        sheetError = null
                    },
                    label = {
                        Text(
                            text = "Kode teman",
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                        )
                    },
                    singleLine = true,
                    textStyle = MovioType.Body.copy(color = MovioColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MovioColors.Accent,
                        unfocusedBorderColor = MovioColors.LineStrong,
                        cursorColor = MovioColors.Accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                sheetError?.let { error ->
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Text(text = error, style = MovioType.BodySmall, color = MovioColors.TextValue)
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                SapuanPrimaryButton(
                    text = "Simpan",
                    onClick = { saveContact() },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (editing != null) {
                    TextButton(
                        onClick = { deleteTarget = editing },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = "Hapus kontak",
                            style = MovioType.Label,
                            color = MovioColors.TextValue,
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        SapuanDialog(
            onDismissRequest = { deleteTarget = null },
            title = "Hapus ${target.name} dari Teman Room?",
            bodyText = "Kontak ini akan dihapus dari perangkat ini.",
            confirmLabel = "Hapus",
            isDestructive = true,
            onConfirm = {
                deleteTarget = null
                sheet = ContactSheetState.Closed
                scope.launch {
                    IdentityRuntime.read(context) { it.deleteContact(target.contactId) }
                }
            },
        )
    }
}
