package com.xx.uvvis

import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisToolsTest {
    private val points = listOf(
        PointEntity(1, 300.0, 1.0),
        PointEntity(1, 310.0, 3.0),
        PointEntity(1, 320.0, 1.0)
    )

    @Test
    fun photolysisUsesTrapezoidalIntegrationAndQuantumYield() {
        val result = integratePhotolysisRate(points, quantumYield = 0.5, fluxScale = 2.0) { 1.0 }
        assertEquals(40.0, result.ratePerSecond, 1e-9)
        assertEquals(2, result.contributions.size)
    }

    @Test
    fun bandAreaInterpolatesAtRequestedBounds() {
        assertEquals(25.0, integrateBandArea(points, 305.0, 315.0), 1e-9)
    }

    @Test
    fun normalizedValuesScalePeakToOne() {
        assertEquals(listOf(300.0 to 1.0 / 3.0, 310.0 to 1.0, 320.0 to 1.0 / 3.0), normalizedValues(points))
    }

    @Test
    fun knownPathwayIsAvailableForOzone() {
        assertTrue(knownPhotolysisPathways("O₃").any { it.equation.contains("O(¹D)") })
        assertEquals("O2", knownPhotolysisPathways("O3").first().productFormulas.first())
    }

    @Test
    fun svgIncludesCurveAndEscapedTitle() {
        val spectrum = SpectrumEntity(
            id = 1,
            formula = "NO₂",
            speciesName = "Nitrogen & dioxide",
            wavelengthMinNm = 300.0,
            wavelengthMaxNm = 320.0,
            sourceFile = "NO2_source.txt"
        )
        val svg = buildSpectrumSvg(spectrum, points)
        assertTrue(svg.contains("<svg"))
        assertTrue(svg.contains("Nitrogen &amp; dioxide"))
        assertTrue(svg.contains("<path d="))
    }
}
