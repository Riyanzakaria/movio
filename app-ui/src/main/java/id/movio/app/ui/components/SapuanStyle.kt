package id.movio.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioMotion
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioType

/**
 * Inset atas yang wajib dipakai semua header melayang: gabungan status bar
 * dan potongan layar. statusBarsPadding() polos hanya membaca status bar,
 * jadi di HP dengan kamera lubang/teardrop header bisa tergambar masuk ke
 * zona jam & baterai; gabungan ini mengambil yang lebih tinggi dari keduanya.
 */
@Composable
fun Modifier.movioTopInsetPadding(): Modifier =
    windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))

/**
 * Header tab utama seragam untuk Beranda, Cari, Koleksi, dan Provider:
 * Logo M 38dp + judul tab 21sp + tombol Pengaturan 32dp di kanan.
 */
@Composable
fun MovioTabHeader(
    title: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = MovioColors.Bg,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .movioTopInsetPadding()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MovioMark(modifier = Modifier.size(38.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MovioType.TitleHeader,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = SettingsIcon,
                contentDescription = "Pengaturan",
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

/**
 * Header sub-halaman untuk seluruh turunan Pengaturan, Profil, Log Insiden, Kode Cadangan:
 * lingkaran kembali Ø40 (#17171F) + judul halaman 21sp.
 */
@Composable
fun SubPageHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .movioTopInsetPadding()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MovioColors.SurfaceRaised)
                .border(1.dp, MovioColors.LineStrong, CircleShape)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ChevronLeftIcon,
                contentDescription = "Kembali",
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MovioType.TitleHeader,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/**
 * Saklar netral seragam DS v1.4 sesuai spesimen Provider & Pengaturan:
 * ON -> track #EDEDF2 + thumb #0A0A0E; OFF -> track #26262F + thumb #9A9AA6.
 */
@Composable
fun SapuanSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> MovioColors.SurfaceChip
            checked -> MovioColors.ActivePill
            else -> MovioColors.SwitchOffTrack
        },
        animationSpec = tween(durationMillis = MovioMotion.MicroMs),
        label = "switch-track",
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> MovioColors.TextDisabled
            checked -> MovioColors.OnActivePill
            else -> MovioColors.SwitchOffThumb
        },
        animationSpec = tween(durationMillis = MovioMotion.MicroMs),
        label = "switch-thumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = tween(durationMillis = MovioMotion.MicroMs),
        label = "switch-offset",
    )

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 28.dp)
            .clip(RoundedCornerShape(MovioRadius.Chip))
            .background(trackColor)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
fun SapuanPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(MovioRadius.Chip),
        colors = ButtonDefaults.buttonColors(
            containerColor = MovioColors.Accent,
            contentColor = MovioColors.OnAccent,
            disabledContainerColor = MovioColors.SurfaceChip,
            disabledContentColor = MovioColors.TextDisabled,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .height(50.dp)
            .movioPressScale(interaction),
    ) {
        Text(
            text = text,
            style = MovioType.ActionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SapuanSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(MovioRadius.Chip),
        colors = ButtonDefaults.buttonColors(
            containerColor = MovioColors.SurfaceChip,
            contentColor = MovioColors.TextPrimary,
            disabledContainerColor = MovioColors.SurfaceRaised,
            disabledContentColor = MovioColors.TextDisabled,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .height(50.dp)
            .border(1.dp, MovioColors.LineSheet, RoundedCornerShape(MovioRadius.Chip))
            .movioPressScale(interaction),
    ) {
        Text(
            text = text,
            style = MovioType.ActionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SapuanDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(MovioRadius.Chip),
        colors = ButtonDefaults.buttonColors(
            containerColor = MovioColors.Destructive,
            contentColor = MovioColors.TextPrimary,
            disabledContainerColor = MovioColors.SurfaceChip,
            disabledContentColor = MovioColors.TextDisabled,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .height(50.dp)
            .movioPressScale(interaction),
    ) {
        Text(
            text = text,
            style = MovioType.ActionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Dialog seragam sesuai spesimen-dialog.html: scrim rgba(4,4,7,.64),
 * permukaan #17171F, border #2A2A35, radius 20dp, tombol pil 50dp,
 * tombol bata #9E3D34 hanya untuk aksi destruktif permanen/menimpa.
 */
@Composable
private fun ConfigureEdgeToEdgeDialog() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        WindowInsetsControllerCompat(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }
}

@Composable
fun SapuanDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String? = "Batal",
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    bodyText: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ConfigureEdgeToEdgeDialog()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MovioScrim.Modal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MovioRadius.Sheet))
                    .background(MovioColors.SurfaceRaised)
                    .border(1.dp, MovioColors.LineSheet, RoundedCornerShape(MovioRadius.Sheet))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = 20.dp, vertical = 22.dp),
            ) {
                Text(
                    text = title,
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                )
                if (!bodyText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = bodyText,
                        style = MovioType.Body,
                        color = MovioColors.TextSecondary,
                    )
                }
                if (content != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    content()
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (dismissLabel != null) {
                        SapuanSecondaryButton(
                            text = dismissLabel,
                            onClick = onDismissRequest,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (isDestructive) {
                        SapuanDestructiveButton(
                            text = confirmLabel,
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        SapuanPrimaryButton(
                            text = confirmLabel,
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bottom sheet seragam sesuai spesimen-dialog.html:
 * #17171F, sudut atas 20dp, border #2A2A35, handle bar #2A2A35, di atas scrim rgba(4,4,7,.64).
 */
@Composable
fun SapuanSheet(
    onDismissRequest: () -> Unit,
    title: String? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ConfigureEdgeToEdgeDialog()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MovioScrim.Modal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val shape = RoundedCornerShape(topStart = MovioRadius.Sheet, topEnd = MovioRadius.Sheet)
            val colModifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MovioColors.SurfaceRaised)
                .border(1.dp, MovioColors.LineSheet, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 20.dp)
                .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }

            Column(modifier = colModifier) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 40.dp, height = 4.5.dp)
                        .clip(RoundedCornerShape(MovioRadius.Chip))
                        .background(Color(0xFF3A3A44)),
                )
                if (!title.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = title,
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }
                content()
            }
        }
    }
}

@Composable
fun SapuanCenteredNote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MovioType.Caption,
        color = MovioColors.TextMuted,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    )
}
