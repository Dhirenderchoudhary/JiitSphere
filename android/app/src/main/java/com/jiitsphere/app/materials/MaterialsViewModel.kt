package com.jiitsphere.app.materials

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiitsphere.app.core.BrowseOptions
import com.jiitsphere.app.core.JiitService
import com.jiitsphere.app.core.Load
import com.jiitsphere.app.core.Material
import com.jiitsphere.app.core.MaterialFilters
import com.jiitsphere.app.core.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MaterialsViewModel(private val service: JiitService) : ViewModel() {
    var filters by mutableStateOf(MaterialFilters())
        private set
    var options by mutableStateOf(BrowseOptions())
        private set
    var items by mutableStateOf<List<Material>>(emptyList())
        private set
    var state by mutableStateOf<Load<Unit>>(Load.Idle)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var total by mutableStateOf(0)
        private set

    private var page = 1
    private var totalPages = 1
    private var generation = 0
    private var job: Job? = null

    init { reload() }

    val canLoadMore get() = page < totalPages

    fun update(change: MaterialFilters.() -> MaterialFilters) {
        filters = filters.change()
        reload()
    }

    fun reload() {
        job?.cancel()
        job = viewModelScope.launch { load() }
    }

    suspend fun load() {
        val mine = ++generation
        page = 1
        if (items.isEmpty()) state = Load.Loading
        try {
            val result = service.materials(filters, 1)
            if (mine != generation) return
            items = result.items
            totalPages = result.totalPages
            total = result.total
            state = Load.Loaded(Unit)
            runCatching { service.browse(filters.branch, filters.year, filters.semester, filters.subject) }
                .getOrNull()?.takeIf { mine == generation }?.let { options = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mine == generation && items.isEmpty()) state = Load.Failed(e.message ?: "Something went wrong.")
        }
    }

    fun loadMore() {
        if (!canLoadMore || loadingMore) return
        loadingMore = true
        val mine = generation
        viewModelScope.launch {
            try {
                val result = service.materials(filters, page + 1)
                if (mine != generation) return@launch
                page += 1
                val known = items.map { it.id }.toSet()
                items = items + result.items.filter { it.id !in known }
                totalPages = result.totalPages
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                loadingMore = false
            }
        }
    }

    /** Changing a parent filter drops children that may no longer exist. */
    fun setBranch(v: String?) = update { copy(branch = v, subject = null) }
    fun setYear(v: Int?) = update { copy(year = v, subject = null) }
    fun setSemester(v: Int?) = update { copy(semester = v, subject = null) }
    fun clear() = update { MaterialFilters() }
}
