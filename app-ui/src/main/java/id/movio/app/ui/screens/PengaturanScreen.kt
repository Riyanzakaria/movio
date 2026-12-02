package id.movio.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.imageLoader
import id.movio.app.BuildConfig
import id.movio.app.data.AppSettings
import id.movio.app.data.EpisodeFrameStore
import id.movio.app.data.SapuanLogic
import id.movio.app.data.TmdbRepository
import id.movio.app.ui.components.CheckIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.SapuanSheet
import id.movio.app.ui.components.SapuanSwitch
import id.movio.app.ui.components.SubPageHeader
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsSubPage {
    MAIN,
    SUBTITLE,
    DOWNLOADS,
    ABOUT,
}

@Composable
fun PengaturanScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onBack: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenIncidentLog: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf(SettingsSubPage.MAIN) }
    var showAdultConfirm by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showSubtitleLangSheet by remember { mutableStateOf(false) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }

    val settingsVersion by AppSettings.version.collectAsState()
    val subPrefs = remember(settingsVersion) { AppSettings.subtitlePreferences(context) }

    fun refreshCacheSize() {
        scope.launch {
            val total = withContext(Dispatchers.IO) {
                EpisodeFrameStore.cacheSizeBytes(context) +
                    TmdbRepository.cacheSizeBytes(context) +
                    (context.cacheDir.resolve("image_cache").takeIf { it.exists() }
                        ?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L)
            }
            cacheBytes = total
        }
    }

    LaunchedEffect(page) {
        if (page == SettingsSubPage.MAIN) refreshCacheSize()
    }

    BackHandler(enabled = page != SettingsSubPage.MAIN) {
        page = SettingsSubPage.MAIN
    }

    when (page) {
        SettingsSubPage.MAIN -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MovioColors.Bg)
                    .navigationBarsPadding(),
            ) {
                SubPageHeader(title = "Pengaturan", onBack = onBack)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 28.dp),
                ) {
                    SettingsSectionTitle("Tontonan")
                    SettingsCardGroup {
                        SettingsNavRow(
                            title = "Subtitle",
                            subtitle = "Bahasa, ukuran, dan gaya teks",
                            trailingValue = if (subPrefs.enabled) subPrefs.language else "Mati",
                            onClick = { page = SettingsSubPage.SUBTITLE },
                        )
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!filter.showAdult) {
                                        showAdultConfirm = true
                                    } else {
                                        AppSettings.setShowAdult(context, false)
                                        onFilterChange(filter.copy(showAdult = false))
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Konten Dewasa",
                                    style = MovioType.CardTitle,
                                    color = MovioColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Sertakan judul bertanda 18+ dalam daftar",
                                    style = MovioType.CardState,
                                    color = MovioColors.TextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            SapuanSwitch(
                                checked = filter.showAdult,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable) {
                                        showAdultConfirm = true
                                    } else {
                                        AppSettings.setShowAdult(context, false)
                                        onFilterChange(filter.copy(showAdult = false))
                                    }
                                },
                            )
                        }
                    }

                    SettingsSectionTitle("Data di Perangkat")
                    SettingsCardGroup {
                        SettingsNavRow(
                            title = "Unduhan",
                            subtitle = "Kelola tontonan yang tersimpan luring",
                            trailingValue = "Kosong",
                            onClick = { page = SettingsSubPage.DOWNLOADS },
                        )
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cache & Bingkai Episode",
                                    style = MovioType.CardTitle,
                                    color = MovioColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = cacheNotice ?: "Terpakai ${SapuanLogic.formatByteSize(cacheBytes)}",
                                    style = MovioType.CardState,
                                    color = MovioColors.TextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(MovioRadius.Chip))
                                    .background(MovioColors.SurfaceChip)
                                    .border(1.dp, MovioColors.LineStrong, RoundedCornerShape(MovioRadius.Chip))
                                    .clickable(enabled = cacheBytes > 0L) { showClearCacheConfirm = true }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = "Bersihkan",
                                    style = MovioType.Label,
                                    color = if (cacheBytes > 0L) MovioColors.TextPrimary else MovioColors.TextDisabled,
                                )
                            }
                        }
                        SettingsDivider()
                        SettingsNavRow(
                            title = "Log Insiden",
                            subtitle = "Catatan gangguan runtime dan pemulihan",
                            onClick = onOpenIncidentLog,
                        )
                    }

                    SettingsSectionTitle("Profil Lokal")
                    SettingsCardGroup {
                        SettingsNavRow(
                            title = "Kode Cadangan",
                            subtitle = "Ekspor profil dan kontak ke perangkat lain",
                            onClick = onOpenExport,
                        )
                        SettingsDivider()
                        SettingsNavRow(
                            title = "Pulihkan dari Kode",
                            subtitle = "Tempel kode cadangan dari perangkat lama",
                            onClick = onOpenImport,
                        )
                    }

                    SettingsSectionTitle("Lainnya")
                    SettingsCardGroup {
                        SettingsNavRow(
                            title = "Tentang Movio",
                            subtitle = "Lisensi terbuka, sumber kode, dan atribusi",
                            onClick = { page = SettingsSubPage.ABOUT },
                        )
                    }
                }
            }
        }

        SettingsSubPage.SUBTITLE -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MovioColors.Bg)
                    .navigationBarsPadding(),
            ) {
                SubPageHeader(title = "Subtitle", onBack = { page = SettingsSubPage.MAIN })

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 28.dp),
                ) {
                    SettingsSectionTitle("Setelan Pemutaran")
                    SettingsCardGroup {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { AppSettings.setSubtitleEnabled(context, !subPrefs.enabled) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tampilkan Subtitle Otomatis",
                                    style = MovioType.CardTitle,
                                    color = MovioColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (subPrefs.enabled) "Subtitle aktif saat sumber menyediakannya" else "Dimatikan secara bawaan",
                                    style = MovioType.CardState,
                                    color = MovioColors.TextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            SapuanSwitch(
                                checked = subPrefs.enabled,
                                onCheckedChange = { AppSettings.setSubtitleEnabled(context, it) },
                            )
                        }
                        SettingsDivider()
                        SettingsNavRow(
                            title = "Bahasa Utama",
                            subtitle = "Dipilih terlebih dulu jika tersedia dari sumber",
                            trailingValue = subPrefs.language,
                            onClick = { showSubtitleLangSheet = true },
                        )
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gaya Latar",
                                    style = MovioType.CardTitle,
                                    color = MovioColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Teks putih bergaris tepi — tanpa kotak blok hitam",
                                    style = MovioType.CardState,
                                    color = MovioColors.TextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Tanpa latar",
                                style = MovioType.BodySmall,
                                color = MovioColors.TextSecondary,
                            )
                        }
                    }

                    SettingsSectionTitle("Ukuran Teks")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(46.dp)
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(MovioColors.SurfaceRaised)
                            .border(1.dp, MovioColors.LineStrong, RoundedCornerShape(MovioRadius.Chip))
                            .padding(4.dp),
                    ) {
                        for (opt in AppSettings.SubtitleTextSize.entries) {
                            val selected = subPrefs.size == opt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(MovioRadius.Chip))
                                    .background(if (selected) MovioColors.ActivePill else Color.Transparent)
                                    .clickable { AppSettings.setSubtitleSize(context, opt) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MovioType.Label,
                                    color = if (selected) MovioColors.OnActivePill else MovioColors.TextSecondary,
                                )
                            }
                        }
                    }

                    SettingsSectionTitle("Pratinjau")
                    SubtitleLivePreviewCard(prefs = subPrefs)

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Pratinjau ini mencerminkan gaya nyata pemutar: huruf putih bergaris tepi tipis tanpa kotak latar pekat.",
                        style = MovioType.CardState,
                        color = MovioColors.TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                }
            }
        }

        SettingsSubPage.DOWNLOADS -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MovioColors.Bg)
                    .navigationBarsPadding(),
            ) {
                SubPageHeader(title = "Unduhan", onBack = { page = SettingsSubPage.MAIN })
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Belum ada tontonan tersimpan luring",
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Saat nanti episode atau film diunduh ke perangkat ini, berkasnya muncul di sini agar bisa diputar tanpa internet.",
                        style = MovioType.BodySmall,
                        color = MovioColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        SettingsSubPage.ABOUT -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MovioColors.Bg)
                    .navigationBarsPadding(),
            ) {
                SubPageHeader(title = "Tentang Movio", onBack = { page = SettingsSubPage.MAIN })

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 28.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        MovioMark(modifier = Modifier.size(52.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Movio",
                            style = MovioType.TitleHeader,
                            color = MovioColors.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Versi ${BuildConfig.VERSION_NAME}",
                            style = MovioType.Caption,
                            color = MovioColors.TextMuted,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Pemutar streaming terbuka dari sumber yang kamu kelola sendiri — tanpa akun, tanpa server terpusat di tengahnya.",
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }

                    SettingsCardGroup {
                        AboutStaticRow("Kode Sumber", "github.com/Riyanzakaria/movio")
                        SettingsDivider()
                        AboutStaticRow("Lisensi", "GNU General Public License v3.0")
                        if (TmdbRepository.isAvailable()) {
                            SettingsDivider()
                            AboutStaticRow(
                                "Data Tampilan",
                                "Poster, backdrop, still episode, dan data pemeran sebagian bersumber dari TMDB. Movio tidak berafiliasi dengan maupun disahkan oleh TMDB.",
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdultConfirm) {
        SapuanDialog(
            onDismissRequest = { showAdultConfirm = false },
            title = "Tampilkan konten dewasa?",
            bodyText = "Judul bertanda 18+ akan ikut muncul di Beranda, hasil pencarian, dan Koleksi perangkat ini.",
            confirmLabel = "Tampilkan",
            onConfirm = {
                showAdultConfirm = false
                AppSettings.setShowAdult(context, true)
                onFilterChange(filter.copy(showAdult = true))
            },
        )
    }

    if (showClearCacheConfirm) {
        SapuanDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = "Bersihkan cache sementara?",
            bodyText = "Data poster sementara, bingkai episode, dan cache metadata TMDB dihapus. Riwayat dan judul tersimpanmu tetap utuh.",
            confirmLabel = "Bersihkan",
            isDestructive = true,
            onConfirm = {
                showClearCacheConfirm = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        EpisodeFrameStore.clearAll(context)
                        TmdbRepository.clearCache(context)
                        runCatching { context.imageLoader.diskCache?.clear() }
                        runCatching { context.imageLoader.memoryCache?.clear() }
                    }
                    cacheNotice = "Cache telah dibersihkan."
                    refreshCacheSize()
                }
            },
        )
    }

    if (showSubtitleLangSheet) {
        SapuanSheet(onDismissRequest = { showSubtitleLangSheet = false }, title = "Bahasa Utama Subtitle") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                for (lang in listOf("Indonesia", "Inggris", "Otomatis")) {
                    val active = subPrefs.language.equals(lang, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MovioRadius.Button))
                            .background(if (active) MovioColors.SurfaceChip else MovioColors.SurfaceRaised)
                            .clickable {
                                AppSettings.setSubtitleLanguage(context, lang)
                                showSubtitleLangSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = lang,
                            style = MovioType.ActionLabel,
                            color = MovioColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (active) {
                            Icon(
                                imageVector = CheckIcon,
                                contentDescription = "Aktif",
                                tint = MovioColors.TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun SubtitleLivePreviewCard(prefs: AppSettings.SubtitlePreferences) {
    val textSizeSp = when (prefs.size) {
        AppSettings.SubtitleTextSize.KECIL -> 14.sp
        AppSettings.SubtitleTextSize.SEDANG -> 16.5.sp
        AppSettings.SubtitleTextSize.BESAR -> 19.5.sp
    }
    val strokePx = with(LocalDensity.current) { 3.2.dp.toPx() }
    val previewLine = if (prefs.enabled) {
        "Kita harus pergi sekarang, sebelum pintunya tertutup."
    } else {
        "Subtitle dimatikan secara bawaan"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .aspectRatio(16f / 8.2f)
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(Brush.verticalGradient(listOf(Color(0xFF2E5E4E), Color(0xFF0C1F18))))
            .border(1.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Card)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color(0xFFDFF5E4).copy(alpha = 0.16f),
                radius = size.minDimension * 0.28f,
                center = Offset(size.width * 0.78f, size.height * 0.20f),
            )
            val hill = Path().apply {
                moveTo(0f, size.height * 0.70f)
                quadraticTo(size.width * 0.35f, size.height * 0.54f, size.width, size.height * 0.68f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(hill, color = Color(0xFF07130D).copy(alpha = 0.58f))
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (prefs.enabled) {
                // Garis tepi hitam di belakang teks putih tanpa kotak hitam (sesuai keputusan gaya subtitle).
                Text(
                    text = previewLine,
                    style = MovioType.ActionLabel.copy(
                        fontSize = textSizeSp,
                        lineHeight = textSizeSp * 1.28f,
                        fontWeight = FontWeight.SemiBold,
                        drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round),
                    ),
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = previewLine,
                    style = MovioType.ActionLabel.copy(
                        fontSize = textSizeSp,
                        lineHeight = textSizeSp * 1.28f,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = previewLine,
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(label: String) {
    Text(
        text = label.uppercase(),
        style = MovioType.Caption.copy(letterSpacing = TextUnit(0.06f, TextUnitType.Em)),
        color = MovioColors.TextMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsCardGroup(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(MovioColors.Surface)
            .border(1.dp, MovioColors.SurfaceChip, shape),
    ) {
        content()
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = Color(0xFF1B1B22))
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MovioType.CardTitle, color = MovioColors.TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MovioType.CardState,
                    color = MovioColors.TextSecondary,
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingValue,
                style = MovioType.BodySmall,
                color = MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = ChevronRightIcon,
            contentDescription = null,
            tint = MovioColors.TextMuted,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun AboutStaticRow(title: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Text(text = title, style = MovioType.CardTitle, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(3.dp))
        Text(text = value, style = MovioType.CardState, color = MovioColors.TextSecondary)
    }
}
