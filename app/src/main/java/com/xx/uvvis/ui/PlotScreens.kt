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
import com.xx.uvvis.integratePhotolysisRate
import com.xx.uvvis.integrateBandArea
import com.xx.uvvis.SortOrder
import com.xx.uvvis.ThemeMode
import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import com.xx.uvvis.data.SpectrumWithPoints
import kotlin.math.log10
import kotlin.math.pow


@Composable
fun BeerLambertCalculatorView(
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

fun findNearestAbsorbancePoint(touchX: Float, points: List<Pair<Double, Double>>, totalWidth: Float, densityScale: Float): Pair<Double, Double>? {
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

fun estimateActinicFlux(wl: Double): Double {
    return when {
        wl < 290 -> 0.0
        wl < 310 -> 1e9 * 10.0.pow((wl - 290) / 20.0 * 5)
        wl < 400 -> 1e14 + (wl - 310) / 90.0 * 4e14
        wl < 700 -> 5e14
        else -> 0.0
    }
}

fun formatLifetime(seconds: Double): String {
    return when {
        seconds < 60 -> "%.1f sec".format(seconds)
        seconds < 3600 -> "%.1f min".format(seconds / 60.0)
        seconds < 86400 -> "%.1f hours".format(seconds / 3600.0)
        else -> "%.1f days".format(seconds / 86400.0)
    }
}

@Composable
fun PhotolysisAnalysisView(
    spectrum: SpectrumEntity,
    points: List<PointEntity>,
    vm: MainViewModel,
    modifier: Modifier = Modifier
) {
    var yieldText by remember(spectrum.id) {
        mutableStateOf(vm.quantumYieldFor(spectrum.id)?.toString() ?: "")
    }
    var fluxScale by remember(spectrum.id) { mutableFloatStateOf(1f) }
    val parsedYield = yieldText.toDoubleOrNull()?.takeIf { it in 0.0..1.0 }
    val quantumYield = parsedYield ?: 0.0
    val result = remember(points, quantumYield, fluxScale) {
        com.xx.uvvis.integratePhotolysisRate(
            points = points,
            quantumYield = quantumYield,
            fluxScale = fluxScale.toDouble(),
            fluxAt = ::estimateActinicFlux
        )
    }
    val topContributions = remember(result) {
        result.contributions.sortedByDescending { it.second }.take(5)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Photolysis rate estimate", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Supply a wavelength-independent quantum yield. Flux presets scale the app’s approximate reference spectrum; they are not a radiative-transfer model.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = yieldText,
            onValueChange = { value ->
                if (value.all { it.isDigit() || it == '.' } && value.count { it == '.' } <= 1) yieldText = value
            },
            label = { Text("Quantum yield φ (0–1)") },
            supportingText = { Text("User supplied, 0–1; saved locally per spectrum and not bundled reference data") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { parsedYield?.let { vm.saveQuantumYield(spectrum.id, it) } },
            enabled = parsedYield != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Save yield for this spectrum")
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Reference" to 1f, "Low sun" to 0.5f, "Twilight" to 0.1f, "Night" to 0f).forEach { (label, scale) ->
                FilterChip(
                    selected = fluxScale == scale,
                    onClick = { fluxScale = scale },
                    label = { Text(label) }
                )
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "J = ${"%.3e".format(result.ratePerSecond)} s⁻¹",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    if (result.ratePerSecond > 0.0) "Lifetime τ ≈ ${formatLifetime(1.0 / result.ratePerSecond)}"
                    else "No photolysis under the selected flux",
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Text("Largest wavelength contributions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        if (topContributions.isEmpty()) {
            Text("No contribution for these inputs.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            topContributions.forEach { (wavelength, contribution) ->
                val percent = if (result.ratePerSecond > 0.0) contribution / result.ratePerSecond * 100.0 else 0.0
                Text("${fmt(wavelength)} nm • ${"%.1f".format(percent)}% of J", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

data class IrBandAnnotation(val label: String, val wavelengthNm: Double)

fun getIrBandAnnotations(formula: String): List<IrBandAnnotation> {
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

fun wavelengthToColor(wavelengthNm: Double): Color {
    val wl = wavelengthNm.toFloat()
    return when {
        wl in 380f..440f -> {
            val r = (-(wl - 440f) / (440f - 380f)).coerceIn(0f, 1f)
            Color(0.5f * r + 0.1f, 0.0f, 0.7f * r + 0.3f, 0.85f)
        }
        wl in 440f..490f -> {
            val g = ((wl - 440f) / (490f - 440f)).coerceIn(0f, 1f)
            Color(0.0f, g, 1.0f, 0.85f)
        }
        wl in 490f..510f -> {
            val r = (-(wl - 510f) / (510f - 490f)).coerceIn(0f, 1f)
            Color(0.0f, 1.0f, r, 0.85f)
        }
        wl in 510f..580f -> {
            val r = ((wl - 510f) / (580f - 510f)).coerceIn(0f, 1f)
            Color(r, 1.0f, 0.0f, 0.85f)
        }
        wl in 580f..645f -> {
            val g = (-(wl - 645f) / (645f - 580f)).coerceIn(0f, 1f)
            Color(1.0f, g, 0.0f, 0.85f)
        }
        wl in 645f..780f -> {
            Color(1.0f, 0.0f, 0.0f, 0.85f)
        }
        wl < 380f -> Color(0x667E57C2)
        else -> Color(0x668D6E63)
    }
}

@Composable
fun SpectrumPlotView(
    modifier: Modifier = Modifier,
    points: List<PointEntity>,
    formula: String = ""
) {
    var isLogScale by remember { mutableStateOf(true) }
    var xUnitMode by remember { mutableIntStateOf(0) } // 0 nm, 1 µm, 2 cm⁻¹, 3 THz
    var derivativeMode by remember { mutableIntStateOf(0) } // 0 Raw, 1 d1, 2 d2
    var zoomMinNm by remember { mutableStateOf<Double?>(null) }
    var zoomMaxNm by remember { mutableStateOf<Double?>(null) }
    var hoveredPoint by remember { mutableStateOf<PointEntity?>(null) }

    val density = LocalDensity.current
    val irBands = remember(formula) { getIrBandAnnotations(formula) }
    val plotPrimaryColor = MaterialTheme.colorScheme.primary
    val uncertaintyColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)

    val derivativePoints = remember(points) {
        if (points.size >= 5) com.xx.uvvis.computeDerivatives(points) else emptyList()
    }

    val activePoints = remember(points, derivativePoints, derivativeMode, zoomMinNm, zoomMaxNm) {
        val baseList = when (derivativeMode) {
            1 -> derivativePoints.map { PointEntity(0L, it.wavelengthNm, it.d1) }
            2 -> derivativePoints.map { PointEntity(0L, it.wavelengthNm, it.d2) }
            else -> points
        }
        if (zoomMinNm != null && zoomMaxNm != null && zoomMaxNm!! > zoomMinNm!!) {
            baseList.filter { it.wavelengthNm in zoomMinNm!!..zoomMaxNm!! }
        } else {
            baseList
        }
    }

    val peakAnalysis = remember(activePoints) { analyzePeaks(activePoints) }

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
                        "X = $xValStr   ${if (derivativeMode == 1) "dσ/dλ" else if (derivativeMode == 2) "d²σ/dλ²" else "σ"} = ${"%.3e".format(hoveredPoint!!.value)}"
                    } else {
                        when (derivativeMode) {
                            1 -> "1st Derivative dσ/dλ (cm² molecule⁻¹ nm⁻¹)"
                            2 -> "2nd Derivative d²σ/dλ² (cm² molecule⁻¹ nm⁻²)"
                            else -> "Absorption Cross Section (cm²/molecule)"
                        }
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
                        checked = isLogScale && derivativeMode == 0,
                        onCheckedChange = { if (derivativeMode == 0) isLogScale = it }
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = derivativeMode == 0,
                onClick = { derivativeMode = 0 },
                label = { Text("Raw σ") }
            )
            FilterChip(
                selected = derivativeMode == 1,
                onClick = { derivativeMode = 1; isLogScale = false },
                label = { Text("1st Deriv (dσ/dλ)") }
            )
            FilterChip(
                selected = derivativeMode == 2,
                onClick = { derivativeMode = 2; isLogScale = false },
                label = { Text("2nd Deriv (d²σ/dλ²)") }
            )
            Spacer(Modifier.width(4.dp))
            FilterChip(
                selected = zoomMinNm == null,
                onClick = { zoomMinNm = null; zoomMaxNm = null },
                label = { Text("Reset Zoom") }
            )
            FilterChip(
                selected = zoomMinNm == 100.0 && zoomMaxNm == 280.0,
                onClick = { zoomMinNm = 100.0; zoomMaxNm = 280.0 },
                label = { Text("UV-C") }
            )
            FilterChip(
                selected = zoomMinNm == 280.0 && zoomMaxNm == 315.0,
                onClick = { zoomMinNm = 280.0; zoomMaxNm = 315.0 },
                label = { Text("UV-B") }
            )
            FilterChip(
                selected = zoomMinNm == 315.0 && zoomMaxNm == 400.0,
                onClick = { zoomMinNm = 315.0; zoomMaxNm = 400.0 },
                label = { Text("UV-A") }
            )
            FilterChip(
                selected = zoomMinNm == 400.0 && zoomMaxNm == 700.0,
                onClick = { zoomMinNm = 400.0; zoomMaxNm = 700.0 },
                label = { Text("Visible") }
            )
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
                    .pointerInput(activePoints, isLogScale) {
                        detectTapGestures { offset ->
                            val p = findNearestPoint(offset, activePoints, size.width.toFloat(), density.density, xUnitMode)
                            hoveredPoint = p
                        }
                    }
                    .pointerInput(activePoints, isLogScale) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val p = findNearestPoint(change.position, activePoints, size.width.toFloat(), density.density, xUnitMode)
                            hoveredPoint = p
                        }
                    }
            ) {
                if (activePoints.size < 2) return@Canvas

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

                // Axes & Wavelength Color Strip
                val axisColor = Color.Gray
                drawLine(axisColor, Offset(l, t), Offset(l, b), strokeWidth = 2f)
                drawLine(axisColor, Offset(l, b), Offset(r, b), strokeWidth = 2f)

                if (xUnitMode == 0) {
                    val stripHeight = 5f * densityScale
                    val stepPx = 3f * densityScale
                    var curPx = l
                    while (curPx < r) {
                        val nextPx = minOf(curPx + stepPx, r)
                        val frac = (curPx - l) / (r - l)
                        val wl = xmin + frac * (xmax - xmin)
                        val stripColor = wavelengthToColor(wl)
                        drawRect(
                            color = stripColor,
                            topLeft = Offset(curPx, b + 1f),
                            size = androidx.compose.ui.geometry.Size(nextPx - curPx, stripHeight)
                        )
                        curPx = nextPx
                    }
                }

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
                    drawPath(path = path, color = plotPrimaryColor, style = Stroke(width = 3f * densityScale))
                }

                if (points.size <= 400) {
                    points.forEach { point ->
                        val error = point.error?.takeIf { it > 0.0 } ?: return@forEach
                        val lower = point.value - error
                        val upper = point.value + error
                        if (!isLogScale || lower > 0.0) {
                            val x = mapX(convertWavelength(point.wavelengthNm))
                            val yLow = mapY(if (isLogScale) log10(lower) else lower)
                            val yHigh = mapY(if (isLogScale) log10(upper) else upper)
                            val errorColor = uncertaintyColor
                            drawLine(errorColor, Offset(x, yLow), Offset(x, yHigh), strokeWidth = 1.5f * densityScale)
                            drawLine(errorColor, Offset(x - 3f * densityScale, yLow), Offset(x + 3f * densityScale, yLow), strokeWidth = 1.5f * densityScale)
                            drawLine(errorColor, Offset(x - 3f * densityScale, yHigh), Offset(x + 3f * densityScale, yHigh), strokeWidth = 1.5f * densityScale)
                        }
                    }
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
fun OverlaySpectrumDialog(
    overlayList: List<SpectrumWithPoints>,
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    var isLogScale by remember { mutableStateOf(true) }
    var normalizeEach by remember { mutableStateOf(false) }
    var commonRange by remember { mutableStateOf(false) }
    var bandStart by remember { mutableStateOf("300") }
    var bandEnd by remember { mutableStateOf("400") }
    var hoveredWavelength by remember { mutableStateOf<Double?>(null) }
    val context = LocalContext.current
    val lowerBandNm = bandStart.toDoubleOrNull()
    val upperBandNm = bandEnd.toDoubleOrNull()
    val bandResults = remember(overlayList, lowerBandNm, upperBandNm) {
        if (lowerBandNm == null || upperBandNm == null || upperBandNm <= lowerBandNm) emptyList()
        else overlayList.map { item ->
            val peak = analyzePeaks(item.points).firstOrNull()
            Triple(item, peak, integrateBandArea(item.points, lowerBandNm, upperBandNm))
        }
    }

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
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = normalizeEach, onClick = { normalizeEach = !normalizeEach }, label = { Text("Normalize peaks") })
                    FilterChip(selected = commonRange, onClick = { commonRange = !commonRange }, label = { Text("Shared wavelength range") })
                }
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
                                val low = item.points.minOfOrNull { it.wavelengthNm }
                                val high = item.points.maxOfOrNull { it.wavelengthNm }
                                val pt = if (low != null && high != null && hoveredWavelength!! in low..high) {
                                    item.points.minByOrNull { kotlin.math.abs(it.wavelengthNm - hoveredWavelength!!) }
                                } else null
                                if (pt != null) {
                                    val peak = item.points.maxOfOrNull { it.value }?.takeIf { it > 0.0 } ?: 1.0
                                    val inspected = if (normalizeEach) pt.value / peak else pt.value
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(8.dp).background(color, shape = androidx.compose.foundation.shape.CircleShape))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${item.entity.formula}: ${if (normalizeEach) "relative σ" else "σ"} = ${if (normalizeEach) "%.3f".format(inspected) else "%.3e".format(inspected)}",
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

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = bandStart,
                        onValueChange = { bandStart = it.filter { c -> c.isDigit() || c == '.' } },
                        modifier = Modifier.weight(1f),
                        label = { Text("Band start nm") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bandEnd,
                        onValueChange = { bandEnd = it.filter { c -> c.isDigit() || c == '.' } },
                        modifier = Modifier.weight(1f),
                        label = { Text("Band end nm") },
                        singleLine = true
                    )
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
                        normalizeEach = normalizeEach,
                        commonRange = commonRange,
                        hoveredWavelength = hoveredWavelength,
                        onHoverWavelength = { hoveredWavelength = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Batch analysis", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        val report = buildString {
                            appendLine("Spectrum,Source file,Source URL,Peak wavelength nm,Peak cross section,Band area")
                            bandResults.forEach { (item, peak, area) ->
                                appendLine("${item.entity.formula} ${item.entity.authorYear},${item.entity.sourceFile},${item.entity.webUrl},${peak?.wavelengthNm ?: ""},${peak?.value ?: ""},$area")
                            }
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "Batch spectral analysis")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(share, "Share batch analysis"))
                    }, enabled = bandResults.isNotEmpty()) {
                        Text("Share CSV")
                    }
                }
                bandResults.take(4).forEach { (item, peak, area) ->
                    Text(
                        "${item.entity.formula}: ${peak?.let { "peak ${fmt(it.wavelengthNm)} nm" } ?: "no peak"} • area ${"%.3e".format(area)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
fun OverlaySpectrumPlot(
    overlayList: List<SpectrumWithPoints>,
    isLogScale: Boolean,
    normalizeEach: Boolean = false,
    commonRange: Boolean = false,
    hoveredWavelength: Double? = null,
    onHoverWavelength: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val sharedMin = overlayList.mapNotNull { it.points.minOfOrNull { point -> point.wavelengthNm } }.maxOrNull()
    val sharedMax = overlayList.mapNotNull { it.points.maxOfOrNull { point -> point.wavelengthNm } }.minOrNull()
    val plotList = remember(overlayList, commonRange, sharedMin, sharedMax) {
        if (commonRange && sharedMin != null && sharedMax != null && sharedMin < sharedMax) {
            overlayList.map { item -> item.copy(points = item.points.filter { it.wavelengthNm in sharedMin..sharedMax }) }
        } else overlayList
    }

    Canvas(
        modifier = modifier
            .pointerInput(plotList, isLogScale) {
                detectTapGestures { offset ->
                    val wl = calculateHoverWavelength(offset.x, plotList, size.width.toFloat(), density.density)
                    onHoverWavelength(wl)
                }
            }
            .pointerInput(plotList, isLogScale) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val wl = calculateHoverWavelength(change.position.x, plotList, size.width.toFloat(), density.density)
                    onHoverWavelength(wl)
                }
            }
    ) {
        val allPoints = plotList.flatMap { it.points }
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

        val allYsRaw = plotList.flatMap { item ->
            val peak = item.points.maxOfOrNull { it.value }?.takeIf { it > 0.0 } ?: 1.0
            item.points.map { if (normalizeEach) it.value / peak else it.value }
        }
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
        plotList.forEachIndexed { idx, item ->
            val color = OVERLAY_COLORS[idx % OVERLAY_COLORS.size]
            val pts = item.points.sortedBy { it.wavelengthNm }
            if (pts.size < 2) return@forEachIndexed

            val path = Path()
            var started = false

            pts.forEach { pt ->
                val peak = pts.maxOfOrNull { it.value }?.takeIf { it > 0.0 } ?: 1.0
                val plottedValue = if (normalizeEach) pt.value / peak else pt.value
                val yVal = if (isLogScale) {
                    if (plottedValue > 0) log10(plottedValue) else Double.NaN
                } else plottedValue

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
        hoveredWavelength?.takeIf { it in xmin..xmax }?.let { wavelength ->
            val cursorX = mapX(wavelength)
            drawLine(Color(0xFFCC79A7), Offset(cursorX, t), Offset(cursorX, b), strokeWidth = 2f * densityScale)
        }
    }
}

fun calculateHoverWavelength(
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

fun findNearestPoint(touchPos: Offset, points: List<PointEntity>, totalWidth: Float, densityScale: Float, xUnitMode: Int): PointEntity? {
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
