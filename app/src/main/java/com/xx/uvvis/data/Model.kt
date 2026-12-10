package com.xx.uvvis.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "spectra",
    indices = [
        Index(value = ["sourceFile"]),
        Index(value = ["category"]),
        Index(value = ["domain"]),
        Index(value = ["wavelengthMinNm", "wavelengthMaxNm"])
    ]
)
data class SpectrumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val formula: String,
    val speciesName: String = "",
    val cas: String = "",
    val authorYear: String = "",
    val temperatureK: Double? = null,
    val wavelengthMinNm: Double,
    val wavelengthMaxNm: Double,
    val sourceFile: String,
    val importedAt: Long = System.currentTimeMillis(),
    val favorite: Boolean = false,
    val pointCount: Int = 0,
    val webUrl: String = "",
    val category: String = "Inorganics",
    val domain: String = "UV_VIS"
)

@Entity(
    tableName = "points",
    primaryKeys = ["spectrumId", "wavelengthNm"],
    foreignKeys = [
        ForeignKey(
            entity = SpectrumEntity::class,
            parentColumns = ["id"],
            childColumns = ["spectrumId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["spectrumId"])]
)
data class PointEntity(
    val spectrumId: Long,
    val wavelengthNm: Double,
    val value: Double,
    val error: Double? = null
)

data class SpectrumWithPoints(
    val entity: SpectrumEntity,
    val points: List<PointEntity>
)
