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


@Composable
fun PointsTableView(points: List<PointEntity>, modifier: Modifier = Modifier) {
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
fun EditMetadataDialog(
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

fun fmt(d: Double): String = if (d % 1.0 == 0.0) "%.0f".format(d) else "%.1f".format(d)

data class PeakAnalysis(
    val wavelengthNm: Double,
    val value: Double,
    val fwhmNm: Double,
    val area: Double
)

fun analyzePeaks(points: List<PointEntity>): List<PeakAnalysis> {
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

fun findLocalPeaks(points: List<PointEntity>): List<PointEntity> {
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
