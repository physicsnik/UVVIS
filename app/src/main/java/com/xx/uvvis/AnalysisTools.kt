package com.xx.uvvis

import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import kotlin.math.max
import kotlin.math.min

data class PhotolysisResult(
    val ratePerSecond: Double,
    val contributions: List<Pair<Double, Double>>
)

fun integratePhotolysisRate(
    points: List<PointEntity>,
    quantumYield: Double,
    fluxScale: Double,
    fluxAt: (Double) -> Double
): PhotolysisResult {
    val sorted = points.sortedBy { it.wavelengthNm }
    if (sorted.size < 2 || quantumYield <= 0.0 || fluxScale <= 0.0) {
        return PhotolysisResult(0.0, emptyList())
    }
    val contributions = sorted.zipWithNext().map { (left, right) ->
        val width = right.wavelengthNm - left.wavelengthNm
        val leftRate = left.value.coerceAtLeast(0.0) * fluxAt(left.wavelengthNm)
        val rightRate = right.value.coerceAtLeast(0.0) * fluxAt(right.wavelengthNm)
        val contribution = ((leftRate + rightRate) * 0.5 * width * quantumYield * fluxScale)
            .coerceAtLeast(0.0)
        ((left.wavelengthNm + right.wavelengthNm) * 0.5) to contribution
    }
    return PhotolysisResult(contributions.sumOf { it.second }, contributions)
}

fun integrateBandArea(points: List<PointEntity>, lowerNm: Double, upperNm: Double): Double {
    if (!lowerNm.isFinite() || !upperNm.isFinite() || upperNm <= lowerNm) return 0.0
    val sorted = points.sortedBy { it.wavelengthNm }
    if (sorted.size < 2) return 0.0

    fun valueAt(wavelength: Double): Double? {
        val exact = sorted.binarySearchBy(wavelength) { it.wavelengthNm }
        if (exact >= 0) return sorted[exact].value
        val insertion = -exact - 1
        if (insertion == 0 || insertion >= sorted.size) return null
        val left = sorted[insertion - 1]
        val right = sorted[insertion]
        val fraction = (wavelength - left.wavelengthNm) / (right.wavelengthNm - left.wavelengthNm)
        return left.value + fraction * (right.value - left.value)
    }

    val start = max(lowerNm, sorted.first().wavelengthNm)
    val end = min(upperNm, sorted.last().wavelengthNm)
    if (end <= start) return 0.0
    val pointsInBand = listOf(start) + sorted.asSequence()
        .map { it.wavelengthNm }
        .filter { it > start && it < end }
        .toList() + end
    return pointsInBand.zipWithNext().sumOf { (a, b) ->
        val ya = valueAt(a) ?: 0.0
        val yb = valueAt(b) ?: 0.0
        (ya + yb) * 0.5 * (b - a)
    }
}

fun normalizedValues(points: List<PointEntity>): List<Pair<Double, Double>> {
    val maxValue = points.maxOfOrNull { it.value } ?: return emptyList()
    if (maxValue <= 0.0) return points.map { it.wavelengthNm to 0.0 }
    return points.map { it.wavelengthNm to (it.value / maxValue) }
}

data class PhotolysisPathway(val equation: String, val productFormulas: List<String>)

fun normalizeChemicalFormula(formula: String): String =
    formula.replace("₀", "0").replace("₁", "1").replace("₂", "2").replace("₃", "3")
        .replace("₄", "4").replace("₅", "5").replace("₆", "6").replace("₇", "7")
        .replace("₈", "8").replace("₉", "9").uppercase().replace(" ", "")

fun knownPhotolysisPathways(formula: String): List<PhotolysisPathway> = when (normalizeChemicalFormula(formula)) {
    "O3" -> listOf(
        PhotolysisPathway("O₃ + hν → O₂ + O(¹D)", listOf("O2", "O1D")),
        PhotolysisPathway("O₃ + hν → O₂ + O(³P)", listOf("O2", "O"))
    )
    "NO2" -> listOf(PhotolysisPathway("NO₂ + hν → NO + O(³P)", listOf("NO", "O")))
    "CL2" -> listOf(PhotolysisPathway("Cl₂ + hν → 2 Cl", listOf("Cl")))
    "BR2" -> listOf(PhotolysisPathway("Br₂ + hν → 2 Br", listOf("Br")))
    "I2" -> listOf(PhotolysisPathway("I₂ + hν → 2 I", listOf("I")))
    "H2O2" -> listOf(PhotolysisPathway("H₂O₂ + hν → 2 OH", listOf("OH")))
    "HNO3" -> listOf(PhotolysisPathway("HNO₃ + hν → OH + NO₂", listOf("OH", "NO2")))
    "N2O5" -> listOf(PhotolysisPathway("N₂O₅ + hν → NO₃ + NO₂", listOf("NO3", "NO2")))
    else -> emptyList()
}

fun isRecommendedSpectrum(spectrum: SpectrumEntity): Boolean =
    spectrum.sourceFile.contains("rec", ignoreCase = true) ||
        spectrum.authorYear.contains("IUPAC", ignoreCase = true) ||
        spectrum.authorYear.contains("JPL", ignoreCase = true)

fun buildCitation(spectrum: SpectrumEntity): String {
    val record = listOf(spectrum.authorYear, spectrum.sourceFile).filter { it.isNotBlank() }.joinToString(". ")
    val source = spectrum.webUrl.takeIf { it.isNotBlank() } ?: "Source URL unavailable"
    return if (spectrum.sourceFile.contains("NIST", ignoreCase = true)) {
        "$record. NIST Chemistry WebBook spectrum record. $source"
    } else {
        "$record. MPI-Mainz UV/VIS Spectral Atlas. Keller-Rudek et al., Earth Syst. Sci. Data 5, 365–373 (2013), doi:10.5194/essd-5-365-2013. $source"
    }
}

fun buildSpectrumSvg(spectrum: SpectrumEntity, points: List<PointEntity>): String {
    val sorted = points.sortedBy { it.wavelengthNm }
    val width = 1200.0
    val height = 720.0
    val left = 100.0
    val right = 40.0
    val top = 60.0
    val bottom = 90.0
    val minX = sorted.minOfOrNull { it.wavelengthNm } ?: 0.0
    val maxX = sorted.maxOfOrNull { it.wavelengthNm } ?: 1.0
    val maxY = sorted.maxOfOrNull { it.value }?.takeIf { it > 0.0 } ?: 1.0
    val path = sorted.joinToString(" ") { point ->
        val x = left + (point.wavelengthNm - minX) / (maxX - minX).coerceAtLeast(1e-12) * (width - left - right)
        val y = top + (1.0 - point.value / maxY) * (height - top - bottom)
        "${if (point == sorted.first()) "M" else "L"} %.2f %.2f".format(x, y)
    }
    val title = "${spectrum.formula} ${spectrum.speciesName}".replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    val citation = "${spectrum.authorYear} • ${spectrum.sourceFile} • MPI-Mainz Atlas citation: Keller-Rudek et al., ESSD 5, 365–373 (2013), doi:10.5194/essd-5-365-2013"
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return """<svg xmlns="http://www.w3.org/2000/svg" width="$width" height="$height" viewBox="0 0 $width $height">
<rect width="100%" height="100%" fill="white"/>
<text x="$left" y="32" font-family="sans-serif" font-size="24">$title</text>
<path d="$path" fill="none" stroke="#455A64" stroke-width="3"/>
<path d="M $left $top V ${height - bottom} H ${width - right}" fill="none" stroke="#536168"/>
<text x="${width / 2}" y="${height - 24}" text-anchor="middle" font-family="sans-serif" font-size="16">Wavelength (nm)</text>
<text x="$left" y="${height - 52}" font-family="sans-serif" font-size="14">${"%.1f".format(minX)} – ${"%.1f".format(maxX)} nm • Peak ${"%.3e".format(maxY)} cm² molecule⁻¹</text>
<text x="$left" y="${height - 8}" font-family="sans-serif" font-size="12">$citation</text>
</svg>"""
}

data class PeakInfo(
    val wavelengthNm: Double,
    val value: Double,
    val fwhmNm: Double? = null,
    val leftHalfWavelengthNm: Double? = null,
    val rightHalfWavelengthNm: Double? = null,
    val relativeProminence: Double = 0.0
)

fun detectPeaks(
    points: List<PointEntity>,
    minProminenceFraction: Double = 0.02,
    maxPeaks: Int = 10
): List<PeakInfo> {
    val sorted = points.sortedBy { it.wavelengthNm }
    if (sorted.size < 3) return emptyList()

    val maxY = sorted.maxOf { it.value }.coerceAtLeast(1e-30)
    val candidatePeaks = mutableListOf<PeakInfo>()

    for (i in 1 until sorted.size - 1) {
        val prev = sorted[i - 1].value
        val curr = sorted[i].value
        val next = sorted[i + 1].value

        if (curr > prev && curr >= next && curr >= maxY * minProminenceFraction) {
            val wl = sorted[i].wavelengthNm
            val halfMax = curr / 2.0

            var leftHalfWl: Double? = null
            for (j in i - 1 downTo 0) {
                if (sorted[j].value <= halfMax) {
                    val p1 = sorted[j]
                    val p2 = sorted[j + 1]
                    val frac = if (p2.value != p1.value) (halfMax - p1.value) / (p2.value - p1.value) else 0.5
                    leftHalfWl = p1.wavelengthNm + frac * (p2.wavelengthNm - p1.wavelengthNm)
                    break
                }
            }

            var rightHalfWl: Double? = null
            for (j in i + 1 until sorted.size) {
                if (sorted[j].value <= halfMax) {
                    val p1 = sorted[j - 1]
                    val p2 = sorted[j]
                    val frac = if (p2.value != p1.value) (halfMax - p1.value) / (p2.value - p1.value) else 0.5
                    rightHalfWl = p1.wavelengthNm + frac * (p2.wavelengthNm - p1.wavelengthNm)
                    break
                }
            }

            val fwhm = if (leftHalfWl != null && rightHalfWl != null) {
                (rightHalfWl - leftHalfWl).coerceAtLeast(0.0)
            } else null

            candidatePeaks.add(
                PeakInfo(
                    wavelengthNm = wl,
                    value = curr,
                    fwhmNm = fwhm,
                    leftHalfWavelengthNm = leftHalfWl,
                    rightHalfWavelengthNm = rightHalfWl,
                    relativeProminence = curr / maxY
                )
            )
        }
    }

    return candidatePeaks
        .sortedByDescending { it.value }
        .take(maxPeaks)
        .sortedBy { it.wavelengthNm }
}

data class DerivativePoint(
    val wavelengthNm: Double,
    val value: Double,
    val d1: Double,
    val d2: Double
)

fun computeDerivatives(points: List<PointEntity>): List<DerivativePoint> {
    val sorted = points.sortedBy { it.wavelengthNm }
    if (sorted.size < 5) return emptyList()

    val smoothed = sorted.indices.map { i ->
        val start = (i - 2).coerceAtLeast(0)
        val end = (i + 2).coerceAtMost(sorted.size - 1)
        val avg = sorted.subList(start, end + 1).map { it.value }.average()
        sorted[i].wavelengthNm to avg
    }

    val result = mutableListOf<DerivativePoint>()
    for (i in 1 until smoothed.size - 1) {
        val (xPrev, yPrev) = smoothed[i - 1]
        val (xCurr, yCurr) = smoothed[i]
        val (xNext, yNext) = smoothed[i + 1]

        val dxLeft = (xCurr - xPrev).coerceAtLeast(1e-6)
        val dxRight = (xNext - xCurr).coerceAtLeast(1e-6)
        val dxAvg = (xNext - xPrev) / 2.0

        val d1 = (yNext - yPrev) / (xNext - xPrev).coerceAtLeast(1e-6)
        val slopeLeft = (yCurr - yPrev) / dxLeft
        val slopeRight = (yNext - yCurr) / dxRight
        val d2 = (slopeRight - slopeLeft) / dxAvg.coerceAtLeast(1e-6)

        result.add(
            DerivativePoint(
                wavelengthNm = xCurr,
                value = yCurr,
                d1 = d1,
                d2 = d2
            )
        )
    }
    return result
}

fun interpolateTemperatureCrossSections(
    pointsLowT: List<PointEntity>,
    tLowK: Double,
    pointsHighT: List<PointEntity>,
    tHighK: Double,
    targetTK: Double
): List<PointEntity> {
    if (pointsLowT.isEmpty()) return pointsHighT
    if (pointsHighT.isEmpty()) return pointsLowT
    if (tHighK <= tLowK) return pointsLowT

    val sortedLow = pointsLowT.sortedBy { it.wavelengthNm }
    val sortedHigh = pointsHighT.sortedBy { it.wavelengthNm }

    val minWl = maxOf(sortedLow.first().wavelengthNm, sortedHigh.first().wavelengthNm)
    val maxWl = minOf(sortedLow.last().wavelengthNm, sortedHigh.last().wavelengthNm)

    fun interpolateValueAt(sorted: List<PointEntity>, wl: Double): Double {
        val index = sorted.binarySearchBy(wl) { it.wavelengthNm }
        if (index >= 0) return sorted[index].value
        val insertion = -index - 1
        if (insertion == 0) return sorted.first().value
        if (insertion >= sorted.size) return sorted.last().value
        val left = sorted[insertion - 1]
        val right = sorted[insertion]
        val frac = (wl - left.wavelengthNm) / (right.wavelengthNm - left.wavelengthNm).coerceAtLeast(1e-9)
        return left.value + frac * (right.value - left.value)
    }

    val fractionT = (targetTK - tLowK) / (tHighK - tLowK)

    val wavelengths = (sortedLow.map { it.wavelengthNm } + sortedHigh.map { it.wavelengthNm })
        .filter { it in minWl..maxWl }
        .distinct()
        .sorted()

    return wavelengths.map { wl ->
        val vLow = interpolateValueAt(sortedLow, wl)
        val vHigh = interpolateValueAt(sortedHigh, wl)
        val vTarget = (vLow + fractionT * (vHigh - vLow)).coerceAtLeast(0.0)
        PointEntity(
            spectrumId = 0L,
            wavelengthNm = wl,
            value = vTarget
        )
    }
}

