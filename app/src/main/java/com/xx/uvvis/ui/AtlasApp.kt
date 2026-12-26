package com.xx.uvvis.ui

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.xx.uvvis.MainViewModel
import com.xx.uvvis.SortOrder
import com.xx.uvvis.ThemeMode
import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import com.xx.uvvis.data.SpectrumWithPoints
import kotlin.math.log10
import kotlin.math.pow

const val ATLAS_URL = "https://uvvis.mpch-mainz.gwdg.de/uvvis/"
const val NIST_URL = "https://webbook.nist.gov/chemistry/"
const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.xx.uvvis"

val OVERLAY_COLORS = listOf(
    Color(0xFF1E88E5), // Vibrant Blue
    Color(0xFFFF6D00), // Vibrant Orange / Coral
    Color(0xFF8E24AA), // Vibrant Purple / Violet
    Color(0xFF00C853), // Vibrant Emerald Green
    Color(0xFFD81B60), // Vibrant Magenta
    Color(0xFF00ACC1)  // Vibrant Cyan
)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtlasApp(vm: MainViewModel) {
    val spectra by vm.spectra.collectAsState()
    val count by vm.count.collectAsState()
    val selectedId by vm.selectedId.collectAsState()
    val selectedSpectrum by vm.selectedSpectrum.collectAsState()
    val points by vm.points.collectAsState()
    val msg by vm.message.collectAsState()
    val isLoading by vm.isLoading.collectAsState()

    val selectedMultiIds by vm.selectedMultiIds.collectAsState()
    val overlayList by vm.overlaySpectraWithPoints.collectAsState()
    var showOverlayDialog by remember { mutableStateOf(false) }
    var showCollectionsDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importFiles(uris)
    }

    androidx.activity.compose.BackHandler(enabled = selectedId != null) {
        vm.selectedId.value = null
    }

    var showMenu by remember { mutableStateOf(false) }

    val themeMode by vm.themeMode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.AUTO -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = Color(0xFFB0BEC5),
            onPrimary = Color(0xFF263238),
            primaryContainer = Color(0xFF37474F),
            onPrimaryContainer = Color(0xFFECF0F2),
            secondary = Color(0xFF90A4AE),
            onSecondary = Color(0xFF263238),
            background = Color(0xFF15191C),
            onBackground = Color(0xFFE6EAEC),
            surface = Color(0xFF20262B),
            onSurface = Color(0xFFE6EAEC),
            onSurfaceVariant = Color(0xFFB0BEC5),
            surfaceContainer = Color(0xFF293138)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF455A64),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFDCE5E9),
            onPrimaryContainer = Color(0xFF26363D),
            secondary = Color(0xFF607D8B),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF4F6F7),
            onBackground = Color(0xFF20272B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF20272B),
            onSurfaceVariant = Color(0xFF536168),
            surfaceContainer = Color(0xFFE9EEF0)
        )
    }

    val areAdsEnabled by vm.areAdsEnabled.collectAsState()
    var titleClickCount by remember { mutableIntStateOf(0) }
    var lastClickTime by remember { mutableLongStateOf(0L) }

    MaterialTheme(colorScheme = colorScheme) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
        ) {
            if (areAdsEnabled) {
                AdBannerBar()
            }
            Scaffold(
                topBar = {
                TopAppBar(
                    title = {
                        Column(
                            modifier = Modifier.clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                val now = System.currentTimeMillis()
                                if (now - lastClickTime < 2500) {
                                    titleClickCount++
                                } else {
                                    titleClickCount = 1
                                }
                                lastClickTime = now

                                if (titleClickCount >= 5) {
                                    titleClickCount = 0
                                    vm.toggleAds()
                                }
                            }
                        ) {
                            Text(
                                text = if (selectedSpectrum != null) selectedSpectrum!!.formula else "IRVISUV Spec",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedSpectrum != null) selectedSpectrum!!.sourceFile else "$count offline spectra",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        if (selectedId != null) {
                            IconButton(onClick = { vm.selectedId.value = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to list")
                            }
                        }
                    },
                    actions = {
                        if (selectedId == null) {
                            IconButton(onClick = {
                                vm.themeMode.value = when (themeMode) {
                                    ThemeMode.AUTO -> ThemeMode.LIGHT
                                    ThemeMode.LIGHT -> ThemeMode.DARK
                                    ThemeMode.DARK -> ThemeMode.AUTO
                                }
                            }) {
                                Icon(
                                    imageVector = when (themeMode) {
                                        ThemeMode.LIGHT -> Icons.Default.LightMode
                                        ThemeMode.DARK -> Icons.Default.DarkMode
                                        ThemeMode.AUTO -> Icons.Default.BrightnessAuto
                                    },
                                    contentDescription = "Theme: ${themeMode.name}"
                                )
                            }
                            IconButton(onClick = { picker.launch(arrayOf("text/plain", "text/csv", "chemical/x-jcamp-dx", "application/octet-stream", "*/*")) }) {
                                Icon(Icons.Default.FileOpen, contentDescription = "Import spectra files")
                            }
                            IconButton(onClick = { vm.loadSampleData() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload Offline Atlas")
                            }
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Options")
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Saved Collections") },
                                    leadingIcon = { Icon(Icons.Default.CollectionsBookmark, null) },
                                    onClick = {
                                        showMenu = false
                                        showCollectionsDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Show All Offline Spectra ($count)") },
                                    leadingIcon = { Icon(Icons.Default.FormatListNumbered, null) },
                                    onClick = {
                                        showMenu = false
                                        vm.query.value = ""
                                        vm.minNm.value = ""
                                        vm.maxNm.value = ""
                                        vm.selectedCategory.value = null
                                        vm.onlyFavorites.value = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open MPI-Mainz Atlas Website") },
                                    leadingIcon = { Icon(Icons.Default.Public, null) },
                                    onClick = {
                                        showMenu = false
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ATLAS_URL)))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open NIST Chemistry WebBook") },
                                    leadingIcon = { Icon(Icons.Default.Science, null) },
                                    onClick = {
                                        showMenu = false
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(NIST_URL)))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Reload Complete Offline Database") },
                                    leadingIcon = { Icon(Icons.Default.Download, null) },
                                    onClick = {
                                        showMenu = false
                                        vm.loadSampleData()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Contact Support (physicsnik@gmail.com)") },
                                    leadingIcon = { Icon(Icons.Default.Email, null) },
                                    onClick = {
                                        showMenu = false
                                        val emailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:physicsnik@gmail.com")).apply {
                                            putExtra(Intent.EXTRA_SUBJECT, "IRVISUV Spec App Feedback")
                                        }
                                        context.startActivity(Intent.createChooser(emailIntent, "Send Email"))
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Rate IRVISUV on Google Play") },
                                    leadingIcon = { Icon(Icons.Default.StarRate, null) },
                                    onClick = {
                                        showMenu = false
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_URL)))
                                    }
                                )
                            }
                        }
                    }
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                if (selectedId == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp)
                    ) {
                        SearchPanel(vm)
                        Spacer(modifier = Modifier.height(4.dp))
                        SpectrumList(
                            items = spectra,
                            vm = vm,
                            onImportClick = { picker.launch(arrayOf("text/plain", "text/csv", "chemical/x-jcamp-dx", "application/octet-stream", "*/*")) }
                        )
                    }

                    if (selectedMultiIds.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "${selectedMultiIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Button(
                                    onClick = { showOverlayDialog = true }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Compare Overlay")
                                }
                                IconButton(onClick = { vm.clearMultiSelect() }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear selection")
                                }
                            }
                        }
                    }
                } else if (selectedSpectrum != null) {
                    SpectrumDetailScreen(
                        spectrum = selectedSpectrum!!,
                        points = points,
                        vm = vm,
                        onBack = { vm.selectedId.value = null }
                    )
                }

                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
            }
        }

        if (msg != null) {
            AlertDialog(
                onDismissRequest = { vm.message.value = null },
                title = { Text("IRVISUV Spec") },
                text = { Text(msg!!) },
                confirmButton = {
                    TextButton(onClick = { vm.message.value = null }) {
                        Text("OK")
                    }
                }
            )
        }

        if (showOverlayDialog && overlayList.isNotEmpty()) {
            OverlaySpectrumDialog(
                overlayList = overlayList,
                vm = vm,
                onDismiss = { showOverlayDialog = false }
            )
        }
        if (showCollectionsDialog) {
            SpectrumCollectionsDialog(vm = vm, onDismiss = { showCollectionsDialog = false })
        }
        }
    }
}

@Composable
fun SpectrumCollectionsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val collections by vm.collections.collectAsState()
    val selectedIds by vm.selectedMultiIds.collectAsState()
    val catalog by vm.catalog.collectAsState()
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Spectrum collections") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (selectedIds.isEmpty()) "Select spectra in the list, then save them as a collection."
                    else "${selectedIds.size} selected spectra are ready to save.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Collection name") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        vm.saveCollection(name, selectedIds.toList())
                        name = ""
                    },
                    enabled = name.isNotBlank() && selectedIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save current selection")
                }
                HorizontalDivider()
                if (collections.isEmpty()) {
                    Text("No saved collections yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                collections.forEach { collection ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(collection.name, fontWeight = FontWeight.SemiBold)
                            Text("${collection.spectrumIds.size} spectra", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = {
                            val rows = catalog.filter { it.id in collection.spectrumIds }
                            val report = buildString {
                                appendLine("Collection,${collection.name}")
                                appendLine("Formula,Species,Source,URL")
                                rows.forEach { appendLine("${it.formula},${it.speciesName},${it.sourceFile},${it.webUrl}") }
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "Spectrum collection: ${collection.name}")
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(Intent.createChooser(share, "Share collection"))
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share ${collection.name}")
                        }
                        TextButton(onClick = {
                            vm.setMultiSelect(collection.spectrumIds.filter { id -> catalog.any { it.id == id } })
                            onDismiss()
                        }) {
                            Text("Load")
                        }
                        IconButton(onClick = { vm.deleteCollection(collection.name) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${collection.name}")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun AdBannerBar() {
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { context ->
            AdView(context).apply {
                val displayMetrics = context.resources.displayMetrics
                val adWidth = (displayMetrics.widthPixels / displayMetrics.density).toInt()
                setAdSize(AdSize(adWidth, 50))
                adUnitId = "ca-app-pub-7020134040012013/4755344948"
                loadAd(AdRequest.Builder().build())
            }
        }
    )
}
