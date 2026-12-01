package ch.psi.uvvis.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AtlasImporterTest {

    @Test
    fun testParseNameOzone() {
        val meta = AtlasImporter.parseName("O3_Brion (1995)_298K_195-345nm.txt")
        assertEquals("O₃", meta.formula)
        assertEquals("Ozone", meta.speciesName)
        assertEquals("10028-15-6", meta.cas)
        assertEquals(298.0, meta.temperatureK!!, 0.01)
        assertEquals("Brion (1995)", meta.authorYear)
    }

    @Test
    fun testParseNameNO2() {
        val meta = AtlasImporter.parseName("NO2_Vandaele (1998)_294K.txt")
        assertEquals("NO₂", meta.formula)
        assertEquals("Nitrogen dioxide", meta.speciesName)
        assertEquals("10102-44-0", meta.cas)
        assertEquals(294.0, meta.temperatureK!!, 0.01)
        assertEquals("Vandaele (1998)", meta.authorYear)
    }

    @Test
    fun testParseNameAcetone() {
        val meta = AtlasImporter.parseName("C3H6O_Glicker (1969)_298K.txt")
        assertEquals("C₃H₆O", meta.formula)
        assertEquals("Acetone", meta.speciesName)
        assertEquals("67-64-1", meta.cas)
        assertEquals(298.0, meta.temperatureK!!, 0.01)
        assertEquals("Glicker (1969)", meta.authorYear)
    }

    @Test
    fun testFormatSubscriptFormula() {
        assertEquals("C₃H₆O", AtlasImporter.formatSubscriptFormula("C3H6O"))
        assertEquals("C₆H₆", AtlasImporter.formatSubscriptFormula("C6H6"))
        assertEquals("C₇H₈", AtlasImporter.formatSubscriptFormula("C7H8"))
        assertEquals("HNO₃", AtlasImporter.formatSubscriptFormula("HNO3"))
        assertEquals("H₂O", AtlasImporter.formatSubscriptFormula("H2O"))
    }
}
