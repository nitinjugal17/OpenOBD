package com.example.openobd.ui.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import com.example.openobd.domain.vault.CachedVaultAsset
import com.example.openobd.domain.vault.OfflineAssetVaultHelper
import com.example.openobd.domain.vault.VaultAssetKind
import com.example.openobd.domain.vault.VaultUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfflineAssetVaultScreen(
    uiState: VaultUiState,
    resolveFile: (CachedVaultAsset) -> File,
    onSelectAsset: (CachedVaultAsset?) -> Unit,
    onFilterKind: (VaultAssetKind?) -> Unit,
    onImportFile: () -> Unit,
    onShareAsset: (CachedVaultAsset) -> Unit,
    onDeleteAsset: (String) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var search by remember { mutableStateOf("") }
    BackHandler {
        if (uiState.selectedAsset != null) onSelectAsset(null) else onClose()
    }

    Surface(modifier = modifier.fillMaxSize().testTag("vault_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { if (uiState.selectedAsset != null) onSelectAsset(null) else onClose() },
                            modifier = Modifier.testTag("vault_back_btn"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                uiState.selectedAsset?.title ?: "Offline Diagrams & Datasheets Vault",
                                color = PureWhite,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${uiState.assets.size} cached · ${OfflineAssetVaultHelper.formatBytes(uiState.totalBytes)} offline · PDF/PNG/DBC",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        uiState.selectedAsset?.let { asset ->
                            IconButton(onClick = { onShareAsset(asset) }) {
                                Icon(Icons.Filled.Share, contentDescription = "Share", tint = OfficialCyan)
                            }
                            IconButton(onClick = { onDeleteAsset(asset.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = CrimsonRedline)
                            }
                        } ?: IconButton(onClick = onImportFile) {
                            Icon(Icons.Filled.Add, contentDescription = "Import", tint = TelemetryEmerald)
                        }
                    }
                    if (uiState.isLoading) {
                        LinearProgressIndicator(color = OfficialCyan, trackColor = HairlineDivider, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            val selected = uiState.selectedAsset
            if (selected != null) {
                val file = remember(selected.id, selected.fileName) { resolveFile(selected) }
                Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        VaultPill(selected.kind.label, OfficialCyan)
                        VaultPill(selected.sourceSite, TelemetryEmerald)
                        VaultPill(OfflineAssetVaultHelper.formatBytes(selected.sizeBytes), AmberWarning)
                        if (selected.vehicleLabel.isNotBlank()) VaultPill(selected.vehicleLabel, SteelSilver)
                    }
                    when {
                        !file.exists() -> Text("Cached file missing on disk.", color = CrimsonRedline, fontSize = 12.sp)
                        selected.kind == VaultAssetKind.DIAGRAM_IMAGE -> ZoomableImageFileViewer(
                            file = file,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                        selected.kind == VaultAssetKind.DATASHEET_PDF -> PdfFileRendererViewer(
                            file = file,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                        else -> TextFilePreviewViewer(
                            file = file,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }
            } else {
                val filtered = remember(uiState.assets, uiState.filterKind, search) {
                    val q = search.trim().lowercase(Locale.US)
                    uiState.assets.filter { a ->
                        val kindOk = uiState.filterKind == null || a.kind == uiState.filterKind
                        val qOk = q.isEmpty() || "${a.title} ${a.sourceSite} ${a.vehicleLabel} ${a.fileName}".lowercase(Locale.US).contains(q)
                        kindOk && qOk
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Pull & Cache Back Into OpenOBD AI", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    "Import any saved PDF datasheet, wiring diagram PNG/JPG/WEBP, MSDS text, or `.dbc` file — OR tap Share → OpenOBD AI directly from Chrome/Files.",
                                    color = GunmetalMuted,
                                    fontSize = 10.sp,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = onImportFile,
                                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("vault_import_btn"),
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Import PDF / Image / DBC", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (uiState.assets.isNotEmpty()) {
                                        OutlinedButton(onClick = onClearAll, border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)), shape = RoundedCornerShape(8.dp)) {
                                            Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Clear All", color = CrimsonRedline, fontSize = 10.sp)
                                        }
                                    }
                                }
                                uiState.error?.let { Text(it, color = CrimsonRedline, fontSize = 10.sp) }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                placeholder = { Text("Filter cached diagrams, PDFs, PubChem PNGs, DBCs...", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = OfficialCyan,
                                    unfocusedBorderColor = HairlineDivider,
                                    focusedTextColor = PureWhite,
                                    unfocusedTextColor = PureWhite,
                                    cursorColor = OfficialCyan,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = uiState.filterKind == null,
                                    onClick = { onFilterKind(null) },
                                    label = { Text("All (${uiState.assets.size})", fontSize = 10.sp) },
                                    colors = chipColors(),
                                )
                                VaultAssetKind.entries.forEach { k ->
                                    val c = uiState.assets.count { it.kind == k }
                                    FilterChip(
                                        selected = uiState.filterKind == k,
                                        onClick = { onFilterKind(if (uiState.filterKind == k) null else k) },
                                        label = { Text("${k.label} ($c)", fontSize = 10.sp) },
                                        colors = chipColors(),
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "No cached assets yet. Open a CHARM wiring diagram, fetch a PubChem compound PNG, pull OVCS DBC, or Import/Share a PDF or diagram image.",
                                    color = SteelSilver,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { asset ->
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.fillMaxWidth().clickable { onSelectAsset(asset) },
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(asset.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            VaultPill(asset.kind.label, OfficialCyan)
                                            VaultPill(asset.sourceSite, TelemetryEmerald)
                                            VaultPill(OfflineAssetVaultHelper.formatBytes(asset.sizeBytes), AmberWarning)
                                        }
                                        if (asset.vehicleLabel.isNotBlank()) {
                                            Text(asset.vehicleLabel, color = GunmetalMuted, fontSize = 9.sp)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteAsset(asset.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = CrimsonRedline, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Verified Website Pull Matrix", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                OfflineAssetVaultHelper.SOURCE_CAPABILITY_MATRIX.forEach { st ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(st.site, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            VaultPill(st.mode, if (st.isDirectPull) TelemetryEmerald else AmberWarning)
                                        }
                                        Text(st.detail, color = GunmetalMuted, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ZoomableImageFileViewer(
    file: File,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var offsetX by remember(file.absolutePath) { mutableFloatStateOf(0f) }
    var offsetY by remember(file.absolutePath) { mutableFloatStateOf(0f) }

    LaunchedEffect(file.absolutePath, file.length()) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }

    Surface(color = Color(0xFFF6F8FA), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            val bmp = bitmap
            if (bmp == null) {
                Text("Decoding image…", color = Color.DarkGray, fontSize = 11.sp, modifier = Modifier.align(Alignment.Center))
            } else {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = file.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(file.absolutePath) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(1f, 6f)
                                scale = next
                                if (next > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
                )
                IconButton(
                    onClick = { scale = 1f; offsetX = 0f; offsetY = 0f },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).background(Color(0xAA000000), RoundedCornerShape(8.dp)),
                ) {
                    Icon(Icons.Filled.ZoomOutMap, contentDescription = "Reset zoom", tint = PureWhite)
                }
            }
        }
    }
}

@Composable
fun InlineCachedImageCard(
    title: String,
    file: File,
    onOpenFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(file.absolutePath, file.length()) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file.absolutePath, file.length()) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 1200 || opts.outHeight / sample > 1200) sample *= 2
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    val bmp = bitmap ?: return
    Surface(
        color = Color(0xFFF6F8FA),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth().clickable { onOpenFullscreen() },
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 320.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color(0xFF121820), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Tap to zoom", color = Color(0xFF0077A3), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun PdfFileRendererViewer(
    file: File,
    modifier: Modifier = Modifier,
) {
    var pageIdx by remember(file.absolutePath) { mutableIntStateOf(0) }
    var pageCount by remember(file.absolutePath) { mutableIntStateOf(0) }
    var rendered by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var renderErr by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    var scale by remember(file.absolutePath, pageIdx) { mutableFloatStateOf(1f) }
    var offsetX by remember(file.absolutePath, pageIdx) { mutableFloatStateOf(0f) }
    var offsetY by remember(file.absolutePath, pageIdx) { mutableFloatStateOf(0f) }

    DisposableEffect(file.absolutePath) {
        onDispose { rendered = null }
    }

    LaunchedEffect(file.absolutePath, pageIdx) {
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { r ->
                        val count = r.pageCount
                        val clamped = pageIdx.coerceIn(0, (count - 1).coerceAtLeast(0))
                        if (count == 0) error("PDF has 0 pages.")
                        r.openPage(clamped).use { page ->
                            val targetW = (page.width * 2).coerceIn(600, 1800)
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(400, 2400)
                            val bmp = createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            Triple(count, clamped, bmp)
                        }
                    }
                }
            }.fold(
                onSuccess = { (cnt, idx, bmp) ->
                    pageCount = cnt
                    pageIdx = idx
                    rendered = bmp
                    renderErr = null
                },
                onFailure = { err -> renderErr = err.message ?: "Unable to render PDF." },
            )
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { if (pageIdx > 0) pageIdx -= 1 }, enabled = pageIdx > 0) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous page", tint = PureWhite)
            }
            Text("Page ${if (pageCount == 0) 0 else pageIdx + 1} / $pageCount", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { if (pageIdx + 1 < pageCount) pageIdx += 1 }, enabled = pageIdx + 1 < pageCount) {
                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next page", tint = PureWhite)
            }
        }
        Surface(color = Color.White, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            Box(modifier = Modifier.fillMaxSize()) {
                val bmp = rendered
                when {
                    renderErr != null -> Text(renderErr.orEmpty(), color = Color.Red, fontSize = 11.sp, modifier = Modifier.align(Alignment.Center).padding(12.dp))
                    bmp == null -> Text("Rendering PDF page…", color = Color.DarkGray, fontSize = 11.sp, modifier = Modifier.align(Alignment.Center))
                    else -> Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF Page ${pageIdx + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(file.absolutePath, pageIdx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val next = (scale * zoom).coerceIn(1f, 5f)
                                    scale = next
                                    if (next > 1f) { offsetX += pan.x; offsetY += pan.y } else { offsetX = 0f; offsetY = 0f }
                                }
                            }
                            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextFilePreviewViewer(file: File, modifier: Modifier = Modifier) {
    var content by remember(file.absolutePath) { mutableStateOf("Loading…") }
    LaunchedEffect(file.absolutePath) {
        content = withContext(Dispatchers.IO) {
            runCatching { file.readText(Charsets.UTF_8).take(40_000) }.getOrElse { "Failed reading text: ${it.message}" }
        }
    }
    Surface(color = CarbonSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = modifier) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
            item {
                Text(content, color = PureWhite, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp)
            }
        }
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
    selectedLabelColor = OfficialCyan,
    containerColor = ElevatedPanel,
    labelColor = PureWhite,
)

@Composable
private fun VaultPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
