package com.xx.uvvis.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager

class DatabaseAssetGeneratorTest {

    @Test
    fun generatePrepackagedDatabaseFile() {
        val projectRoot = File(".").canonicalFile
        val assetsDir = File(projectRoot, "src/main/assets")
        val dbDir = File(assetsDir, "database")
        if (!dbDir.exists()) {
            dbDir.mkdirs()
        }

        val dbFile = File(dbDir, "uvvis-atlas.db")
        if (dbFile.exists()) {
            dbFile.delete()
        }

        val connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        connection.use { conn ->
            conn.autoCommit = false
            val stmt = conn.createStatement()

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS spectra (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    formula TEXT NOT NULL,
                    speciesName TEXT NOT NULL,
                    cas TEXT NOT NULL,
                    authorYear TEXT NOT NULL,
                    temperatureK REAL,
                    wavelengthMinNm REAL NOT NULL,
                    wavelengthMaxNm REAL NOT NULL,
                    sourceFile TEXT NOT NULL,
                    importedAt INTEGER NOT NULL,
                    favorite INTEGER NOT NULL,
                    pointCount INTEGER NOT NULL,
                    webUrl TEXT NOT NULL,
                    category TEXT NOT NULL,
                    domain TEXT NOT NULL
                );
            """.trimIndent())

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS points (
                    spectrumId INTEGER NOT NULL,
                    wavelengthNm REAL NOT NULL,
                    value REAL NOT NULL,
                    error REAL,
                    PRIMARY KEY(spectrumId, wavelengthNm),
                    FOREIGN KEY(spectrumId) REFERENCES spectra(id) ON DELETE CASCADE
                );
            """.trimIndent())

            stmt.execute("CREATE INDEX IF NOT EXISTS index_points_spectrumId ON points(spectrumId);")
            stmt.execute("CREATE INDEX IF NOT EXISTS index_spectra_sourceFile ON spectra(sourceFile);")
            stmt.execute("CREATE INDEX IF NOT EXISTS index_spectra_category ON spectra(category);")
            stmt.execute("CREATE INDEX IF NOT EXISTS index_spectra_domain ON spectra(domain);")
            stmt.execute("CREATE INDEX IF NOT EXISTS index_spectra_wavelengthMinNm_wavelengthMaxNm ON spectra(wavelengthMinNm, wavelengthMaxNm);")

            // Room Master Table for Room validation
            stmt.execute("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);")
            stmt.execute("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, 'room_hash_placeholder');")

            val atlasFolder = File(assetsDir, "atlas")

            val allFiles = mutableListOf<File>()
            if (atlasFolder.exists()) atlasFolder.listFiles()?.filter { it.extension == "txt" }?.let { allFiles.addAll(it) }

            val insertSpectrumStmt = conn.prepareStatement("""
                INSERT INTO spectra (formula, speciesName, cas, authorYear, temperatureK, wavelengthMinNm, wavelengthMaxNm, sourceFile, importedAt, favorite, pointCount, webUrl, category, domain)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
            """.trimIndent())

            val insertPointStmt = conn.prepareStatement("""
                INSERT OR REPLACE INTO points (spectrumId, wavelengthNm, value, error)
                VALUES (?, ?, ?, ?);
            """.trimIndent())

            val seenFiles = mutableSetOf<String>()
            var insertedSpectra = 0
            var insertedPoints = 0

            for (file in allFiles) {
                val name = file.name
                if (seenFiles.contains(name)) continue
                seenFiles.add(name)

                val lines = file.readLines()
                val yUnit = lines.firstOrNull { it.uppercase().startsWith("##YUNITS=") }
                    ?.substringAfter('=')
                    ?.trim()
                    .orEmpty()
                val rows = lines.mapNotNull { line ->
                    val t = line.trim()
                    if (t.isBlank() || t.startsWith("#") || t.startsWith("//") || t.startsWith("!") || t.startsWith("%") || t.startsWith("*")) {
                        null
                    } else {
                        val c = t.split(Regex("[,;\\s]+"))
                        val x = c.getOrNull(0)?.toDoubleOrNull()
                        val rawY = c.getOrNull(1)?.toDoubleOrNull()
                        val y = if (rawY != null && yUnit.lowercase().contains("logarithm epsilon")) {
                            java.lang.Math.pow(10.0, rawY) * kotlin.math.ln(10.0) / 6.02214076e23
                        } else rawY
                        val err = c.getOrNull(2)?.toDoubleOrNull()
                        if (x != null && y != null && x > 0) Triple(x, y, err) else null
                    }
                }

                if (rows.size < 2) continue

                val sorted = rows.sortedBy { it.first }
                val minNm = sorted.first().first
                val maxNm = sorted.last().first
                val meta = AtlasImporter.parseName(name)

                insertSpectrumStmt.setString(1, meta.formula)
                insertSpectrumStmt.setString(2, meta.speciesName)
                insertSpectrumStmt.setString(3, meta.cas)
                insertSpectrumStmt.setString(4, meta.authorYear)
                if (meta.temperatureK != null) insertSpectrumStmt.setDouble(5, meta.temperatureK) else insertSpectrumStmt.setNull(5, java.sql.Types.REAL)
                insertSpectrumStmt.setDouble(6, minNm)
                insertSpectrumStmt.setDouble(7, maxNm)
                insertSpectrumStmt.setString(8, name)
                insertSpectrumStmt.setLong(9, System.currentTimeMillis())
                insertSpectrumStmt.setInt(10, 0) // favorite = false
                insertSpectrumStmt.setInt(11, sorted.size)
                insertSpectrumStmt.setString(12, meta.webUrl)
                insertSpectrumStmt.setString(13, meta.category)
                insertSpectrumStmt.setString(14, meta.domain)

                insertSpectrumStmt.executeUpdate()

                val idRs = stmt.executeQuery("SELECT last_insert_rowid()")
                val spectrumId = if (idRs.next()) idRs.getLong(1) else 0L
                idRs.close()

                if (spectrumId > 0) {
                    for (pt in sorted) {
                        insertPointStmt.setLong(1, spectrumId)
                        insertPointStmt.setDouble(2, pt.first)
                        insertPointStmt.setDouble(3, pt.second)
                        val errVal = pt.third
                        if (errVal != null) insertPointStmt.setDouble(4, errVal) else insertPointStmt.setNull(4, java.sql.Types.REAL)
                        insertPointStmt.executeUpdate()
                        insertedPoints++
                    }
                    insertedSpectra++
                }
            }

            conn.commit()
            println("Prepackaged SQLite database generated: $insertedSpectra spectra, $insertedPoints data points.")
        }

        assertTrue(dbFile.exists() && dbFile.length() > 0)
    }

    @Test
    fun testCyclobutanoneVuvDataset() {
        generatePrepackagedDatabaseFile()
        val projectRoot = File(".").canonicalFile
        val dbFile = File(projectRoot, "src/main/assets/database/uvvis-atlas.db")
        val conn = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        conn.use { c ->
            val stmt = c.createStatement()
            val rs = stmt.executeQuery("SELECT wavelengthMinNm, wavelengthMaxNm, pointCount, temperatureK FROM spectra WHERE sourceFile LIKE '%UdvarhaziElSayed%' LIMIT 1")
            assertTrue("Cyclobutanone Udvarhazi spectra should exist in DB", rs.next())
            val minNm = rs.getDouble("wavelengthMinNm")
            val maxNm = rs.getDouble("wavelengthMaxNm")
            val pointCount = rs.getInt("pointCount")
            val tempK = rs.getDouble("temperatureK")
            assertTrue("Cyclobutanone min wavelength should be <= 168.0 nm, got $minNm", minNm <= 168.0)
            assertTrue("Cyclobutanone max wavelength should be >= 210.0 nm, got $maxNm", maxNm >= 210.0)
            assertTrue("Cyclobutanone temperature should be 231 K, got $tempK", kotlin.math.abs(tempK - 231.0) < 0.1)
            assertTrue("Cyclobutanone point count should be >= 20, got $pointCount", pointCount >= 20)
        }
    }
}
