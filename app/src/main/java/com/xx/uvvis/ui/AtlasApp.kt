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
import com.xx.uvvis.MainViewModel
import com.xx.uvvis.SortOrder
import com.xx.uvvis.ThemeMode
import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import com.xx.uvvis.data.SpectrumWithPoints
import kotlin.math.log10
import kotlin.math.pow

private const val ATLAS_URL = "https://uvvis.mpch-mainz.gwdg.de/uvvis/"

private val OVERLAY_COLORS = listOf(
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
    var showDeleteAllDialog by remember { mutableStateOf(false) }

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
                                    text = { Text("Theme: Auto ${if (themeMode == ThemeMode.AUTO) "✓" else ""}") },
                                    leadingIcon = { Icon(Icons.Default.BrightnessAuto, null) },
                                    onClick = { vm.themeMode.value = ThemeMode.AUTO; showMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Theme: Light ${if (themeMode == ThemeMode.LIGHT) "✓" else ""}") },
                                    leadingIcon = { Icon(Icons.Default.LightMode, null) },
                                    onClick = { vm.themeMode.value = ThemeMode.LIGHT; showMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Theme: Dark ${if (themeMode == ThemeMode.DARK) "✓" else ""}") },
                                    leadingIcon = { Icon(Icons.Default.DarkMode, null) },
                                    onClick = { vm.themeMode.value = ThemeMode.DARK; showMenu = false }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Clear All Spectra") },
                                    leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        showDeleteAllDialog = true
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

        if (showDeleteAllDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteAllDialog = false },
                title = { Text("Clear All Offline Spectra?") },
                text = { Text("This will delete all spectra in local storage. You can reload the database anytime.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteAllDialog = false
                            vm.deleteAll()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Delete All")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteAllDialog = false }) {
                        Text("Cancel")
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

@Composable
private fun SearchPanel(vm: MainViewModel) {
    var showAdvancedFilters by remember { mutableStateOf(false) }
    val q by vm.query.collectAsState()
    val min by vm.minNm.collectAsState()
    val max by vm.maxNm.collectAsState()
    val sort by vm.sortBy.collectAsState()
    val favs by vm.onlyFavorites.collectAsState()
    val selectedCategory by vm.selectedCategory.collectAsState()
    val selectedDomain by vm.selectedDomain.collectAsState()

    var showSortMenu by remember { mutableStateOf(false) }
    val categories = listOf("Inorganics", "Halocarbons", "Carbonyls & VOCs", "Aromatics", "Terpenes & Hydrocarbons")

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = q,
            onValueChange = { vm.query.value = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search by formula, species, CAS, author...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (q.isNotEmpty()) {
                    IconButton(onClick = { vm.query.value = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        // Unified Top Toolbar: Domain Chips + Favorites + Advanced Filters Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedDomain == null,
                onClick = { vm.selectedDomain.value = null },
                label = { Text("All Types") }
            )
            FilterChip(
                selected = selectedDomain == "UV_VIS",
                onClick = { vm.selectedDomain.value = if (selectedDomain == "UV_VIS") null else "UV_VIS" },
                label = { Text("UV/Vis") }
            )
            FilterChip(
                selected = selectedDomain == "IR",
                onClick = { vm.selectedDomain.value = if (selectedDomain == "IR") null else "IR" },
                label = { Text("IR") }
            )
            FilterChip(
                selected = favs,
                onClick = { vm.onlyFavorites.value = !favs },
                label = { Text("Favorites") },
                leadingIcon = {
                    Icon(
                        imageVector = if (favs) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (favs) Color(0xFFFFB800) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )

            OutlinedButton(
                onClick = { showAdvancedFilters = !showAdvancedFilters },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showAdvancedFilters) "Hide Filters ▴" else "More Filters ▾", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Collapsible Advanced Filters Accordion
        if (showAdvancedFilters) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Chemical Families", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { vm.selectedCategory.value = null },
                        label = { Text("All Families") }
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                vm.selectedCategory.value = if (selectedCategory == cat) null else cat
                            },
                            label = { Text(cat) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = min,
                        onValueChange = { vm.minNm.value = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Min nm") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = max,
                        onValueChange = { vm.maxNm.value = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Max nm") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )

                    Box {
                        OutlinedButton(
                            onClick = { showSortMenu = true },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when (sort) {
                                    SortOrder.FORMULA -> "Formula"
                                    SortOrder.WAVELENGTH -> "λ Range"
                                    SortOrder.TEMP -> "Temp"
                                    SortOrder.DATE -> "Date"
                                }
                            )
                        }

                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            DropdownMenuItem(text = { Text("Sort by Formula") }, onClick = { vm.sortBy.value = SortOrder.FORMULA; showSortMenu = false })
                            DropdownMenuItem(text = { Text("Sort by Min Wavelength") }, onClick = { vm.sortBy.value = SortOrder.WAVELENGTH; showSortMenu = false })
                            DropdownMenuItem(text = { Text("Sort by Temperature") }, onClick = { vm.sortBy.value = SortOrder.TEMP; showSortMenu = false })
                            DropdownMenuItem(text = { Text("Sort by Date Added") }, onClick = { vm.sortBy.value = SortOrder.DATE; showSortMenu = false })
                        }
                    }
                }

                Text("Spectral Bands", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = min == "100" && max == "280",
                        onClick = {
                            if (min == "100" && max == "280") {
                                vm.minNm.value = ""
                                vm.maxNm.value = ""
                            } else {
                                vm.minNm.value = "100"
                                vm.maxNm.value = "280"
                            }
                        },
                        label = { Text("UV-C (100–280nm)") }
                    )

                    FilterChip(
                        selected = min == "280" && max == "315",
                        onClick = {
                            if (min == "280" && max == "315") {
                                vm.minNm.value = ""
                                vm.maxNm.value = ""
                            } else {
                                vm.minNm.value = "280"
                                vm.maxNm.value = "315"
                            }
                        },
                        label = { Text("UV-B (280–315nm)") }
                    )

                    FilterChip(
                        selected = min == "315" && max == "400",
                        onClick = {
                            if (min == "315" && max == "400") {
                                vm.minNm.value = ""
                                vm.maxNm.value = ""
                            } else {
                                vm.minNm.value = "315"
                                vm.maxNm.value = "400"
                            }
                        },
                        label = { Text("UV-A (315–400nm)") }
                    )

                    FilterChip(
                        selected = min == "400" && max == "700",
                        onClick = {
                            if (min == "400" && max == "700") {
                                vm.minNm.value = ""
                                vm.maxNm.value = ""
                            } else {
                                vm.minNm.value = "400"
                                vm.maxNm.value = "700"
                            }
                        },
                        label = { Text("Visible (400–700nm)") }
                    )
                }
            }
        }

    }
}

@Composable
private fun SpectrumList(
    items: List<SpectrumEntity>,
    vm: MainViewModel,
    onImportClick: () -> Unit
) {
    val context = LocalContext.current
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
                Text(
                    text = "No matching spectra found",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Try adjusting search filters, or search the official online atlas:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ATLAS_URL)))
                    }
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Search MPI-Mainz Website")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImportClick) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Files")
                    }
                    OutlinedButton(onClick = { vm.loadSampleData() }) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reload Atlas")
                    }
                }
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            items(items, key = { it.id }) { spectrum ->
                SpectrumCard(spectrum = spectrum, vm = vm)
            }
        }
    }
}

@Composable
private fun SpectrumCard(spectrum: SpectrumEntity, vm: MainViewModel) {
    val selectedMultiIds by vm.selectedMultiIds.collectAsState()
    val isMultiSelected = selectedMultiIds.contains(spectrum.id)

    Card(
        onClick = { vm.selectedId.value = spectrum.id },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isMultiSelected,
                onCheckedChange = { vm.toggleMultiSelect(spectrum.id) }
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = spectrum.formula,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (spectrum.speciesName.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "(${spectrum.speciesName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                val metaList = listOfNotNull(
                    spectrum.cas.takeIf { it.isNotBlank() }?.let { "CAS $it" },
                    spectrum.authorYear.takeIf { it.isNotBlank() },
                    spectrum.temperatureK?.let { "${it.toInt()} K" },
                    "${fmt(spectrum.wavelengthMinNm)}–${fmt(spectrum.wavelengthMaxNm)} nm"
                )

                Text(
                    text = metaList.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${spectrum.pointCount} data points  •  ${spectrum.category}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = { vm.toggleFavorite(spectrum.id) }) {
                Icon(
                    imageVector = if (spectrum.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (spectrum.favorite) Color(0xFFFFB800) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpectrumDetailScreen(
    spectrum: SpectrumEntity,
    points: List<PointEntity>,
    vm: MainViewModel,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val peakPoint = remember(points) { points.maxByOrNull { it.value } }

    val estimatedJ = remember(points) {
        if (points.isEmpty()) null
        else {
            val step = if (points.size > 1) points[1].wavelengthNm - points[0].wavelengthNm else 1.0
            points.sumOf { p ->
                val flux = estimateActinicFlux(p.wavelengthNm)
                p.value * flux * step
            }
        }
    }

    val isNist = spectrum.authorYear.contains("NIST", ignoreCase = true) || spectrum.sourceFile.contains("NIST", ignoreCase = true)
    val casClean = spectrum.cas.replace("-", "")
    val targetUrl = if (isNist) {
        if (casClean.isNotBlank()) "https://webbook.nist.gov/cgi/cbook.cgi?ID=C$casClean&Units=SI" else "https://webbook.nist.gov/chemistry/"
    } else {
        spectrum.webUrl.ifBlank { ATLAS_URL }
    }
    val buttonText = if (isNist) "View Original Data File on NIST Chemistry WebBook" else "View Original Data File on MPI-Mainz Atlas"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = spectrum.formula,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (spectrum.speciesName.isNotBlank()) {
                            Text(
                                text = spectrum.speciesName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (spectrum.cas.isNotBlank()) {
                            Text(
                                text = "CAS Registry: ${spectrum.cas}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    IconButton(onClick = { vm.toggleFavorite(spectrum.id) }) {
                        Icon(
                            imageVector = if (spectrum.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (spectrum.favorite) Color(0xFFFFB800) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit metadata")
                    }

                    IconButton(onClick = {
                        val csvData = vm.exportCsv(spectrum, points)
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, csvData)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Export Spectrum CSV"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share CSV")
                    }

                    IconButton(onClick = {
                        val jcampData = vm.exportJcampDx(spectrum, points)
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, jcampData)
                            putExtra(Intent.EXTRA_SUBJECT, "${spectrum.sourceFile.substringBeforeLast('.')}.jdx")
                            type = "chemical/x-jcamp-dx"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Export JCAMP-DX"))
                    }) {
                        Icon(Icons.Default.Biotech, contentDescription = "Share JCAMP-DX")
                    }

                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }

                val metaDetails = listOfNotNull(
                    spectrum.authorYear.takeIf { it.isNotBlank() }?.let { "Author: $it" },
                    spectrum.temperatureK?.let { "Temp: $it K" },
                    "Range: ${fmt(spectrum.wavelengthMinNm)}–${fmt(spectrum.wavelengthMaxNm)} nm",
                    "${spectrum.pointCount} points"
                )

                Text(
                    text = metaDetails.joinToString("  •  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (peakPoint != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Peak: λ_max = ${fmt(peakPoint.wavelengthNm)} nm   σ_max = ${"%.3e".format(peakPoint.value)} cm²/mol",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (estimatedJ != null && estimatedJ > 1e-12) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Est. Tropospheric Photolysis J ≈ ${"%.2e".format(estimatedJ)} s⁻¹ (lifetime τ ≈ ${formatLifetime(1.0 / estimatedJ)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(buttonText)
                    Spacer(Modifier.width(4.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Modern Segmented Tab Bar
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth()
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
            ) {
                Text("Plot", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
            ) {
                Text("Calculator", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            SegmentedButton(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
            ) {
                Text("Table", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
        ) {
            when (selectedTab) {
                0 -> Card(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    SpectrumPlotView(points = points, formula = spectrum.formula, modifier = Modifier.fillMaxSize())
                }
                1 -> BeerLambertCalculatorView(points = points, modifier = Modifier.fillMaxSize())
                else -> PointsTableView(points = points, modifier = Modifier.fillMaxSize())
            }
        }
    }

    if (showEditDialog) {
        EditMetadataDialog(
            spectrum = spectrum,
            onDismiss = { showEditDialog = false },
            onSave = { updated ->
                vm.updateSpectrum(updated)
                showEditDialog = false
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Spectrum?") },
            text = { Text("Are you sure you want to delete ${spectrum.formula} (${spectrum.sourceFile})?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        vm.delete(spectrum.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun BeerLambertCalculatorView(
    points: List<PointEntity>,
    modifier: Modifier = Modifier
) {
    var pathLengthStr by remember { mutableStateOf("10.0") }
    var pathUnit by remember { mutableStateOf("cm") }
    var concStr by remember { mutableStateOf("1.0") }
    var concUnit by remember { mutableStateOf("ppmv") }

    val density = LocalDensity.current

    val L_cm = remember(pathLengthStr, pathUnit) {
        val valDouble = pathLengthStr.toDoubleOrNull() ?: 10.0
        when (pathUnit) {
            "m" -> valDouble * 100.0
            "km" -> valDouble * 100000.0
            else -> valDouble
        }
    }

    val numDensity = remember(concStr, concUnit) {
        val valDouble = concStr.toDoubleOrNull() ?: 1.0
        when (concUnit) {
            "ppmv" -> valDouble * 2.46e13
            "ppbv" -> valDouble * 2.46e10
            else -> valDouble
        }
    }

    val absorbancePoints = remember(points, L_cm, numDensity) {
        points.map { p ->
            val optDepth = p.value * numDensity * L_cm
            val decadicAbsorbance = optDepth * 0.4342944819
            Pair(p.wavelengthNm, decadicAbsorbance)
        }
    }

    val peakAbsorbance = remember(absorbancePoints) {
        absorbancePoints.maxByOrNull { it.second }
    }

    val minTransmittancePercent = remember(peakAbsorbance) {
        if (peakAbsorbance == null) 100.0
        else (10.0.pow(-peakAbsorbance.second) * 100.0).coerceIn(0.0, 100.0)
    }

    var hoveredAbsorbance by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    Column(modifier = modifier.padding(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = pathLengthStr,
                onValueChange = { pathLengthStr = it },
                label = { Text("Path Length ($pathUnit)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(8.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf("cm", "m", "km").forEach { u ->
                    FilterChip(
                        selected = pathUnit == u,
                        onClick = { pathUnit = u },
                        label = { Text(u) },
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = concStr,
                onValueChange = { concStr = it },
                label = { Text("Concentration ($concUnit)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(8.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf("ppmv", "ppbv", "mol/cm³").forEach { u ->
                    FilterChip(
                        selected = (u == "mol/cm³" && concUnit == "molecules/cm³") || concUnit == u,
                        onClick = { concUnit = if (u == "mol/cm³") "molecules/cm³" else u },
                        label = { Text(u) },
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                if (peakAbsorbance != null) {
                    Text(
                        text = "Peak Absorbance A_max = ${"%.4f".format(peakAbsorbance.second)} (at λ = ${fmt(peakAbsorbance.first)} nm)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Min Transmittance T_min = ${"%.2f".format(minTransmittancePercent)}%   (Optical Depth τ = ${"%.4f".format(peakAbsorbance.second * 2.302585)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (hoveredAbsorbance != null) {
                    val hT = (10.0.pow(-hoveredAbsorbance!!.second) * 100.0).coerceIn(0.0, 100.0)
                    Text(
                        text = "Inspected: λ = ${fmt(hoveredAbsorbance!!.first)} nm   A = ${"%.4f".format(hoveredAbsorbance!!.second)}   T = ${"%.1f".format(hT)}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(absorbancePoints) {
                        detectTapGestures { offset ->
                            val pt = findNearestAbsorbancePoint(offset.x, absorbancePoints, size.width.toFloat(), density.density)
                            hoveredAbsorbance = pt
                        }
                    }
                    .pointerInput(absorbancePoints) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val pt = findNearestAbsorbancePoint(change.position.x, absorbancePoints, size.width.toFloat(), density.density)
                            hoveredAbsorbance = pt
                        }
                    }
            ) {
                if (absorbancePoints.size < 2) return@Canvas

                val densityScale = density.density
                val leftPadding = 80f * densityScale
                val bottomPadding = 36f * densityScale
                val topPadding = 16f * densityScale
                val rightPadding = 16f * densityScale

                val l = leftPadding
                val b = size.height - bottomPadding
                val r = size.width - rightPadding
                val t = topPadding

                val xs = absorbancePoints.map { it.first }
                val ys = absorbancePoints.map { it.second }

                val xmin = xs.min()
                val xmax = xs.max()
                var ymin = 0.0
                var ymax = (ys.maxOrNull() ?: 1.0) * 1.1

                if (ymin == ymax) ymax += 1.0

                fun mapX(v: Double): Float =
                    (l + ((v - xmin) / (xmax - xmin).coerceAtLeast(1e-12) * (r - l))).toFloat()

                fun mapY(v: Double): Float =
                    (b - ((v - ymin) / (ymax - ymin).coerceAtLeast(1e-30) * (b - t))).toFloat()

                val gridColor = Color.LightGray.copy(alpha = 0.4f)
                val numXTicks = 5
                for (i in 0..numXTicks) {
                    val frac = i / numXTicks.toDouble()
                    val xVal = xmin + frac * (xmax - xmin)
                    val xPx = mapX(xVal)
                    drawLine(gridColor, Offset(xPx, t), Offset(xPx, b))
                }

                val numYTicks = 4
                for (i in 0..numYTicks) {
                    val frac = i / numYTicks.toDouble()
                    val yVal = ymin + frac * (ymax - ymin)
                    val yPx = mapY(yVal)
                    drawLine(gridColor, Offset(l, yPx), Offset(r, yPx))
                }

                val axisColor = Color.Gray
                drawLine(axisColor, Offset(l, t), Offset(l, b), strokeWidth = 2f)
                drawLine(axisColor, Offset(l, b), Offset(r, b), strokeWidth = 2f)

                val textPaint = Paint().apply {
                    color = android.graphics.Color.DKGRAY
                    textSize = 10f * densityScale
                    isAntiAlias = true
                }

                for (i in 0..numXTicks) {
                    val frac = i / numXTicks.toDouble()
                    val xVal = xmin + frac * (xmax - xmin)
                    val xPx = mapX(xVal)
                    drawContext.canvas.nativeCanvas.drawText("%.0f".format(xVal), xPx - 15f, b + 22f * densityScale, textPaint)
                }

                for (i in 0..numYTicks) {
                    val frac = i / numYTicks.toDouble()
                    val yVal = ymin + frac * (ymax - ymin)
                    val yPx = mapY(yVal)
                    val label = "%.3f".format(yVal)
                    drawContext.canvas.nativeCanvas.drawText(label, 6f, yPx + 4f, textPaint)
                }

                val path = Path()
                var started = false
                absorbancePoints.forEach { pt ->
                    val px = mapX(pt.first)
                    val py = mapY(pt.second)
                    if (!started) {
                        path.moveTo(px, py)
                        started = true
                    } else {
                        path.lineTo(px, py)
                    }
                }

                if (started) {
                    drawPath(path = path, color = Color(0xFFD81B60), style = Stroke(width = 3f * densityScale))
                }

                if (hoveredAbsorbance != null) {
                    val hx = mapX(hoveredAbsorbance!!.first)
                    val hy = mapY(hoveredAbsorbance!!.second)
                    val crossColor = Color(0xFF006A65)
                    drawLine(crossColor, Offset(hx, t), Offset(hx, b), strokeWidth = 2f)
                    drawLine(crossColor, Offset(l, hy), Offset(r, hy), strokeWidth = 2f)
                    drawCircle(crossColor, radius = 6f * densityScale, center = Offset(hx, hy))
                }
            }
        }

    }
}

private fun findNearestAbsorbancePoint(touchX: Float, points: List<Pair<Double, Double>>, totalWidth: Float, densityScale: Float): Pair<Double, Double>? {
    if (points.isEmpty()) return null
    val leftPadding = 80f * densityScale
    val rightPadding = 16f * densityScale
    val l = leftPadding
    val r = totalWidth - rightPadding

    if (touchX < l || touchX > r) return null

    val xs = points.map { it.first }
    val xmin = xs.min()
    val xmax = xs.max()

    val frac = ((touchX - l) / (r - l)).coerceIn(0f, 1f)
    val targetX = xmin + frac * (xmax - xmin)

    return points.minByOrNull { kotlin.math.abs(it.first - targetX) }
}

private fun estimateActinicFlux(wl: Double): Double {
    return when {
        wl < 290 -> 0.0
        wl < 310 -> 1e9 * 10.0.pow((wl - 290) / 20.0 * 5)
        wl < 400 -> 1e14 + (wl - 310) / 90.0 * 4e14
        wl < 700 -> 5e14
        else -> 0.0
    }
}

private fun formatLifetime(seconds: Double): String {
    return when {
        seconds < 60 -> "%.1f sec".format(seconds)
        seconds < 3600 -> "%.1f min".format(seconds / 60.0)
        seconds < 86400 -> "%.1f hours".format(seconds / 3600.0)
        else -> "%.1f days".format(seconds / 86400.0)
    }
}

data class IrBandAnnotation(val label: String, val wavelengthNm: Double)

private fun getIrBandAnnotations(formula: String): List<IrBandAnnotation> {
    val norm = formula.replace("₂", "2").replace("₃", "3").replace("₄", "4").uppercase()
    return when {
        norm.contains("CO2") -> listOf(
            IrBandAnnotation("CO₂ Asym. Stretch (4.26 µm / 2349 cm⁻¹)", 4257.0),
            IrBandAnnotation("CO₂ Bending (15 µm / 667 cm⁻¹)", 14992.0)
        )
        norm.contains("CH4") -> listOf(
            IrBandAnnotation("CH₄ C-H Stretch (3.31 µm / 3019 cm⁻¹)", 3312.0)
        )
        norm.contains("H2O") -> listOf(
            IrBandAnnotation("H₂O O-H Stretch (2.66 µm / 3756 cm⁻¹)", 2662.0)
        )
        norm.contains("CO") && !norm.contains("CO2") -> listOf(
            IrBandAnnotation("CO Stretch (4.67 µm / 2143 cm⁻¹)", 4666.0)
        )
        norm.contains("N2O") -> listOf(
            IrBandAnnotation("N₂O Asym. Stretch (4.49 µm / 2224 cm⁻¹)", 4496.0)
        )
        norm.contains("SO2") -> listOf(
            IrBandAnnotation("SO₂ Stretch (7.34 µm / 1362 cm⁻¹)", 7342.0)
        )
        else -> emptyList()
    }
}

@Composable
private fun SpectrumPlotView(
    modifier: Modifier = Modifier,
    points: List<PointEntity>,
    formula: String = ""
) {
    var isLogScale by remember { mutableStateOf(true) }
    var xUnitMode by remember { mutableIntStateOf(0) } // 0 nm, 1 µm, 2 cm⁻¹, 3 THz
    var hoveredPoint by remember { mutableStateOf<PointEntity?>(null) }
    val density = LocalDensity.current
    val irBands = remember(formula) { getIrBandAnnotations(formula) }
    val peakAnalysis = remember(points) { analyzePeaks(points) }

    val unitLabel = when (xUnitMode) {
        1 -> "µm"
        2 -> "cm⁻¹"
        3 -> "THz"
        else -> "nm"
    }

    fun convertWavelength(wavelengthNm: Double): Double = when (xUnitMode) {
        1 -> wavelengthNm / 1000.0
        2 -> 1e7 / wavelengthNm
        3 -> 299792.458 / wavelengthNm
        else -> wavelengthNm
    }

    fun formatXAxis(wavelengthNm: Double): String = when (xUnitMode) {
        1 -> "${fmt(wavelengthNm / 1000.0)} µm"
        2 -> "${fmt(1e7 / wavelengthNm)} cm⁻¹"
        3 -> "${fmt(299792.458 / wavelengthNm)} THz"
        else -> "${fmt(wavelengthNm)} nm"
    }

    Column(modifier = modifier.padding(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hoveredPoint != null) {
                        val xValStr = when (xUnitMode) {
                            1 -> "${fmt(hoveredPoint!!.wavelengthNm / 1000.0)} µm"
                            2 -> "${fmt(1e7 / hoveredPoint!!.wavelengthNm)} cm⁻¹"
                            3 -> "${fmt(299792.458 / hoveredPoint!!.wavelengthNm)} THz"
                            else -> "${fmt(hoveredPoint!!.wavelengthNm)} nm"
                        }
                        "X = $xValStr   σ = ${"%.3e".format(hoveredPoint!!.value)} cm²/mol"
                    } else {
                        "Absorption Cross Section (cm²/molecule)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (hoveredPoint != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hoveredPoint != null) "Tap / Drag graph to inspect" else "Touch graph to inspect exact values",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (irBands.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "IR Bands: " + irBands.joinToString(" • ") { it.label },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { xUnitMode = (xUnitMode + 1) % 4 },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(unitLabel, style = MaterialTheme.typography.labelSmall)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Log Y", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(2.dp))
                    Switch(
                        checked = isLogScale,
                        onCheckedChange = { isLogScale = it }
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(points, isLogScale) {
                        detectTapGestures { offset ->
                            val p = findNearestPoint(offset, points, size.width.toFloat(), density.density, xUnitMode)
                            hoveredPoint = p
                        }
                    }
                    .pointerInput(points, isLogScale) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val p = findNearestPoint(change.position, points, size.width.toFloat(), density.density, xUnitMode)
                            hoveredPoint = p
                        }
                    }
            ) {
                if (points.size < 2) return@Canvas

                val densityScale = density.density
                val leftPadding = 90f * densityScale
                val bottomPadding = 40f * densityScale
                val topPadding = 16f * densityScale
                val rightPadding = 16f * densityScale

                val l = leftPadding
                val b = size.height - bottomPadding
                val r = size.width - rightPadding
                val t = topPadding

                val xs = points.map { convertWavelength(it.wavelengthNm) }
                val rawY = points.map { it.value }

                val ys = if (isLogScale) {
                    rawY.map { if (it > 0) log10(it) else Double.NaN }
                } else rawY

                val validIndices = ys.indices.filter { ys[it].isFinite() }
                if (validIndices.isEmpty()) return@Canvas

                val xmin = xs.min()
                val xmax = xs.max()
                val validY = validIndices.map { ys[it] }
                var ymin = validY.min()
                var ymax = validY.max()

                if (ymin == ymax) {
                    ymin -= 1.0
                    ymax += 1.0
                }

                fun mapX(v: Double): Float =
                    (l + ((v - xmin) / (xmax - xmin).coerceAtLeast(1e-12) * (r - l))).toFloat()

                fun mapY(v: Double): Float =
                    (b - ((v - ymin) / (ymax - ymin).coerceAtLeast(1e-30) * (b - t))).toFloat()

                // Draw Grid lines
                val gridColor = Color.LightGray.copy(alpha = 0.4f)
                val numXTicks = 5
                for (i in 0..numXTicks) {
                    val frac = i / numXTicks.toDouble()
                    val xVal = xmin + frac * (xmax - xmin)
                    val xPx = mapX(xVal)
                    drawLine(gridColor, Offset(xPx, t), Offset(xPx, b))
                }

                val numYTicks = 5
                for (i in 0..numYTicks) {
                    val frac = i / numYTicks.toDouble()
                    val yVal = ymin + frac * (ymax - ymin)
                    val yPx = mapY(yVal)
                    drawLine(gridColor, Offset(l, yPx), Offset(r, yPx))
                }

                // Draw IR vibrational band reference lines
                irBands.forEach { band ->
                    val bandX = convertWavelength(band.wavelengthNm)
                    if (bandX in xmin.coerceAtMost(xmax)..xmin.coerceAtLeast(xmax)) {
                        val bx = mapX(bandX)
                        drawLine(
                            color = Color.Red.copy(alpha = 0.6f),
                            start = Offset(bx, t),
                            end = Offset(bx, b),
                            strokeWidth = 2f,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }
                }

                // Axes
                val axisColor = Color.Gray
                drawLine(axisColor, Offset(l, t), Offset(l, b), strokeWidth = 2f)
                drawLine(axisColor, Offset(l, b), Offset(r, b), strokeWidth = 2f)

                // Axis labels
                val textPaint = Paint().apply {
                    color = android.graphics.Color.DKGRAY
                    textSize = 10f * densityScale
                    isAntiAlias = true
                }

                for (i in 0..numXTicks) {
                    val frac = i / numXTicks.toDouble()
                    val xVal = xmin + frac * (xmax - xmin)
                    val xPx = mapX(xVal)
                    val tickText = when (xUnitMode) {
                        1 -> "%.2f".format(xVal)
                        2 -> "%.0f".format(xVal)
                        3 -> "%.1f".format(xVal)
                        else -> "%.0f".format(xVal)
                    }
                    drawContext.canvas.nativeCanvas.drawText(tickText, xPx - 15f, b + 24f * densityScale, textPaint)
                }

                for (i in 0..numYTicks) {
                    val frac = i / numYTicks.toDouble()
                    val yVal = ymin + frac * (ymax - ymin)
                    val yPx = mapY(yVal)
                    val label = if (isLogScale) "10^%.0f".format(yVal) else "%.1e".format(yVal)
                    drawContext.canvas.nativeCanvas.drawText(label, 6f, yPx + 4f, textPaint)
                }

                // Plot line
                val path = Path()
                var started = false

                for (i in points.indices) {
                    val yVal = ys[i]
                    if (yVal.isFinite()) {
                        val px = mapX(xs[i])
                        val py = mapY(yVal)
                        if (!started) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                    }
                }

                if (started) {
                    drawPath(path = path, color = Color(0xFF006A65), style = Stroke(width = 3f * densityScale))
                }

                // Automatic Peak Detection & Callout Badges
                val peaks = findLocalPeaks(points)
                val badgePaint = Paint().apply {
                    color = android.graphics.Color.WHITE
                    style = Paint.Style.FILL
                    isAntiAlias = true
                }
                val badgeBorderPaint = Paint().apply {
                    color = android.graphics.Color.parseColor("#006A65")
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f * densityScale
                    isAntiAlias = true
                }
                val badgeTextPaint = Paint().apply {
                    color = android.graphics.Color.parseColor("#006A65")
                    textSize = 9f * densityScale
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    isAntiAlias = true
                }

                peaks.take(2).forEachIndexed { idx, peak ->
                    val px = mapX(convertWavelength(peak.wavelengthNm))
                    val pyVal = if (isLogScale) {
                        if (peak.value > 0) log10(peak.value) else Double.NaN
                    } else peak.value

                    if (pyVal.isFinite()) {
                        val py = mapY(pyVal)
                        val accentColor = if (idx == 0) Color(0xFFFF6D00) else Color(0xFF006A65)

                        drawCircle(accentColor, radius = 5f * densityScale, center = Offset(px, py))

                        val labelText = when (xUnitMode) {
                            1 -> "λ = ${fmt(peak.wavelengthNm / 1000.0)} µm"
                            2 -> "ν̃ = ${fmt(1e7 / peak.wavelengthNm)} cm⁻¹"
                            3 -> "f = ${fmt(299792.458 / peak.wavelengthNm)} THz"
                            else -> "λ = ${fmt(peak.wavelengthNm)} nm"
                        }
                        val textWidth = badgeTextPaint.measureText(labelText)
                        val badgeW = textWidth + 10f * densityScale
                        val badgeH = 16f * densityScale

                        val badgeX = (px - badgeW / 2f).coerceIn(l, r - badgeW)
                        val badgeY = (py - 22f * densityScale).coerceIn(t, b - badgeH)

                        drawLine(accentColor.copy(alpha = 0.7f), Offset(px, py), Offset(px, badgeY + badgeH), strokeWidth = 1.5f * densityScale)

                        drawContext.canvas.nativeCanvas.drawRoundRect(
                            badgeX, badgeY, badgeX + badgeW, badgeY + badgeH,
                            6f * densityScale, 6f * densityScale,
                            badgePaint
                        )
                        drawContext.canvas.nativeCanvas.drawRoundRect(
                            badgeX, badgeY, badgeX + badgeW, badgeY + badgeH,
                            6f * densityScale, 6f * densityScale,
                            badgeBorderPaint
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            labelText,
                            badgeX + 5f * densityScale,
                            badgeY + 12f * densityScale,
                            badgeTextPaint
                        )
                    }
                }

                // Draw Hover Crosshair
                if (hoveredPoint != null) {
                    val hx = mapX(convertWavelength(hoveredPoint!!.wavelengthNm))
                    val hyVal = if (isLogScale) {
                        if (hoveredPoint!!.value > 0) log10(hoveredPoint!!.value) else Double.NaN
                    } else hoveredPoint!!.value

                    if (hyVal.isFinite()) {
                        val hy = mapY(hyVal)
                        val crossColor = Color(0xFFD81B60)
                        drawLine(crossColor, Offset(hx, t), Offset(hx, b), strokeWidth = 2f)
                        drawLine(crossColor, Offset(l, hy), Offset(r, hy), strokeWidth = 2f)
                        drawCircle(crossColor, radius = 6f * densityScale, center = Offset(hx, hy))
                    }
                }
            }
        }
        if (peakAnalysis.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Peak Analysis (${peakAnalysis.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    peakAnalysis.take(3).forEach { peak ->
                        val position = when (xUnitMode) {
                            1 -> "${fmt(peak.wavelengthNm / 1000.0)} µm"
                            2 -> "${fmt(1e7 / peak.wavelengthNm)} cm⁻¹"
                            3 -> "${fmt(299792.458 / peak.wavelengthNm)} THz"
                            else -> "${fmt(peak.wavelengthNm)} nm"
                        }
                        val fwhm = when (xUnitMode) {
                            1 -> "${fmt(peak.fwhmNm / 1000.0)} µm"
                            2 -> "${fmt(kotlin.math.abs(1e7 / peak.wavelengthNm - 1e7 / (peak.wavelengthNm + peak.fwhmNm)))} cm⁻¹"
                            3 -> "${fmt(299792.458 * peak.fwhmNm / (peak.wavelengthNm * (peak.wavelengthNm + peak.fwhmNm)))} THz"
                            else -> "${fmt(peak.fwhmNm)} nm"
                        }
                        Text(
                            "$position • σ ${"%.3e".format(peak.value)} • FWHM $fwhm • Area ${"%.3e".format(peak.area)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OverlaySpectrumDialog(
    overlayList: List<SpectrumWithPoints>,
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    var isLogScale by remember { mutableStateOf(true) }
    var hoveredWavelength by remember { mutableStateOf<Double?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .fillMaxHeight(0.90f),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Multi-Spectrum Overlay", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Comparing ${overlayList.size} spectra", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Log Y", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(4.dp))
                    Switch(checked = isLogScale, onCheckedChange = { isLogScale = it })
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxSize()) {
                // Legend list
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    overlayList.forEachIndexed { idx, spec ->
                        val color = OVERLAY_COLORS[idx % OVERLAY_COLORS.size]
                        FilterChip(
                            selected = true,
                            onClick = { vm.toggleMultiSelect(spec.entity.id) },
                            label = {
                                Text(
                                    text = "${spec.entity.formula} ${if (spec.entity.speciesName.isNotBlank()) "(${spec.entity.speciesName})" else ""}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(color, shape = androidx.compose.foundation.shape.CircleShape)
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                            }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (hoveredWavelength != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "λ = ${fmt(hoveredWavelength!!)} nm",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            overlayList.forEachIndexed { idx, item ->
                                val color = OVERLAY_COLORS[idx % OVERLAY_COLORS.size]
                                val pt = item.points.minByOrNull { kotlin.math.abs(it.wavelengthNm - hoveredWavelength!!) }
                                if (pt != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(8.dp).background(color, shape = androidx.compose.foundation.shape.CircleShape))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${item.entity.formula}: σ = ${"%.3e".format(pt.value)} cm²/mol",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    OverlaySpectrumPlot(
                        overlayList = overlayList,
                        isLogScale = isLogScale,
                        onHoverWavelength = { hoveredWavelength = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun OverlaySpectrumPlot(
    overlayList: List<SpectrumWithPoints>,
    isLogScale: Boolean,
    onHoverWavelength: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    Canvas(
        modifier = modifier
            .pointerInput(overlayList, isLogScale) {
                detectTapGestures { offset ->
                    val wl = calculateHoverWavelength(offset.x, overlayList, size.width.toFloat(), density.density)
                    onHoverWavelength(wl)
                }
            }
            .pointerInput(overlayList, isLogScale) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val wl = calculateHoverWavelength(change.position.x, overlayList, size.width.toFloat(), density.density)
                    onHoverWavelength(wl)
                }
            }
    ) {
        val allPoints = overlayList.flatMap { it.points }
        if (allPoints.isEmpty()) return@Canvas

        val densityScale = density.density
        val leftPadding = 90f * densityScale
        val bottomPadding = 40f * densityScale
        val topPadding = 16f * densityScale
        val rightPadding = 16f * densityScale

        val l = leftPadding
        val b = size.height - bottomPadding
        val r = size.width - rightPadding
        val t = topPadding

        val allXs = allPoints.map { it.wavelengthNm }
        val xmin = allXs.minOrNull() ?: 200.0
        val xmax = allXs.maxOrNull() ?: 400.0

        val allYsRaw = allPoints.map { it.value }
        val allYs = if (isLogScale) {
            allYsRaw.map { if (it > 0) log10(it) else Double.NaN }.filter { it.isFinite() }
        } else allYsRaw.filter { it.isFinite() }

        if (allYs.isEmpty()) return@Canvas

        var ymin = allYs.minOrNull() ?: -22.0
        var ymax = allYs.maxOrNull() ?: -17.0

        if (ymin == ymax) {
            ymin -= 1.0
            ymax += 1.0
        }

        fun mapX(v: Double): Float =
            (l + ((v - xmin) / (xmax - xmin).coerceAtLeast(1e-12) * (r - l))).toFloat()

        fun mapY(v: Double): Float =
            (b - ((v - ymin) / (ymax - ymin).coerceAtLeast(1e-30) * (b - t))).toFloat()

        // Grid lines
        val gridColor = Color.LightGray.copy(alpha = 0.4f)
        val numXTicks = 5
        for (i in 0..numXTicks) {
            val frac = i / numXTicks.toDouble()
            val xVal = xmin + frac * (xmax - xmin)
            val xPx = mapX(xVal)
            drawLine(gridColor, Offset(xPx, t), Offset(xPx, b))
        }

        val numYTicks = 5
        for (i in 0..numYTicks) {
            val frac = i / numYTicks.toDouble()
            val yVal = ymin + frac * (ymax - ymin)
            val yPx = mapY(yVal)
            drawLine(gridColor, Offset(l, yPx), Offset(r, yPx))
        }

        // Axes
        val axisColor = Color.Gray
        drawLine(axisColor, Offset(l, t), Offset(l, b), strokeWidth = 2f)
        drawLine(axisColor, Offset(l, b), Offset(r, b), strokeWidth = 2f)

        // Axis labels
        val textPaint = Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 10f * densityScale
            isAntiAlias = true
        }

        for (i in 0..numXTicks) {
            val frac = i / numXTicks.toDouble()
            val xVal = xmin + frac * (xmax - xmin)
            val xPx = mapX(xVal)
            drawContext.canvas.nativeCanvas.drawText("%.0f".format(xVal), xPx - 15f, b + 24f * densityScale, textPaint)
        }

        for (i in 0..numYTicks) {
            val frac = i / numYTicks.toDouble()
            val yVal = ymin + frac * (ymax - ymin)
            val yPx = mapY(yVal)
            val label = if (isLogScale) "10^%.0f".format(yVal) else "%.1e".format(yVal)
            drawContext.canvas.nativeCanvas.drawText(label, 6f, yPx + 4f, textPaint)
        }

        // Draw curves for each spectrum
        overlayList.forEachIndexed { idx, item ->
            val color = OVERLAY_COLORS[idx % OVERLAY_COLORS.size]
            val pts = item.points.sortedBy { it.wavelengthNm }
            if (pts.size < 2) return@forEachIndexed

            val path = Path()
            var started = false

            pts.forEach { pt ->
                val yVal = if (isLogScale) {
                    if (pt.value > 0) log10(pt.value) else Double.NaN
                } else pt.value

                if (yVal.isFinite()) {
                    val px = mapX(pt.wavelengthNm)
                    val py = mapY(yVal)
                    if (!started) {
                        path.moveTo(px, py)
                        started = true
                    } else {
                        path.lineTo(px, py)
                    }
                }
            }

            if (started) {
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 3f * densityScale)
                )
            }
        }
    }
}

private fun calculateHoverWavelength(
    touchX: Float,
    overlayList: List<SpectrumWithPoints>,
    totalWidth: Float,
    densityScale: Float
): Double? {
    val leftPadding = 90f * densityScale
    val rightPadding = 16f * densityScale
    val l = leftPadding
    val r = totalWidth - rightPadding

    if (touchX < l || touchX > r) return null

    val allPoints = overlayList.flatMap { it.points }
    if (allPoints.isEmpty()) return null

    val allXs = allPoints.map { it.wavelengthNm }
    val xmin = allXs.minOrNull() ?: return null
    val xmax = allXs.maxOrNull() ?: return null

    val frac = ((touchX - l) / (r - l)).coerceIn(0f, 1f)
    return xmin + frac * (xmax - xmin)
}

private fun findNearestPoint(touchPos: Offset, points: List<PointEntity>, totalWidth: Float, densityScale: Float, xUnitMode: Int): PointEntity? {
    if (points.isEmpty()) return null
    val leftPadding = 90f * densityScale
    val rightPadding = 16f * densityScale
    val l = leftPadding
    val r = totalWidth - rightPadding

    if (touchPos.x < l || touchPos.x > r) return null

    fun convert(nm: Double): Double = when (xUnitMode) {
        1 -> nm / 1000.0
        2 -> 1e7 / nm
        3 -> 299792.458 / nm
        else -> nm
    }
    val xs = points.map { convert(it.wavelengthNm) }
    val xmin = xs.min()
    val xmax = xs.max()

    val frac = ((touchPos.x - l) / (r - l)).coerceIn(0f, 1f)
    val targetX = xmin + frac * (xmax - xmin)

    return points.minByOrNull { kotlin.math.abs(convert(it.wavelengthNm) - targetX) }
}

@Composable
private fun PointsTableView(points: List<PointEntity>, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${points.size} Data Points",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = {
                    val text = points.joinToString("\n") { "${it.wavelengthNm}\t${it.value}\t${it.error ?: ""}" }
                    clipboard.setText(AnnotatedString(text))
                }
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy Table")
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("λ (nm)", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("σ (cm²/mol)", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("Error", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider()
                }

                items(points) { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(fmt(p.wavelengthNm), modifier = Modifier.weight(1f))
                        Text("%.3e".format(p.value), modifier = Modifier.weight(1f))
                        Text(if (p.error != null) "%.2e".format(p.error) else "—", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditMetadataDialog(
    spectrum: SpectrumEntity,
    onDismiss: () -> Unit,
    onSave: (SpectrumEntity) -> Unit
) {
    var formula by remember { mutableStateOf(spectrum.formula) }
    var speciesName by remember { mutableStateOf(spectrum.speciesName) }
    var cas by remember { mutableStateOf(spectrum.cas) }
    var authorYear by remember { mutableStateOf(spectrum.authorYear) }
    var temperature by remember { mutableStateOf(spectrum.temperatureK?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Metadata") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = formula,
                    onValueChange = { formula = it },
                    label = { Text("Formula") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = speciesName,
                    onValueChange = { speciesName = it },
                    label = { Text("Species Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = cas,
                    onValueChange = { cas = it },
                    label = { Text("CAS Registry Number") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = authorYear,
                    onValueChange = { authorYear = it },
                    label = { Text("Author / Year / Source") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = temperature,
                    onValueChange = { temperature = it },
                    label = { Text("Temperature (K)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        spectrum.copy(
                            formula = formula.trim(),
                            speciesName = speciesName.trim(),
                            cas = cas.trim(),
                            authorYear = authorYear.trim(),
                            temperatureK = temperature.toDoubleOrNull()
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun fmt(d: Double): String = if (d % 1.0 == 0.0) "%.0f".format(d) else "%.1f".format(d)

private data class PeakAnalysis(
    val wavelengthNm: Double,
    val value: Double,
    val fwhmNm: Double,
    val area: Double
)

private fun analyzePeaks(points: List<PointEntity>): List<PeakAnalysis> {
    val sorted = points.sortedBy { it.wavelengthNm }
    if (sorted.size < 3) return emptyList()
    val peaks = findLocalPeaks(sorted.map { it })
    val maxValue = sorted.maxOf { it.value }
    val threshold = maxValue * 0.15
    return peaks.mapNotNull { peak ->
        val centerIndex = sorted.indexOfFirst { it.spectrumId == peak.spectrumId && it.wavelengthNm == peak.wavelengthNm }
        if (centerIndex < 0) return@mapNotNull null
        val halfHeight = peak.value / 2.0
        var leftIndex = centerIndex
        while (leftIndex > 0 && sorted[leftIndex].value > halfHeight) leftIndex--
        var rightIndex = centerIndex
        while (rightIndex < sorted.lastIndex && sorted[rightIndex].value > halfHeight) rightIndex++
        val fwhm = if (rightIndex > leftIndex) sorted[rightIndex].wavelengthNm - sorted[leftIndex].wavelengthNm else 0.0
        val localStart = (leftIndex - 1).coerceAtLeast(0)
        val localEnd = (rightIndex + 1).coerceAtMost(sorted.lastIndex)
        var area = 0.0
        for (i in localStart until localEnd) {
            val dx = sorted[i + 1].wavelengthNm - sorted[i].wavelengthNm
            area += (sorted[i].value + sorted[i + 1].value) * 0.5 * dx
        }
        if (peak.value >= threshold) PeakAnalysis(peak.wavelengthNm, peak.value, fwhm, area) else null
    }.sortedByDescending { it.value }
}

private fun findLocalPeaks(points: List<PointEntity>): List<PointEntity> {
    if (points.size < 3) return points
    val sorted = points.sortedBy { it.wavelengthNm }
    val maxVal = sorted.maxOfOrNull { it.value } ?: return emptyList()
    val threshold = maxVal * 0.15

    val peaks = mutableListOf<PointEntity>()
    for (i in 1 until sorted.size - 1) {
        val prev = sorted[i - 1].value
        val curr = sorted[i].value
        val next = sorted[i + 1].value
        if (curr >= prev && curr >= next && curr >= threshold) {
            peaks.add(sorted[i])
        }
    }
    return peaks.sortedByDescending { it.value }
}
