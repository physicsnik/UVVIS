package com.xx.uvvis

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xx.uvvis.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class SortOrder { FORMULA, WAVELENGTH, TEMP, DATE }

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AtlasDatabase.build(app)
    private val dao = db.dao()
    private val importer = AtlasImporter(app, db)

    val query = MutableStateFlow("")
    val minNm = MutableStateFlow("")
    val maxNm = MutableStateFlow("")
    val sortBy = MutableStateFlow(SortOrder.FORMULA)
    val onlyFavorites = MutableStateFlow(false)

    val selectedId = MutableStateFlow<Long?>(null)
    val message = MutableStateFlow<String?>(null)
    val isLoading = MutableStateFlow(false)

    val count: StateFlow<Int> = dao.count()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val selectedCategory = MutableStateFlow<String?>(null)

    val spectra: StateFlow<List<SpectrumEntity>> = combine(query, minNm, maxNm, selectedCategory, sortBy, onlyFavorites) { flows ->
        val q = flows[0] as String
        val min = flows[1] as String
        val max = flows[2] as String
        val cat = flows[3] as String?
        val sort = flows[4] as SortOrder
        val favs = flows[5] as Boolean
        FilterParams(q.trim(), min.toDoubleOrNull(), max.toDoubleOrNull(), cat, sort.name, favs)
    }.flatMapLatest { params ->
        val qSub = AtlasImporter.formatSubscriptFormula(params.q)
        val qNorm = AtlasImporter.normalizeFormula(params.q)
        dao.search(
            q = qNorm,
            qSub = qSub,
            minNm = params.min,
            maxNm = params.max,
            category = params.category,
            domain = null,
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
        val sort: String,
        val onlyFavorites: Boolean
    )

    init {
        viewModelScope.launch {
            dao.removeDuplicates()
            val existing = dao.getAllSpectraOnce()
            existing.forEach { s ->
                val formatted = AtlasImporter.formatSubscriptFormula(s.formula)
                if (formatted != s.formula) {
                    dao.updateSpectrum(s.copy(formula = formatted))
                }
            }
            val initialCount = count.first()
            if (initialCount == 0) {
                autoPopulateDatabase()
            }
        }
    }

    private fun autoPopulateDatabase() = viewModelScope.launch {
        isLoading.value = true
        val r = importer.importFullOfflineAtlas()
        isLoading.value = false
        if (r.files > 0) {
            message.value = "Offline UV/Vis Spectral Atlas initialized with ${r.files} spectra (${r.points} points)."
        }
    }

    fun importFiles(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        isLoading.value = true
        val r = importer.importUris(uris)
        isLoading.value = false
        message.value = "Imported ${r.files} file(s), ${r.points} total points." +
                if (r.errors.isEmpty()) "" else "\nFailed (${r.errors.size}): ${r.errors.first()}"
    }

    fun loadSampleData() = viewModelScope.launch {
        isLoading.value = true
        val r = importer.importFullOfflineAtlas()
        isLoading.value = false
        message.value = "Loaded ${r.files} offline atlas spectra (${r.points} points)."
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
        if (spectrum.temperatureK != null) sb.append("# Temperature: ${spectrum.temperatureK} K\n")
        sb.append("# Source: ${spectrum.sourceFile}\n")
        sb.append("Wavelength_nm,CrossSection_cm2_molecule,Error\n")
        pointsList.forEach { p ->
            sb.append("${p.wavelengthNm},${p.value},${p.error ?: ""}\n")
        }
        return sb.toString()
    }
}
