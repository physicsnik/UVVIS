package com.xx.uvvis.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AtlasDao {
    @Query(
        """
        SELECT * FROM spectra
        WHERE (:q = '' OR formula LIKE '%' || :q || '%' OR formula LIKE '%' || :qSub || '%' OR speciesName LIKE '%' || :q || '%' OR cas LIKE '%' || :q || '%' OR authorYear LIKE '%' || :q || '%' OR sourceFile LIKE '%' || :q || '%')
        AND (:minNm IS NULL OR wavelengthMaxNm >= :minNm)
        AND (:maxNm IS NULL OR wavelengthMinNm <= :maxNm)
        AND (:category IS NULL OR category = :category)
        AND (:domain IS NULL OR domain = :domain)
        ORDER BY
            CASE WHEN :sortBy = 'FORMULA' THEN favorite END DESC,
            CASE WHEN :sortBy = 'FORMULA' THEN formula END COLLATE NOCASE ASC,
            CASE WHEN :sortBy = 'WAVELENGTH' THEN wavelengthMinNm END ASC,
            CASE WHEN :sortBy = 'TEMP' THEN temperatureK END ASC,
            CASE WHEN :sortBy = 'DATE' THEN importedAt END DESC,
            favorite DESC, formula COLLATE NOCASE ASC
        """
    )
    fun search(q: String, qSub: String, minNm: Double?, maxNm: Double?, category: String?, domain: String? = null, sortBy: String = "FORMULA"): Flow<List<SpectrumEntity>>

    @Query("SELECT * FROM spectra WHERE id = :id")
    fun getSpectrum(id: Long): Flow<SpectrumEntity?>

    @Query("SELECT * FROM spectra WHERE id IN (:ids)")
    fun getSpectraByIds(ids: List<Long>): Flow<List<SpectrumEntity>>

    @Query("SELECT * FROM spectra")
    fun allSpectra(): Flow<List<SpectrumEntity>>

    @Query("SELECT * FROM spectra")
    suspend fun getAllSpectraOnce(): List<SpectrumEntity>

    @Query("SELECT id FROM spectra WHERE sourceFile = :sourceFile LIMIT 1")
    suspend fun getSpectrumIdBySourceFile(sourceFile: String): Long?

    @Query("SELECT * FROM points WHERE spectrumId = :id ORDER BY wavelengthNm ASC")
    fun points(id: Long): Flow<List<PointEntity>>

    @Query("SELECT * FROM points WHERE spectrumId IN (:ids) ORDER BY wavelengthNm ASC")
    fun getPointsBySpectrumIds(ids: List<Long>): Flow<List<PointEntity>>

    @Insert
    suspend fun insertSpectrum(s: SpectrumEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoints(points: List<PointEntity>)

    @Update
    suspend fun updateSpectrum(s: SpectrumEntity)

    @Query("UPDATE spectra SET favorite = NOT favorite WHERE id = :id")
    suspend fun toggleFavorite(id: Long)

    @Query("DELETE FROM spectra WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM spectra")
    suspend fun deleteAll()

    @Query("DELETE FROM spectra WHERE id NOT IN (SELECT MIN(id) FROM spectra GROUP BY sourceFile)")
    suspend fun removeDuplicates()

    @Query("SELECT COUNT(*) FROM spectra")
    fun count(): Flow<Int>
}
