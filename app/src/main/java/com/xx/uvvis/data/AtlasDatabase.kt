package com.xx.uvvis.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [SpectrumEntity::class, PointEntity::class], version = 7, exportSchema = false)
abstract class AtlasDatabase : RoomDatabase() {
    abstract fun dao(): AtlasDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE spectra ADD COLUMN domain TEXT NOT NULL DEFAULT 'UV_VIS'"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_spectra_sourceFile ON spectra(sourceFile)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_spectra_category ON spectra(category)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_spectra_domain ON spectra(domain)")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_spectra_wavelengthMinNm_wavelengthMaxNm ON spectra(wavelengthMinNm, wavelengthMaxNm)"
                )
            }
        }

        fun build(context: Context): AtlasDatabase =
            Room.databaseBuilder(context, AtlasDatabase::class.java, "uvvis-atlas.db")
                .createFromAsset("database/uvvis-atlas.db")
                .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}
