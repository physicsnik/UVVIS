package com.xx.uvvis.ui

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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

    val tealPrimary = Color(0xFF006A65)
    val lightSurface = Color(0xFFF7FAF9)

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = Color(0xFF4DB6AC),
            secondary = Color(0xFF80CBC4),
            surface = Color(0xFF121212),
            surfaceContainer = Color(0xFF1E1E1E),
            onSurface = Color(0xFFE0E0E0)
        )
    } else {
        lightColorScheme(
            primary = tealPrimary,
            secondary = Color(0xFF4A635F),
            surface = lightSurface,
            surfaceContainer = Color(0xFFEBEFF0)
        )
    }

    MaterialTheme(colorScheme = colorScheme) {
        Column(modifier = Modifier.fillMaxSize()) {
            AdBannerBar()
            Scaffold(
                topBar = {
                TopAppBar(
                    title = {
                        Column {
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
        }
    }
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
                adUnitId = "ca-app-pub-3940256099942544/6300978111"
                loadAd(AdRequest.Builder().build())
            }
        }
    )
}
