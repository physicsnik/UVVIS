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
import com.xx.uvvis.buildCitation
import com.xx.uvvis.integratePhotolysisRate
import com.xx.uvvis.isRecommendedSpectrum
import com.xx.uvvis.knownPhotolysisPathways
import com.xx.uvvis.normalizeChemicalFormula
import com.xx.uvvis.SortOrder
import com.xx.uvvis.ThemeMode
import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import com.xx.uvvis.data.SpectrumWithPoints
import kotlin.math.log10
import kotlin.math.pow



@Composable
fun SearchPanel(vm: MainViewModel) {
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
fun SpectrumList(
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
fun SpectrumCard(spectrum: SpectrumEntity, vm: MainViewModel) {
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
fun SpectrumDetailScreen(
    spectrum: SpectrumEntity,
    points: List<PointEntity>,
    vm: MainViewModel,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val peakPoint = remember(points) { points.maxByOrNull { it.value } }
    val catalog by vm.catalog.collectAsState()
    val relatedSpectra = remember(spectrum.id, spectrum.formula, spectrum.cas, catalog) {
        catalog.filter { candidate ->
            candidate.id != spectrum.id &&
                (candidate.formula == spectrum.formula ||
                    (spectrum.cas.isNotBlank() && candidate.cas == spectrum.cas))
        }.take(5)
    }
    val uncertaintyCoverage = remember(points) {
        if (points.isEmpty()) 0 else points.count { it.error != null } * 100 / points.size
    }
    val qualityLabel = when {
        isRecommendedSpectrum(spectrum) -> "Recommended reference"
        spectrum.sourceFile.contains("NIST", ignoreCase = true) -> "Reference spectrum"
        else -> "Measured / imported record"
    }

    val estimatedJ = remember(points) {
        integratePhotolysisRate(points, 1.0, 1.0, ::estimateActinicFlux).ratePerSecond
    }

    val isNist = spectrum.authorYear.contains("NIST", ignoreCase = true) || spectrum.sourceFile.contains("NIST", ignoreCase = true)
    val casClean = spectrum.cas.replace("-", "")
    val targetUrl = if (isNist) {
        if (casClean.isNotBlank()) "https://webbook.nist.gov/cgi/cbook.cgi?ID=C$casClean&Units=SI" else "https://webbook.nist.gov/chemistry/"
    } else {
        spectrum.webUrl.ifBlank { ATLAS_URL }
    }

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

                if (estimatedJ > 1e-12) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Reference J (φ=1) ≈ ${"%.2e".format(estimatedJ)} s⁻¹ • τ ≈ ${formatLifetime(1.0 / estimatedJ)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "$qualityLabel • uncertainty reported for $uncertaintyCoverage% of points",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Original data", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(buildCitation(spectrum)))
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.FormatQuote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy citation", maxLines = 1)
                    }
                }
                if (relatedSpectra.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Related measurements", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    relatedSpectra.forEach { related ->
                        TextButton(
                            onClick = { vm.selectedId.value = related.id },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "${related.formula} • ${related.authorYear} • ${related.temperatureK?.let { "${fmt(it)} K" } ?: "temperature n/a"}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val pathways = knownPhotolysisPathways(spectrum.formula)
                if (pathways.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Possible primary photolysis channels", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    pathways.forEach { pathway ->
                        Text(pathway.equation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            pathway.productFormulas.forEach { product ->
                                val matches = catalog.filter {
                                    normalizeChemicalFormula(it.formula) == normalizeChemicalFormula(product)
                                }
                                if (matches.isEmpty()) {
                                    AssistChip(onClick = {}, label = { Text("$product • no offline record") })
                                } else {
                                    TextButton(onClick = { vm.selectedId.value = matches.first().id }) {
                                        Text("$product • ${matches.size} spectra")
                                    }
                                }
                            }
                        }
                    }
                    Text("Qualitative reaction links only; branching ratios and quantum yields are not included.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(selected = selectedTab == 0, onClick = { selectedTab = 0 }, shape = SegmentedButtonDefaults.itemShape(index = 0, count = 5)) {
                Text("Plot", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            SegmentedButton(selected = selectedTab == 1, onClick = { selectedTab = 1 }, shape = SegmentedButtonDefaults.itemShape(index = 1, count = 5)) {
                Text("Peaks", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            SegmentedButton(selected = selectedTab == 2, onClick = { selectedTab = 2 }, shape = SegmentedButtonDefaults.itemShape(index = 2, count = 5)) {
                Text("Beer", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            SegmentedButton(selected = selectedTab == 3, onClick = { selectedTab = 3 }, shape = SegmentedButtonDefaults.itemShape(index = 3, count = 5)) {
                Text("J-val", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            SegmentedButton(selected = selectedTab == 4, onClick = { selectedTab = 4 }, shape = SegmentedButtonDefaults.itemShape(index = 4, count = 5)) {
                Text("Data", style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
                    var showPlotExportMenu by remember { mutableStateOf(false) }
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth()) {
                            Text(
                                "Export plot",
                                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Box(Modifier.align(Alignment.CenterEnd)) {
                                IconButton(onClick = { showPlotExportMenu = true }) {
                                    Icon(Icons.Default.FileDownload, contentDescription = "Export plot")
                                }
                                DropdownMenu(expanded = showPlotExportMenu, onDismissRequest = { showPlotExportMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Share PNG image") },
                                        onClick = {
                                            showPlotExportMenu = false
                                            shareSpectrumPng(context, spectrum, points)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share SVG vector plot") },
                                        onClick = {
                                            showPlotExportMenu = false
                                            shareSpectrumSvg(context, spectrum, points)
                                        }
                                    )
                                }
                            }
                        }
                        SpectrumPlotView(
                            points = points,
                            formula = spectrum.formula,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
                1 -> PeaksAndBandsView(points = points, modifier = Modifier.fillMaxSize())
                2 -> BeerLambertCalculatorView(points = points, modifier = Modifier.fillMaxSize())
                3 -> PhotolysisAnalysisView(spectrum = spectrum, points = points, vm = vm, modifier = Modifier.fillMaxSize())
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
fun PeaksAndBandsView(
    points: List<PointEntity>,
    modifier: Modifier = Modifier
) {
    val peaks = remember(points) { com.xx.uvvis.detectPeaks(points) }

    var lowerBandStr by remember(points) {
        val min = points.minOfOrNull { it.wavelengthNm } ?: 200.0
        mutableStateOf(fmt(min))
    }
    var upperBandStr by remember(points) {
        val max = points.maxOfOrNull { it.wavelengthNm } ?: 400.0
        mutableStateOf(fmt(max))
    }

    val lowerNm = lowerBandStr.toDoubleOrNull() ?: 0.0
    val upperNm = upperBandStr.toDoubleOrNull() ?: 0.0
    val bandArea = remember(points, lowerNm, upperNm) {
        com.xx.uvvis.integrateBandArea(points, lowerNm, upperNm)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Automated Peak Detection & FWHM", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (peaks.isEmpty()) {
            Text("No distinct absorption peaks identified.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Peak (λ_max)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("Cross Section", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("FWHM", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider()
                    peaks.forEach { peak ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${fmt(peak.wavelengthNm)} nm", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("%.3e".format(peak.value), style = MaterialTheme.typography.bodySmall)
                            Text(peak.fwhmNm?.let { "${fmt(it)} nm" } ?: "N/A", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("Spectral Band Area Integration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Integrates cross-section over a wavelength range: ∫ σ(λ) dλ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = lowerBandStr,
                onValueChange = { lowerBandStr = it },
                label = { Text("Lower λ (nm)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(8.dp)
            )
            OutlinedTextField(
                value = upperBandStr,
                onValueChange = { upperBandStr = it },
                label = { Text("Upper λ (nm)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(8.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = false,
                onClick = { lowerBandStr = "100"; upperBandStr = "280" },
                label = { Text("UV-C (100–280nm)") }
            )
            FilterChip(
                selected = false,
                onClick = { lowerBandStr = "280"; upperBandStr = "315" },
                label = { Text("UV-B (280–315nm)") }
            )
            FilterChip(
                selected = false,
                onClick = { lowerBandStr = "315"; upperBandStr = "400" },
                label = { Text("UV-A (315–400nm)") }
            )
            FilterChip(
                selected = false,
                onClick = { lowerBandStr = "400"; upperBandStr = "700" },
                label = { Text("Visible (400–700nm)") }
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Integrated Band Area:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(
                    "%.4e cm² · molecule⁻¹ · nm".format(bandArea),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

