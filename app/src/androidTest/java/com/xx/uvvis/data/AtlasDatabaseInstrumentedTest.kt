package com.xx.uvvis.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AtlasDatabaseInstrumentedTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private var database: AtlasDatabase? = null
    private val migrationDatabaseName = "atlas-migration-test.db"

    @Before
    fun cleanDatabases() {
        context.deleteDatabase(migrationDatabaseName)
    }

    @After
    fun closeAndCleanDatabases() {
        database?.close()
        context.deleteDatabase(migrationDatabaseName)
    }

    @Test
    fun bundledDatabaseOpensAndContainsSpectra() = runBlocking {
        val db = AtlasDatabase.build(context)
        database = db

        val count = db.dao().count().first()

        assertTrue("The bundled database should contain spectra", count > 0)
    }

    @Test
    fun versionFiveDatabaseMigratesToVersionSeven() {
        createVersionFiveDatabase()

        val db = Room.databaseBuilder(context, AtlasDatabase::class.java, migrationDatabaseName)
            .addMigrations(AtlasDatabase.MIGRATION_5_6, AtlasDatabase.MIGRATION_6_7)
            .build()
        database = db

        val sqlite = db.openHelper.writableDatabase
        assertTrue(sqlite.query("PRAGMA table_info(spectra)").use { cursor ->
            val nameColumn = cursor.getColumnIndex("name")
            var hasDomain = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == "domain") hasDomain = true
            }
            hasDomain
        })
        assertTrue(sqlite.query("PRAGMA user_version").use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 7
        })
    }

    private fun createVersionFiveDatabase() {
        context.openOrCreateDatabase(migrationDatabaseName, Context.MODE_PRIVATE, null).use { sqlite ->
            sqlite.execSQL(
                """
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
                    category TEXT NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE points (
                    spectrumId INTEGER NOT NULL,
                    wavelengthNm REAL NOT NULL,
                    value REAL NOT NULL,
                    error REAL,
                    PRIMARY KEY(spectrumId, wavelengthNm),
                    FOREIGN KEY(spectrumId) REFERENCES spectra(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )
            sqlite.execSQL("CREATE INDEX index_points_spectrumId ON points(spectrumId)")
            sqlite.version = 5
        }
    }
}
