package ch.psi.uvvis.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [SpectrumEntity::class, PointEntity::class], version = 5, exportSchema = false)
abstract class AtlasDatabase : RoomDatabase() {
    abstract fun dao(): AtlasDao

    companion object {
        fun build(context: Context): AtlasDatabase =
            Room.databaseBuilder(context, AtlasDatabase::class.java, "uvvis-atlas.db")
                .createFromAsset("database/uvvis-atlas.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
