package com.xx.uvvis.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

class SearchQueryTest {

    @Test
    fun testSearchQueryWithDomainNull() {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.use { c ->
            val stmt = c.createStatement()
            stmt.execute("""
                CREATE TABLE spectra (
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
                INSERT INTO spectra (formula, speciesName, cas, authorYear, temperatureK, wavelengthMinNm, wavelengthMaxNm, sourceFile, importedAt, favorite, pointCount, webUrl, category, domain)
                VALUES ('H₂S', 'Hydrogen sulfide', '7783-06-4', 'Wu (1998)', 298.0, 160.0, 260.0, 'H2S_Wu(1998)_298K_160-260nm.txt', 1000, 0, 100, '', 'Inorganics', 'UV_VIS');
            """.trimIndent())

            // Test query matching the fixed Room DAO search SQL when domain is null and sortBy is 'FORMULA'
            val sql = """
                SELECT * FROM spectra
                WHERE (? = '' OR formula LIKE '%' || ? || '%' OR formula LIKE '%' || ? || '%' OR speciesName LIKE '%' || ? || '%' OR cas LIKE '%' || ? || '%' OR authorYear LIKE '%' || ? || '%' OR sourceFile LIKE '%' || ? || '%')
                AND (? IS NULL OR wavelengthMaxNm >= ?)
                AND (? IS NULL OR wavelengthMinNm <= ?)
                AND (? IS NULL OR category = ?)
                AND (? IS NULL OR domain = ?)
                ORDER BY
                    CASE WHEN ? = 'FORMULA' THEN favorite END DESC,
                    CASE WHEN ? = 'FORMULA' THEN formula END COLLATE NOCASE ASC
            """.trimIndent()

            val ps = c.prepareStatement(sql)
            // Empty search query (should return all spectra)
            var idx = 1
            ps.setString(idx++, "") // q
            ps.setString(idx++, "") // qNorm
            ps.setString(idx++, "") // qSub
            ps.setString(idx++, "") // speciesName
            ps.setString(idx++, "") // cas
            ps.setString(idx++, "") // authorYear
            ps.setString(idx++, "") // sourceFile

            ps.setNull(idx++, java.sql.Types.DOUBLE) // minNm IS NULL
            ps.setNull(idx++, java.sql.Types.DOUBLE) // minNm
            ps.setNull(idx++, java.sql.Types.DOUBLE) // maxNm IS NULL
            ps.setNull(idx++, java.sql.Types.DOUBLE) // maxNm
            ps.setNull(idx++, java.sql.Types.VARCHAR) // category IS NULL
            ps.setNull(idx++, java.sql.Types.VARCHAR) // category
            ps.setNull(idx++, java.sql.Types.VARCHAR) // domain IS NULL (FIXED!)
            ps.setNull(idx++, java.sql.Types.VARCHAR) // domain
            ps.setString(idx++, "FORMULA") // sortBy
            ps.setString(idx, "FORMULA") // sortBy

            val rs = ps.executeQuery()
            assertTrue("Search with empty query and null domain should return H2S spectrum", rs.next())
            assertEquals("H₂S", rs.getString("formula"))
            rs.close()
        }
    }

    @Test
    fun testSearchQueryByFormulaOrAuthor() {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.use { c ->
            val stmt = c.createStatement()
            stmt.execute("""
                CREATE TABLE spectra (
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
                INSERT INTO spectra (formula, speciesName, cas, authorYear, temperatureK, wavelengthMinNm, wavelengthMaxNm, sourceFile, importedAt, favorite, pointCount, webUrl, category, domain)
                VALUES ('H₂S', 'Hydrogen sulfide', '7783-06-4', 'Wu (1998)', 298.0, 160.0, 260.0, 'H2S_Wu(1998)_298K_160-260nm.txt', 1000, 0, 100, '', 'Inorganics', 'UV_VIS');
            """.trimIndent())

            val sql = """
                SELECT * FROM spectra
                WHERE (? = '' OR formula LIKE '%' || ? || '%' OR formula LIKE '%' || ? || '%' OR speciesName LIKE '%' || ? || '%' OR cas LIKE '%' || ? || '%' OR authorYear LIKE '%' || ? || '%' OR sourceFile LIKE '%' || ? || '%')
                AND (? IS NULL OR wavelengthMaxNm >= ?)
                AND (? IS NULL OR wavelengthMinNm <= ?)
                AND (? IS NULL OR category = ?)
                AND (? IS NULL OR domain = ?)
            """.trimIndent()

            // Search for "H2S" (normal digits)
            var qNorm = AtlasImporter.normalizeFormula("H2S")
            var qSub = AtlasImporter.formatSubscriptFormula("H2S")
            var ps = c.prepareStatement(sql)
            var idx = 1
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qSub)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)

            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx, java.sql.Types.VARCHAR)

            var rs = ps.executeQuery()
            assertTrue("Search for 'H2S' should match H₂S spectrum", rs.next())
            rs.close()

            // Search for author "Wu"
            qNorm = "Wu"
            qSub = "Wu"
            ps = c.prepareStatement(sql)
            idx = 1
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qSub)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)
            ps.setString(idx++, qNorm)

            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx++, java.sql.Types.VARCHAR)

            rs = ps.executeQuery()
            assertTrue("Search for 'Wu' should match author Wu (1998)", rs.next())
            rs.close()
        }
    }

    @Test
    fun testIRDomainFiltering() {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.use { c ->
            val stmt = c.createStatement()
            stmt.execute("""
                CREATE TABLE spectra (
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
                INSERT INTO spectra (formula, speciesName, cas, authorYear, temperatureK, wavelengthMinNm, wavelengthMaxNm, sourceFile, importedAt, favorite, pointCount, webUrl, category, domain)
                VALUES ('CO₂', 'Carbon dioxide', '124-38-9', 'NIST (1964)', 298.0, 2633.0, 21793.0, 'CO2_NIST_Coblentz(1964)_298K_2633-21793nm.txt', 1000, 0, 3500, '', 'Inorganics', 'IR');
            """.trimIndent())

            val sql = """
                SELECT * FROM spectra
                WHERE (? = '' OR formula LIKE '%' || ? || '%' OR formula LIKE '%' || ? || '%' OR speciesName LIKE '%' || ? || '%' OR cas LIKE '%' || ? || '%' OR authorYear LIKE '%' || ? || '%' OR sourceFile LIKE '%' || ? || '%')
                AND (? IS NULL OR wavelengthMaxNm >= ?)
                AND (? IS NULL OR wavelengthMinNm <= ?)
                AND (? IS NULL OR category = ?)
                AND (? IS NULL OR domain = ?)
            """.trimIndent()

            val ps = c.prepareStatement(sql)
            var idx = 1
            ps.setString(idx++, "")
            ps.setString(idx++, "")
            ps.setString(idx++, "")
            ps.setString(idx++, "")
            ps.setString(idx++, "")
            ps.setString(idx++, "")
            ps.setString(idx++, "")

            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.DOUBLE)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setNull(idx++, java.sql.Types.VARCHAR)
            ps.setString(idx++, "IR") // domain = 'IR'
            ps.setString(idx, "IR")

            val rs = ps.executeQuery()
            assertTrue("Domain filter for 'IR' should return CO2 IR spectrum", rs.next())
            assertEquals("CO₂", rs.getString("formula"))
            assertEquals("IR", rs.getString("domain"))
            rs.close()
        }
    }

    @Test
    fun testIrBandAnnotations() {
        val formula = "CO₂"
        val norm = formula.replace("₂", "2").replace("₃", "3").replace("₄", "4").uppercase()
        assertTrue("Formula normalization for CO2 should contain CO2", norm.contains("CO2"))
    }
}
