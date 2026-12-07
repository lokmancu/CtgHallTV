package com.ctghall.tv.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ctghall.tv.data.CategoryRepository
import com.ctghall.tv.data.DirectoryScanner
import com.ctghall.tv.data.MetadataFetcher
import com.ctghall.tv.model.Category
import com.ctghall.tv.model.MediaItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FolderLevel(
    val title: String,
    val url: String,
    val isSeries: Boolean
)

data class TvUiState(
    val categories: List<Category> = CategoryRepository.categories,
    val selectedCategory: Category = CategoryRepository.categories.first(),
    val folderStack: List<FolderLevel> = emptyList(),
    val items: List<MediaItem> = emptyList(),
    val focusedItem: MediaItem? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val playingItem: MediaItem? = null,
    val showSettings: Boolean = false,
    val tmdbApiKey: String = ""
)

class TvViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("ctghall_prefs", Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        TvUiState(tmdbApiKey = prefs.getString("tmdb_api_key", "") ?: "")
    )
    val uiState: StateFlow<TvUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private val enrichingUrls = HashSet<String>()

    init {
        selectCategory(CategoryRepository.categories.first())
    }

    fun selectCategory(category: Category) {
        val root = FolderLevel(category.name, category.url, category.isSeries)
        _uiState.value = _uiState.value.copy(
            selectedCategory = category,
            folderStack = listOf(root),
            searchQuery = "",
            showSettings = false
        )
        loadDirectory(category.url, category.isSeries)
    }

    fun openFolder(item: MediaItem) {
        val current = _uiState.value
        val nextLevel = FolderLevel(item.cleanTitle, item.url, current.selectedCategory.isSeries)
        _uiState.value = current.copy(
            folderStack = current.folderStack + nextLevel,
            searchQuery = ""
        )
        loadDirectory(item.url, current.selectedCategory.isSeries)
    }

    fun navigateUpFolder(): Boolean {
        val stack = _uiState.value.folderStack
        if (stack.size <= 1) return false
        val newStack = stack.dropLast(1)
        val top = newStack.last()
        _uiState.value = _uiState.value.copy(folderStack = newStack, searchQuery = "")
        loadDirectory(top.url, top.isSeries)
        return true
    }

    fun refreshCurrent() {
        val top = _uiState.value.folderStack.lastOrNull() ?: return
        loadDirectory(top.url, top.isSeries)
    }

    private fun loadDirectory(url: String, isSeries: Boolean) {
        loadJob?.cancel()
        enrichingUrls.clear()
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
            items = emptyList(),
            focusedItem = null
        )

        loadJob = viewModelScope.launch {
            val result = DirectoryScanner.scanDirectory(url, isSeries)
            result.onSuccess { scanned ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    items = scanned,
                    focusedItem = scanned.firstOrNull()
                )
                scanned.take(12).forEach { enrichItem(it) }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to connect to ctghall.com"
                )
            }
        }
    }

    fun onItemFocused(item: MediaItem) {
        _uiState.value = _uiState.value.copy(focusedItem = item)
        enrichItem(item)
    }

    fun enrichItem(item: MediaItem) {
        if (item.metadataLoaded || !enrichingUrls.add(item.url)) return
        val apiKey = _uiState.value.tmdbApiKey
        viewModelScope.launch {
            val enriched = MetadataFetcher.enrich(item, apiKey)
            val updatedList = _uiState.value.items.map {
                if (it.url == item.url) enriched else it
            }
            val updatedFocused = if (_uiState.value.focusedItem?.url == item.url) {
                enriched
            } else {
                _uiState.value.focusedItem
            }
            _uiState.value = _uiState.value.copy(
                items = updatedList,
                focusedItem = updatedFocused
            )
        }
    }

    fun playItem(item: MediaItem) {
        _uiState.value = _uiState.value.copy(playingItem = item)
    }

    fun stopPlayback() {
        _uiState.value = _uiState.value.copy(playingItem = null)
    }

    fun updateSearch(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun toggleSettings(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSettings = show)
    }

    fun saveTmdbApiKey(key: String) {
        val cleaned = key.trim()
        prefs.edit().putString("tmdb_api_key", cleaned).apply()
        _uiState.value = _uiState.value.copy(tmdbApiKey = cleaned, showSettings = false)
        refreshCurrent()
    }
}
