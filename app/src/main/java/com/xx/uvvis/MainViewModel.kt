package com.xx.uvvis

import android.app.Application
import android.net.Uri
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xx.uvvis.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import androidx.room.withTransaction
import java.util.concurrent.atomic.AtomicBoolean

enum class SortOrder { FORMULA, WAVELENGTH, TEMP, DATE }
enum class ThemeMode { AUTO, LIGHT, DARK }

data class SpectrumCollection(val name: String, val spectrumIds: List<Long>)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AtlasDatabase.build(app)
    private val dao = db.dao()
    private val importer = AtlasImporter(app, db)
    private val importOperationRunning = AtomicBoolean(false)
    private val preferences = app.getSharedPreferences("uvvis_preferences", Context.MODE_PRIVATE)

    val query = MutableStateFlow("")
    val minNm = MutableStateFlow("")
    val maxNm = MutableStateFlow("")
    val sortBy = MutableStateFlow(SortOrder.FORMULA)
    val onlyFavorites = MutableStateFlow(false)
    val themeMode = MutableStateFlow(ThemeMode.AUTO)

    val selectedId = MutableStateFlow<Long?>(null)
    val message = MutableStateFlow<String?>(null)
    val isLoading = MutableStateFlow(false)
    val areAdsEnabled = MutableStateFlow(preferences.getBoolean("areAdsEnabled", true))

    fun toggleAds() {
        val newState = !areAdsEnabled.value
        areAdsEnabled.value = newState
        preferences.edit().putBoolean("areAdsEnabled", newState).apply()
        message.value = if (newState) "Ad banner enabled" else "Ad banner disabled"
    }

    val count: StateFlow<Int> = dao.count()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val catalog: StateFlow<List<SpectrumEntity>> = dao.allSpectra()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _collections = MutableStateFlow<List<SpectrumCollection>>(loadCollections())
    val collections: StateFlow<List<SpectrumCollection>> = _collections.asStateFlow()

    val selectedCategory = MutableStateFlow<String?>(null)
    val selectedDomain = MutableStateFlow<String?>(null)

    val spectra: StateFlow<List<SpectrumEntity>> = combine(
        query,
        minNm,
        maxNm,
        selectedCategory,
        selectedDomain,
        sortBy,
        onlyFavorites
    ) { flows: Array<Any?> ->
        val q = flows[0] as String
        val min = flows[1] as String
        val max = flows[2] as String
        val cat = flows[3] as String?
        val dom = flows[4] as String?
        val sort = flows[5] as SortOrder
        val favs = flows[6] as Boolean
        FilterParams(q.trim(), min.toDoubleOrNull(), max.toDoubleOrNull(), cat, dom, sort.name, favs)
    }.flatMapLatest { params ->
        val qSub = AtlasImporter.formatSubscriptFormula(params.q)
        val qNorm = AtlasImporter.normalizeFormula(params.q)
        dao.search(
            q = qNorm,
            qSub = qSub,
            minNm = params.min,
            maxNm = params.max,
            category = params.category,
            domain = params.domain,
            sortBy = params.sort
        ).map { list ->
            if (params.onlyFavorites) list.filter { it.favorite } else list
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedSpectrum: StateFlow<SpectrumEntity?> = selectedId.flatMapLatest { id ->
        if (id == null) flowOf(null) else dao.getSpectrum(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val points: StateFlow<List<PointEntity>> = selectedId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else dao.points(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedMultiIds = MutableStateFlow<Set<Long>>(emptySet())
    val isMultiSelectMode = MutableStateFlow(false)

    fun toggleMultiSelect(id: Long) {
        val current = selectedMultiIds.value.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        selectedMultiIds.value = current
        isMultiSelectMode.value = current.isNotEmpty()
    }

    fun clearMultiSelect() {
        selectedMultiIds.value = emptySet()
        isMultiSelectMode.value = false
    }

    fun setMultiSelect(ids: List<Long>) {
        selectedMultiIds.value = ids.toSet()
        isMultiSelectMode.value = ids.isNotEmpty()
    }

    fun saveCollection(name: String, ids: List<Long>) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || ids.isEmpty()) return
        val updated = _collections.value.filterNot { it.name.equals(cleanName, ignoreCase = true) } +
            SpectrumCollection(cleanName, ids.distinct())
        _collections.value = updated
        persistCollections(updated)
    }

    fun deleteCollection(name: String) {
        val updated = _collections.value.filterNot { it.name == name }
        _collections.value = updated
        persistCollections(updated)
    }

    private fun loadCollections(): List<SpectrumCollection> = try {
        val array = org.json.JSONArray(preferences.getString("spectrumCollections", "[]"))
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val ids = item.optJSONArray("ids") ?: return@mapNotNull null
            val parsed = (0 until ids.length()).mapNotNull { ids.optLong(it).takeIf { id -> id > 0L } }
            item.optString("name").takeIf { it.isNotBlank() }?.let { SpectrumCollection(it, parsed) }
        }.filter { it.spectrumIds.isNotEmpty() }
    } catch (_: Exception) {
        emptyList()
    }

    private fun persistCollections(collections: List<SpectrumCollection>) {
        val array = org.json.JSONArray()
        collections.forEach { collection ->
            val ids = org.json.JSONArray()
            collection.spectrumIds.forEach(ids::put)
            array.put(org.json.JSONObject().put("name", collection.name).put("ids", ids))
        }
        preferences.edit().putString("spectrumCollections", array.toString()).apply()
    }

    val overlaySpectraWithPoints: StateFlow<List<SpectrumWithPoints>> = selectedMultiIds.flatMapLatest { ids ->
        if (ids.isEmpty()) flowOf(emptyList())
        else {
            combine(dao.getSpectraByIds(ids.toList()), dao.getPointsBySpectrumIds(ids.toList())) { spectraList, pointsList ->
                val pointsBySpecId = pointsList.groupBy { it.spectrumId }
                spectraList.map { spec ->
                    SpectrumWithPoints(spec, pointsBySpecId[spec.id] ?: emptyList())
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private data class FilterParams(
        val q: String,
        val min: Double?,
        val max: Double?,
        val category: String?,
        val domain: String?,
        val sort: String,
        val onlyFavorites: Boolean
    )

    init {
        themeMode.value = try {
            ThemeMode.valueOf(preferences.getString("themeMode", ThemeMode.AUTO.name) ?: ThemeMode.AUTO.name)
        } catch (_: IllegalArgumentException) {
            ThemeMode.AUTO
        }
        sortBy.value = try {
            SortOrder.valueOf(preferences.getString("sortBy", SortOrder.FORMULA.name) ?: SortOrder.FORMULA.name)
        } catch (_: IllegalArgumentException) {
            SortOrder.FORMULA
        }
        minNm.value = preferences.getString("minNm", "") ?: ""
        maxNm.value = preferences.getString("maxNm", "") ?: ""
        onlyFavorites.value = preferences.getBoolean("onlyFavorites", false)
        selectedCategory.value = preferences.getString("selectedCategory", null)
        selectedDomain.value = preferences.getString("selectedDomain", null)

        viewModelScope.launch {
            themeMode.collect { mode ->
                preferences.edit().putString("themeMode", mode.name).apply()
            }
        }
        viewModelScope.launch {
            combine(minNm, maxNm, selectedCategory, selectedDomain, sortBy, onlyFavorites) { values ->
                values
            }.collect { values ->
                preferences.edit()
                    .putString("minNm", values[0] as String)
                    .putString("maxNm", values[1] as String)
                    .putString("selectedCategory", values[2] as String?)
                    .putString("selectedDomain", values[3] as String?)
                    .putString("sortBy", (values[4] as SortOrder).name)
                    .putBoolean("onlyFavorites", values[5] as Boolean)
                    .apply()
            }
        }

        viewModelScope.launch {
            if (!preferences.getBoolean("dataMaintenanceV1Done", false)) {
                db.withTransaction {
                    dao.removeDuplicates()
                    dao.getAllSpectraOnce().forEach { spectrum ->
                        val formatted = AtlasImporter.formatSubscriptFormula(spectrum.formula)
                        if (formatted != spectrum.formula) {
                            dao.updateSpectrum(spectrum.copy(formula = formatted))
                        }
                    }
                }
                preferences.edit().putBoolean("dataMaintenanceV1Done", true).apply()
            }

            // Query Room directly. The StateFlow has an initial value of zero until observed.
            if (dao.count().first() == 0) {
                autoPopulateDatabase()
            }
        }
    }

    private suspend fun autoPopulateDatabase() {
        runImportOperation {
            val r = importer.importFullOfflineAtlas()
            if (r.files > 0) {
                message.value = "Offline UV/Vis Spectral Atlas initialized with ${r.files} spectra (${r.points} points)."
            }
        }
    }

    private suspend fun runImportOperation(operation: suspend () -> Unit) {
        if (!importOperationRunning.compareAndSet(false, true)) return
        isLoading.value = true
        try {
            operation()
        } catch (e: Exception) {
            message.value = "Import failed: ${e.message ?: "Unknown error"}"
        } finally {
            isLoading.value = false
            importOperationRunning.set(false)
        }
    }

    fun importFiles(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        runImportOperation {
            val r = importer.importUris(uris)
            message.value = "Imported ${r.files} file(s), ${r.points} total points." +
                    if (r.errors.isEmpty()) "" else "\nFailed (${r.errors.size}): ${r.errors.first()}"
        }
    }

    fun loadSampleData() = viewModelScope.launch {
        runImportOperation {
            val r = importer.importFullOfflineAtlas()
            message.value = "Loaded ${r.files} offline atlas spectra (${r.points} points)."
        }
    }

    fun quantumYieldFor(spectrumId: Long): Double? =
        preferences.getString("quantumYield:$spectrumId", null)?.toDoubleOrNull()?.takeIf { it in 0.0..1.0 }

    fun saveQuantumYield(spectrumId: Long, value: Double) {
        if (spectrumId > 0L && value.isFinite() && value in 0.0..1.0) {
            preferences.edit().putString("quantumYield:$spectrumId", value.toString()).apply()
        }
    }

    fun toggleFavorite(id: Long) = viewModelScope.launch {
        dao.toggleFavorite(id)
    }

    fun updateSpectrum(s: SpectrumEntity) = viewModelScope.launch {
        val formatted = s.copy(formula = AtlasImporter.formatSubscriptFormula(s.formula))
        dao.updateSpectrum(formatted)
    }

    fun delete(id: Long) = viewModelScope.launch {
        dao.delete(id)
        if (selectedId.value == id) {
            selectedId.value = null
        }
    }

    fun deleteAll() = viewModelScope.launch {
        dao.deleteAll()
        selectedId.value = null
        message.value = "All offline spectra cleared."
    }

    fun exportCsv(spectrum: SpectrumEntity, pointsList: List<PointEntity>): String {
        val sb = StringBuilder()
        sb.append("# Formula: ${spectrum.formula}\n")
        if (spectrum.speciesName.isNotBlank()) sb.append("# Species: ${spectrum.speciesName}\n")
        if (spectrum.cas.isNotBlank()) sb.append("# CAS: ${spectrum.cas}\n")
        if (spectrum.authorYear.isNotBlank()) sb.append("# Author: ${spectrum.authorYear}\n")
        spectrum.temperatureK?.let { sb.append("# Temperature: $it K\n") }
        sb.append("# Source: ${spectrum.sourceFile}\n")
        sb.append("# Citation: ${buildCitation(spectrum)}\n")
        sb.append("# Source URL: ${spectrum.webUrl}\n")
        sb.append("Wavelength_nm,CrossSection_cm2_molecule,Error\n")
        pointsList.forEach { p ->
            sb.append("${p.wavelengthNm},${p.value},${p.error ?: ""}\n")
        }
        return sb.toString()
    }

    fun exportJcampDx(spectrum: SpectrumEntity, pointsList: List<PointEntity>): String {
        val sb = StringBuilder()
        sb.append("##TITLE=${spectrum.formula} ${spectrum.speciesName}\n")
        sb.append("##JCAMP-DX=5.01\n")
        sb.append("##DATA TYPE=UV/VIS SPECTRUM\n")
        sb.append("##ORIGIN=IRVISUV Export\n")
        sb.append("##OWNER=IRVISUV\n")
        sb.append("##SOURCE=${spectrum.authorYear} • ${spectrum.sourceFile}\n")
        if (spectrum.webUrl.isNotBlank()) sb.append("##\$SOURCE_URL=${spectrum.webUrl}\n")
        sb.append("##XUNITS=NM\n")
        sb.append("##YUNITS=CROSS SECTION CM2/MOLECULE\n")
        sb.append("##XLABEL=Wavelength (nm)\n")
        sb.append("##YLABEL=Cross Section (cm2/molecule)\n")
        sb.append("##NPOINTS=${pointsList.size}\n")
        sb.append("##XFACTOR=1.0\n")
        sb.append("##YFACTOR=1.0\n")
        sb.append("##XYDATA=(X,Y)\n")
        pointsList.sortedBy { it.wavelengthNm }.forEach { point ->
            sb.append("${point.wavelengthNm}\t${point.value}\n")
        }
        sb.append("##END=\n")
        return sb.toString()
    }
}
