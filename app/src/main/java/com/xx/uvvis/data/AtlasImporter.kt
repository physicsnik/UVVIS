package com.xx.uvvis.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

class AtlasImporter(private val context: Context, private val db: AtlasDatabase) {

    data class Result(val files: Int, val points: Int, val errors: List<String>)

    suspend fun importUris(uris: List<Uri>): Result {
        var files = 0
        var totalPoints = 0
        val errors = mutableListOf<String>()

        for (uri in uris) {
            val name = queryName(uri) ?: "imported_spectrum.txt"
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open input stream for $name")
                val importedCount = parseAndInsert(name, input)
                if (importedCount > 0) {
                    files++
                    totalPoints += importedCount
                }
            } catch (e: Exception) {
                errors += "$name: ${e.message}"
            }
        }
        return Result(files, totalPoints, errors)
    }

    suspend fun importFromAssets(assetPaths: List<String>): Result {
        var files = 0
        var totalPoints = 0
        val errors = mutableListOf<String>()

        for (path in assetPaths) {
            val name = path.substringAfterLast('/')
            try {
                val input = context.assets.open(path)
                val importedCount = parseAndInsert(name, input)
                if (importedCount > 0) {
                    files++
                    totalPoints += importedCount
                }
            } catch (e: Exception) {
                errors += "$name: ${e.message}"
            }
        }
        return Result(files, totalPoints, errors)
    }

    suspend fun importFullOfflineAtlas(): Result {
        val assetManager = context.assets
        val atlasFiles = try {
            assetManager.list("atlas")?.map { "atlas/$it" } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        return importFromAssets(atlasFiles)
    }

    private suspend fun parseAndInsert(name: String, inputStream: InputStream): Int {
        // Prevent duplicate file imports
        val existingId = db.dao().getSpectrumIdBySourceFile(name)
        if (existingId != null) {
            return 0
        }

        val rawLines = inputStream.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readLines()
        }

        val rows = if (name.lowercase().endsWith(".jdx") || name.lowercase().endsWith(".dx")) {
            parseJcampDx(rawLines)
        } else {
            rawLines.mapNotNull { line ->
                val t = line.trim()
                if (t.isBlank() || t.startsWith("#") || t.startsWith("//") || t.startsWith("!") || t.startsWith("%") || t.startsWith("*")) {
                    null
                } else {
                    val c = t.split(Regex("[,;\\s]+"))
                    val x = c.getOrNull(0)?.toDoubleOrNull()
                    val y = c.getOrNull(1)?.toDoubleOrNull()
                    val err = c.getOrNull(2)?.toDoubleOrNull()
                    if (x != null && y != null && x > 0) Triple(x, y, err) else null
                }
            }
        }

        require(rows.size >= 2) { "No two-column numeric spectrum found (min 2 valid data points required)" }

        val sortedRows = rows.sortedBy { it.first }
        val minNm = sortedRows.first().first
        val maxNm = sortedRows.last().first

        val meta = parseName(name)
        val entity = SpectrumEntity(
            formula = meta.formula,
            speciesName = meta.speciesName,
            cas = meta.cas,
            authorYear = meta.authorYear,
            temperatureK = meta.temperatureK,
            wavelengthMinNm = minNm,
            wavelengthMaxNm = maxNm,
            sourceFile = name,
            pointCount = sortedRows.size
        )

        db.withTransaction {
            val id = db.dao().insertSpectrum(entity)
            val pointEntities = sortedRows.map { PointEntity(id, it.first, it.second, it.third) }
            pointEntities.chunked(1000).forEach { chunk ->
                db.dao().insertPoints(chunk)
            }
        }
        return sortedRows.size
    }

    fun parseJcampDx(rows: List<String>): List<Triple<Double, Double, Double?>> {
        val lines = rows
        var xFactor = 1.0
        var yFactor = 1.0
        var xUnit = "nm"
        var yUnit = ""
        var deltaX = 1.0
        var packedXPlus = false
        val data = mutableListOf<Pair<Double, Double>>()
        var dataSection = false

        lines.forEach { rawLine ->
            val line = rawLine.trim()
            val upper = line.uppercase()
            if (upper.startsWith("##XFACTOR=")) xFactor = upper.substringAfter('=').trim().toDoubleOrNull() ?: 1.0
            if (upper.startsWith("##YFACTOR=")) yFactor = upper.substringAfter('=').trim().toDoubleOrNull() ?: 1.0
            if (upper.startsWith("##DELTAX=")) deltaX = upper.substringAfter('=').trim().toDoubleOrNull() ?: 1.0
            if (upper.startsWith("##XUNITS=")) xUnit = line.substringAfter('=').trim()
            if (upper.startsWith("##YUNITS=")) yUnit = line.substringAfter('=').trim()
            if (upper.startsWith("##XYDATA=") || upper.startsWith("##XYPOINTS=")) {
                dataSection = true
                packedXPlus = upper.contains("X++")
            }
            if (upper.startsWith("##END=")) dataSection = false
            if (dataSection && !line.startsWith("##") && line.isNotBlank()) {
                val body = line.substringBefore("$$")
                val tokens = body.trim().replace(',', ' ').split(Regex("\\s+"))
                if (tokens.size >= 2) {
                    val values = tokens.mapNotNull { it.toDoubleOrNull() }
                    if (packedXPlus) {
                        val startX = values.firstOrNull()
                        if (startX != null) {
                            values.drop(1).forEachIndexed { index, y ->
                                val x = (startX + index * deltaX) * xFactor
                                data += x to y * yFactor
                            }
                        }
                    } else if (values.size >= 2) {
                        var index = 0
                        while (index + 1 < values.size) {
                            val x = values[index] * xFactor
                            val y = values[index + 1] * yFactor
                            data += x to y
                            index += 2
                        }
                    }
                }
            }
        }

        val normalized = data.map { (x, y) ->
            val wavelengthNm = when (xUnit.lowercase()) {
                "wavenumber", "1/cm", "cm-1", "cm^-1" -> 1e7 / x
                "micrometer", "micrometers", "um", "µm" -> x * 1000.0
                "nanometer", "nanometers", "nm" -> x
                else -> x
            }
            val crossSection = when {
                yUnit.lowercase().contains("logarithm epsilon") ->
                    java.lang.Math.pow(10.0, y) * kotlin.math.ln(10.0) / 6.02214076e23
                yUnit.lowercase().contains("epsilon") || yUnit.lowercase().contains("extinction coefficient") ->
                    y * kotlin.math.ln(10.0) / 6.02214076e23
                else -> y
            }
            Triple(wavelengthNm, crossSection, null)
        }
        return normalized
    }

    private fun queryName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment
    }

    data class NameMeta(
        val formula: String,
        val speciesName: String,
        val cas: String,
        val authorYear: String,
        val temperatureK: Double?,
        val webUrl: String = "",
        val category: String = "Inorganics",
        val domain: String = "UV_VIS"
    )

    companion object {
        fun parseJcampDx(lines: List<String>): List<Triple<Double, Double, Double?>> {
            var xFactor = 1.0
            var yFactor = 1.0
            var deltaX = 1.0
            var xUnit = "nm"
            var yUnit = ""
            var xPlus = false
            var dataSection = false
            val data = mutableListOf<Pair<Double, Double>>()
            lines.forEach { rawLine ->
                val line = rawLine.trim()
                val upper = line.uppercase()
                if (upper.startsWith("##XFACTOR=")) xFactor = upper.substringAfter('=').trim().toDoubleOrNull() ?: 1.0
                if (upper.startsWith("##YFACTOR=")) yFactor = upper.substringAfter('=').trim().toDoubleOrNull() ?: 1.0
                if (upper.startsWith("##DELTAX=")) deltaX = upper.substringAfter('=').trim().toDoubleOrNull() ?: 1.0
                if (upper.startsWith("##XUNITS=")) xUnit = line.substringAfter('=').trim()
                if (upper.startsWith("##YUNITS=")) yUnit = line.substringAfter('=').trim()
                if (upper.startsWith("##XYDATA=") || upper.startsWith("##XYPOINTS=")) {
                    dataSection = true
                    xPlus = upper.contains("X++")
                }
                if (upper.startsWith("##END=")) dataSection = false
                if (dataSection && !line.startsWith("##") && line.isNotBlank()) {
                    val values = line.substringBefore("$$").replace(',', ' ').split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
                    if (values.isNotEmpty()) {
                        if (xPlus) {
                            values.drop(1).forEachIndexed { index, y ->
                                val x = (values[0] + index * deltaX) * xFactor
                                data += x to y * yFactor
                            }
                        } else {
                            var i = 0
                            while (i + 1 < values.size) {
                                data += values[i] * xFactor to values[i + 1] * yFactor
                                i += 2
                            }
                        }
                    }
                }
            }
            return data.map { (x, y) ->
                val wavelengthNm = when (xUnit.lowercase()) {
                    "wavenumber", "1/cm", "cm-1", "cm^-1" -> if (x > 0) 1e7 / x else x
                    "micrometer", "micrometers", "um", "µm" -> x * 1000.0
                    "nanometer", "nanometers", "nm" -> x
                    else -> x
                }
                val crossSection = when {
                    yUnit.lowercase().contains("logarithm epsilon") ->
                        java.lang.Math.pow(10.0, y) * kotlin.math.ln(10.0) / 6.02214076e23
                    yUnit.lowercase().contains("epsilon") || yUnit.lowercase().contains("extinction coefficient") ->
                        y * kotlin.math.ln(10.0) / 6.02214076e23
                    else -> y
                }
                Triple(wavelengthNm, crossSection, null)
            }
        }

        fun formatSubscriptFormula(rawFormula: String): String {
            val subscriptMap = mapOf(
                '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
                '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉'
            )
            val result = StringBuilder()
            for (i in rawFormula.indices) {
                val c = rawFormula[i]
                if (c.isDigit()) {
                    if (i > 0 && (rawFormula[i - 1].isLetter() || rawFormula[i - 1] == ')' || rawFormula[i - 1].isDigit() || rawFormula[i - 1] in subscriptMap.values)) {
                        result.append(subscriptMap[c] ?: c)
                    } else {
                        result.append(c)
                    }
                } else {
                    result.append(c)
                }
            }
            return result.toString()
        }

        fun normalizeFormula(formula: String): String {
            return formula
                .replace('₀', '0').replace('₁', '1').replace('₂', '2').replace('₃', '3')
                .replace('₄', '4').replace('₅', '5').replace('₆', '6').replace('₇', '7')
                .replace('₈', '8').replace('₉', '9')
        }

        fun parseName(name: String): NameMeta {
            val stem = name.substringBeforeLast('.')
            val parts = stem.split('_')

            var rawFormula = "Unknown"
            val temperatureK: Double? = Regex("(\\d+(?:\\.\\d+)?)K", RegexOption.IGNORE_CASE)
                .find(stem)?.groupValues?.get(1)?.toDoubleOrNull()

            if (parts.isNotEmpty()) {
                rawFormula = parts[0].trim().removePrefix("c-").removePrefix("cyclo-").ifBlank { "Unknown" }
            }

            val isomerPart = parts.getOrNull(1)?.takeIf {
                !it.contains("(") && !it.lowercase().endsWith("k") && !it.lowercase().endsWith("nm")
            }

            val authorPart = parts.firstOrNull { part ->
                part.contains("(") || (part.contains(Regex("\\d{4}")) && !part.lowercase().endsWith("nm") && !part.lowercase().endsWith("k"))
            } ?: parts.getOrNull(2)?.takeIf { !it.lowercase().endsWith("k") && !it.lowercase().endsWith("nm") }.orEmpty()

            val authorYear = authorPart.trim()
            val formattedFormula = formatSubscriptFormula(rawFormula)

            val lowerName = name.lowercase()
            val speciesName = when {
                lowerName.contains("cyclobutanone") || lowerName.contains("c-c4h6o") -> "Cyclobutanone"
                else -> lookupSpeciesName(rawFormula, isomerPart)
            }
            val cas = when {
                lowerName.contains("cyclobutanone") || lowerName.contains("c-c4h6o") -> "1191-95-3"
                else -> lookupCas(rawFormula, isomerPart)
            }

            val domain = if (lowerName.contains("ir") || lowerName.contains("cm-1") || lowerName.contains("cm1") || lowerName.contains("ftir") || lowerName.contains("nist")) "IR" else "UV_VIS"
            val webUrl = buildWebUrl(name)
            val category = lookupCategory(formattedFormula, speciesName, name)

            return NameMeta(
                formula = formattedFormula,
                speciesName = speciesName,
                cas = cas,
                authorYear = authorYear,
                temperatureK = temperatureK,
                webUrl = webUrl,
                category = category,
                domain = domain
            )
        }

        fun lookupCategory(formula: String, speciesName: String, name: String): String {
            val lowerName = name.lowercase()
            val normFormula = normalizeFormula(formula).uppercase()
            val lowerSpecies = speciesName.lowercase()

            return when {
                lowerName.contains("cfc") || lowerName.contains("halon") || lowerName.contains("hfc") || lowerName.contains("hcfc") ||
                        normFormula.contains("CL") || normFormula.contains("BR") || normFormula.contains("CF") || normFormula.contains("CH3I") ||
                        normFormula.contains("CH3CL") || normFormula.contains("CH3BR") -> "Halocarbons"

                lowerName.contains("fally") || lowerName.contains("xylene") || lowerName.contains("benzene") || lowerName.contains("toluene") ||
                        lowerName.contains("styrene") || lowerName.contains("naphthalene") || lowerName.contains("pyridine") || lowerName.contains("phenol") ||
                        lowerName.contains("cresol") || lowerName.contains("mesitylene") || lowerName.contains("anthracene") -> "Aromatics"

                lowerName.contains("mvk") || lowerName.contains("macr") || lowerName.contains("acetone") || lowerName.contains("aldehyde") ||
                        lowerName.contains("ketone") || lowerName.contains("glyoxal") || lowerName.contains("biacetyl") || lowerName.contains("acid") ||
                        lowerName.contains("cyclobutanone") || lowerSpecies.contains("formic") || lowerSpecies.contains("acetic") -> "Carbonyls & VOCs"

                lowerName.contains("pinene") || lowerName.contains("limonene") || lowerName.contains("isoprene") || lowerName.contains("myrcene") ||
                        lowerName.contains("camphene") || lowerName.contains("propane") || lowerName.contains("butane") || lowerName.contains("pentane") ||
                        lowerName.contains("ethane") || lowerName.contains("cyclohexane") || lowerName.contains("cyclopentane") || lowerName.contains("methane") -> "Terpenes & Hydrocarbons"

                else -> "Inorganics"
            }
        }

        fun buildWebUrl(name: String): String {
            val lower = name.lowercase()
            val encodedName = name.replace(" ", "%20").replace("(", "%28").replace(")", "%29")
            return when {
                lower.contains("udvarhazielsayed") || lower.contains("cyclobutanone") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Ketones,ketenes/c-C4H6O_UdvarhaziElSayed(1965)_231K_168-210nm.txt"
                lower.contains("cs2") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis/cross_sections/Sulfur%20compounds/Organic%20S-compounds/CS2.spc"
                lower.contains("malicet") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Ozone/O3_Malicet(1995)_295K_195-345nm.txt"
                lower.contains("bogumil") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Ozone/O3_Bogumil(2003)_230K_230-1070nm.txt"
                lower.contains("vandaele") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Nitrogen%20compounds/NO2_Vandaele(1998)_294K_250-650nm.txt"
                lower.contains("burrows") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Nitrogen%20compounds/NO2_Burrows(1998)_220K_230-790nm.txt"
                lower.contains("hermans") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Sulfur%20compounds/SO2_Hermans(2009)_298K_240-400nm.txt"
                lower.contains("wilmouth") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogen%20compounds/BrO_Wilmouth(1999)_298K_300-385nm.txt"
                lower.contains("rattigan") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogen%20compounds/CH3I_Rattigan(1997)_200-360nm.txt"
                lower.contains("wu") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Sulfur%20compounds/H2S_Wu(1998)_298K_160-260nm.txt"
                lower.contains("fally") && lower.contains("c6h6") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Aromatics/C6H6_Fally(2009)_298K_230-280nm.txt"
                lower.contains("fally") && lower.contains("c7h8") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Aromatics/C7H8_Fally(2009)_298K_230-280nm.txt"
                lower.contains("hubrichstuhl") && lower.contains("ccl4") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogen%20compounds/CCl4_HubrichStuhl(1980)_298K_170-250nm.txt"
                lower.contains("gillotaysimon") && lower.contains("ch3br") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogen%20compounds/CH3Br_GillotaySimon(1988)_298K_180-260nm.txt"
                lower.contains("gillotaysimon") && lower.contains("ch3cl") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Halogen%20compounds/CH3Cl_GillotaySimon(1988)_298K_170-220nm.txt"
                lower.contains("volkamer") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Dicarbonyls/C2H2O2_Volkamer(2005)_296K_220-500nm.txt"
                lower.contains("staffelbach") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Dicarbonyls/C3H4O2_Staffelbach(1995)_298K_220-500nm.txt"
                lower.contains("horowitz") && lower.contains("c4h6o2") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Dicarbonyls/C4H6O2_Horowitz(2000)_298K_220-470nm.txt"
                lower.contains("glicker") || lower.contains("acetone") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Ketones,ketenes/C3H6O_Glicker(1969)_298K_230-330nm.txt"
                lower.contains("meller") && lower.contains("hcho") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Aldehydes/HCHO_Meller(2000)_298K_225-400nm.txt"
                lower.contains("martinez") && lower.contains("ch3cho") ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/Organics%20(carbonyls)/Aldehydes/CH3CHO_Martinez(1992)_298K_240-360nm.txt"
                else ->
                    "https://www.uv-vis-spectral-atlas-mainz.org/uvvis_data/cross_sections/$encodedName"
            }
        }

        fun lookupSpeciesName(formula: String, isomerHint: String? = null): String {
            if (!isomerHint.isNullOrBlank()) {
                when (isomerHint.uppercase().replace(" ", "")) {
                    "MVK" -> return "Methyl vinyl ketone"
                    "MACR" -> return "Methacrolein"
                    "CROTONALDEHYDE" -> return "Crotonaldehyde (2-Butenal)"
                    "CYCLOBUTANONE" -> return "Cyclobutanone"
                    "ACETONE" -> return "Acetone"
                    "PROPANAL" -> return "Propanal (Propionaldehyde)"
                    "ALLYLALCOHOL" -> return "Allyl alcohol (2-Propen-1-ol)"
                    "BUTANAL" -> return "Butanal (Butyraldehyde)"
                    "ISOBUTANAL" -> return "Isobutanal (2-Methylpropanal)"
                    "2PENTANONE" -> return "2-Pentanone"
                    "HYDROXYACETONE" -> return "Hydroxyacetone (Acetol)"
                    "GLYCOLALDEHYDE" -> return "Glycolaldehyde"
                    "MXYLENE" -> return "m-Xylene (1,3-Dimethylbenzene)"
                    "OXYLENE" -> return "o-Xylene (1,2-Dimethylbenzene)"
                    "PXYLENE" -> return "p-Xylene (1,4-Dimethylbenzene)"
                    "ETHYLBENZENE" -> return "Ethylbenzene"
                    "NBUTANE" -> return "n-Butane"
                    "ISOBUTANE" -> return "Isobutane (2-Methylpropane)"
                    "NPENTANE" -> return "n-Pentane"
                    "CYCLOHEXANE" -> return "Cyclohexane"
                    "1BUTENE" -> return "1-Butene"
                    "13BUTADIENE" -> return "1,3-Butadiene"
                    "PROPYNE" -> return "Propyne (Methylacetylene)"
                    "STYRENE" -> return "Styrene (Ethenylbenzene)"
                    "NAPHTHALENE" -> return "Naphthalene"
                    "BPINENE" -> return "beta-Pinene"
                    "MYRCENE" -> return "Myrcene"
                    "CAMPHENE" -> return "Camphene"
                }
            }

            val norm = normalizeFormula(formula).uppercase().replace(" ", "")
            return when (norm) {
                "H2" -> "Molecular hydrogen"
                "CN" -> "Cyanogen radical"
                "C2" -> "Dicarbon (C2 Swan)"
                "O3" -> "Ozone"
                "O2" -> "Oxygen"
                "O1D" -> "Singlet Oxygen O(1D)"
                "NO" -> "Nitric oxide"
                "NO2" -> "Nitrogen dioxide"
                "NO3" -> "Nitrogen trioxide"
                "N2O" -> "Nitrous oxide"
                "N2O4" -> "Dinitrogen tetroxide"
                "N2O5" -> "Dinitrogen pentoxide"
                "SO2" -> "Sulfur dioxide"
                "SO3" -> "Sulfur trioxide"
                "CO" -> "Carbon monoxide"
                "CO2" -> "Carbon dioxide"
                "HO2" -> "Hydroperoxyl radical"
                "OH" -> "Hydroxyl radical"
                "HNO3" -> "Nitric acid"
                "HONO" -> "Nitrous acid"
                "HO2NO2" -> "Peroxynitric acid"
                "H2S" -> "Hydrogen sulfide"
                "OCS" -> "Carbonyl sulfide"
                "CS2" -> "Carbon disulfide"
                "DMS", "C2H6S" -> "Dimethyl sulfide"
                "CLO" -> "Chlorine monoxide"
                "BRO" -> "Bromine monoxide"
                "IO" -> "Iodine monoxide"
                "HOCL" -> "Hypochlorous acid"
                "HOBR" -> "Hypobromous acid"
                "CLNO2" -> "Nitryl chloride"
                "CLNO3" -> "Chlorine nitrate"
                "BRNO3" -> "Bromine nitrate"
                "CH3CL" -> "Chloromethane"
                "CH3BR" -> "Bromomethane"
                "CH3I" -> "Iodomethane"
                "CF3I" -> "Trifluoroiodomethane"
                "CH2BR2" -> "Dibromomethane"
                "CHBR3" -> "Bromoform (Tribromomethane)"
                "CH2I2" -> "Diiodomethane"
                "CH2CL2" -> "Dichloromethane"
                "CHCL3" -> "Chloroform"
                "CCL4" -> "Carbon tetrachloride"
                "CF2CL2" -> "CFC-12 (Dichlorodifluoromethane)"
                "CFCL3" -> "CFC-11 (Trichlorofluoromethane)"
                "CF3BR" -> "Halon 1301 (Bromotrifluoromethane)"
                "CF4" -> "Carbon tetrafluoride (CFC-14)"
                "CH4" -> "Methane"
                "C2H6" -> "Ethane"
                "C3H8" -> "Propane"
                "C4H10" -> "n-Butane"
                "C5H12" -> "Pentane"
                "C2H4" -> "Ethene (Ethylene)"
                "C3H6" -> "Propene (Propylene)"
                "C4H8" -> "1-Butene"
                "C2H2" -> "Ethyne (Acetylene)"
                "C5H8" -> "Isoprene"
                "C10H16" -> "alpha-Pinene / Limonene"
                "C6H6" -> "Benzene"
                "C7H8" -> "Toluene"
                "C8H10" -> "m-Xylene / o-Xylene / p-Xylene / Ethylbenzene"
                "C9H12" -> "1,3,5-Trimethylbenzene"
                "C6H5OH" -> "Phenol"
                "C6H5NO2" -> "Nitrobenzene"
                "C10H8" -> "Naphthalene"
                "HCHO", "CH2O" -> "Formaldehyde"
                "CH3CHO" -> "Acetaldehyde"
                "C2H5CHO" -> "Propanal (Propionaldehyde)"
                "C3H7CHO" -> "Butanal (Butyraldehyde)"
                "C4H9CHO" -> "Pentanal (Valeraldehyde)"
                "CH2CHCHO" -> "Acrolein (Propenal)"
                "MACR", "CH2C(CH3)CHO" -> "Methacrolein"
                "C3H6O", "CH3COCH3" -> "Acetone"
                "C4H8O", "MEK" -> "Methyl ethyl ketone"
                "C4H6O", "MVK" -> "Methyl vinyl ketone"
                "C5H10O" -> "3-Pentanone"
                "GLYOXAL", "C2H2O2" -> "Glyoxal"
                "C3H4O2" -> "Methylglyoxal"
                "C4H6O2" -> "Biacetyl"
                "HCOOH" -> "Formic acid"
                "CH3COOH" -> "Acetic acid"
                "C2H5COOH" -> "Propionic acid"
                "HCOOCH3" -> "Methyl formate"
                "CH3COOCH3" -> "Methyl acetate"
                "PAN", "C2H3NO5" -> "Peroxyacetyl nitrate"
                "PPN", "C3H5NO5" -> "Peroxypropionyl nitrate"
                "CH3ONO2" -> "Methyl nitrate"
                "C2H5ONO2" -> "Ethyl nitrate"
                "H2O2" -> "Hydrogen peroxide"
                "CH3OOH" -> "Methyl hydroperoxide"
                "NH3" -> "Ammonia"
                "H2O" -> "Water"
                "CH3OH" -> "Methanol"
                "C2H5OH" -> "Ethanol"
                "CH3OCH3" -> "Dimethyl ether"
                "C2H5OC2H5" -> "Diethyl ether"
                "THF", "C4H8O_THF" -> "Tetrahydrofuran"
                "C4H4O" -> "Furan"
                else -> ""
            }
        }

        fun lookupCas(formula: String, isomerHint: String? = null): String {
            if (!isomerHint.isNullOrBlank()) {
                when (isomerHint.uppercase().replace(" ", "")) {
                    "MVK" -> return "78-94-4"
                    "MACR" -> return "78-85-3"
                    "CROTONALDEHYDE" -> return "4170-30-3"
                    "CYCLOBUTANONE" -> return "1191-95-3"
                    "ACETONE" -> return "67-64-1"
                    "PROPANAL" -> return "123-38-6"
                    "ALLYLALCOHOL" -> return "107-18-6"
                    "BUTANAL" -> return "123-72-8"
                    "ISOBUTANAL" -> return "78-84-2"
                    "2PENTANONE" -> return "107-87-9"
                    "HYDROXYACETONE" -> return "116-09-6"
                    "GLYCOLALDEHYDE" -> return "141-46-8"
                    "MXYLENE" -> return "108-38-3"
                    "OXYLENE" -> return "95-47-6"
                    "PXYLENE" -> return "106-42-3"
                    "ETHYLBENZENE" -> return "100-41-4"
                    "NBUTANE" -> return "106-97-8"
                    "ISOBUTANE" -> return "75-28-5"
                    "NPENTANE" -> return "109-66-0"
                    "CYCLOHEXANE" -> return "110-82-7"
                    "1BUTENE" -> return "106-98-9"
                    "13BUTADIENE" -> return "106-99-0"
                    "PROPYNE" -> return "74-99-7"
                    "STYRENE" -> return "100-42-5"
                    "NAPHTHALENE" -> return "91-20-3"
                    "BPINENE" -> return "127-91-3"
                    "MYRCENE" -> return "123-35-3"
                    "CAMPHENE" -> return "79-92-5"
                }
            }

            val norm = normalizeFormula(formula).uppercase().replace(" ", "")
            return when (norm) {
                "H2" -> "1333-74-0"
                "CN" -> "20295-55-2"
                "C2" -> "12070-13-2"
                "O3" -> "10028-15-6"
                "O2" -> "7782-44-7"
                "NO" -> "10102-43-9"
                "NO2" -> "10102-44-0"
                "NO3" -> "11069-69-1"
                "N2O" -> "10024-97-2"
                "N2O4" -> "10544-72-6"
                "N2O5" -> "10102-03-1"
                "SO2" -> "7446-09-5"
                "SO3" -> "7446-11-9"
                "CO" -> "630-08-0"
                "CO2" -> "124-38-9"
                "HO2" -> "3170-83-0"
                "OH" -> "3352-57-6"
                "HNO3" -> "7697-37-2"
                "HONO" -> "7782-77-6"
                "HO2NO2" -> "26404-66-0"
                "H2S" -> "7783-06-4"
                "OCS" -> "463-58-1"
                "CS2" -> "75-15-0"
                "DMS", "C2H6S" -> "75-18-3"
                "CLO" -> "14989-30-1"
                "BRO" -> "15656-19-6"
                "IO" -> "14332-30-0"
                "HOCL" -> "7790-92-3"
                "HOBR" -> "13765-74-7"
                "CLNO2" -> "13444-90-1"
                "CLNO3" -> "14545-72-3"
                "BRNO3" -> "20816-37-7"
                "CH3CL" -> "74-87-3"
                "CH3BR" -> "74-83-9"
                "CH3I" -> "74-88-4"
                "CF3I" -> "2314-97-8"
                "CH2BR2" -> "74-95-3"
                "CHBR3" -> "75-25-2"
                "CH2I2" -> "75-11-6"
                "CH2CL2" -> "75-09-2"
                "CHCL3" -> "67-66-3"
                "CCL4" -> "56-23-5"
                "CF2CL2" -> "75-71-8"
                "CFCL3" -> "75-69-4"
                "CF3BR" -> "75-63-8"
                "CF4" -> "75-73-0"
                "CH4" -> "74-82-8"
                "C2H6" -> "74-84-0"
                "C3H8" -> "74-98-6"
                "C4H10" -> "106-97-8"
                "C5H12" -> "109-66-0"
                "C2H4" -> "74-85-1"
                "C3H6" -> "115-07-1"
                "C4H8" -> "106-98-9"
                "C2H2" -> "74-86-2"
                "C5H8" -> "78-79-5"
                "C10H16" -> "80-56-8"
                "C6H6" -> "71-43-2"
                "C7H8" -> "108-88-3"
                "C8H10" -> "108-38-3"
                "C9H12" -> "108-67-8"
                "C6H5OH" -> "108-95-2"
                "C6H5NO2" -> "98-95-3"
                "C10H8" -> "91-20-3"
                "HCHO", "CH2O" -> "50-00-0"
                "CH3CHO" -> "75-07-0"
                "C2H5CHO" -> "123-38-6"
                "C3H7CHO" -> "123-72-8"
                "C4H9CHO" -> "110-62-3"
                "CH2CHCHO" -> "107-02-8"
                "MACR", "CH2C(CH3)CHO" -> "78-85-3"
                "C3H6O", "CH3COCH3" -> "67-64-1"
                "C4H8O", "MEK" -> "78-93-3"
                "C4H6O", "MVK" -> "78-94-4"
                "C5H10O" -> "96-22-0"
                "GLYOXAL", "C2H2O2" -> "107-22-2"
                "C3H4O2" -> "78-98-8"
                "C4H6O2" -> "431-03-8"
                "HCOOH" -> "64-18-6"
                "CH3COOH" -> "64-19-7"
                "C2H5COOH" -> "79-09-4"
                "HCOOCH3" -> "107-31-3"
                "CH3COOCH3" -> "79-20-9"
                "PAN", "C2H3NO5" -> "2278-22-0"
                "PPN", "C3H5NO5" -> "27082-31-1"
                "CH3ONO2" -> "1450-14-2"
                "C2H5ONO2" -> "625-58-1"
                "H2O2" -> "7722-84-1"
                "CH3OOH" -> "3031-73-0"
                "NH3" -> "7664-41-7"
                "H2O" -> "7732-18-5"
                "CH3OH" -> "67-56-1"
                "C2H5OH" -> "64-17-5"
                "CH3OCH3" -> "115-10-6"
                "C2H5OC2H5" -> "60-29-7"
                "THF", "C4H8O_THF" -> "109-99-9"
                "C4H4O" -> "110-00-9"
                else -> ""
            }
        }
    }
}
