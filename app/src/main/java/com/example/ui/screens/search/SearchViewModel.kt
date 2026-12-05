package com.example.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Article
import com.example.data.model.HotKey
import com.example.data.repository.WandroidRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val activeQuery: String = "",
    val hotKeys: List<HotKey> = emptyList(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val results: List<Article> = emptyList(),
    val currentPage: Int = 0,
    val hasMore: Boolean = false,
    val hasSearched: Boolean = false,
    val errorMessage: String? = null
)

class SearchViewModel(
    private val repository: WandroidRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<String>> = repository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val collectedIds: StateFlow<Set<Int>> = repository.collectedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        loadHotKeys()
    }

    private fun loadHotKeys() {
        viewModelScope.launch {
            repository.getHotKeys()
                .onSuccess { keys ->
                    _uiState.update { it.copy(hotKeys = keys) }
                }
        }
    }

    fun updateQuery(value: String) {
        _uiState.update {
            if (value.isBlank()) {
                it.copy(
                    query = value,
                    hasSearched = false,
                    results = emptyList(),
                    errorMessage = null
                )
            } else {
                it.copy(query = value)
            }
        }
    }

    fun submitSearch(overrideQuery: String? = null) {
        val keyword = (overrideQuery ?: _uiState.value.query).trim()
        if (keyword.isEmpty()) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    query = keyword,
                    activeQuery = keyword,
                    isSearching = true,
                    hasSearched = true,
                    results = emptyList(),
                    currentPage = 0,
                    hasMore = false,
                    errorMessage = null
                )
            }
            repository.searchArticles(page = 0, keyword = keyword)
                .onSuccess { pageData ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            results = pageData.datas,
                            currentPage = 0,
                            hasMore = !pageData.over
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            errorMessage = err.localizedMessage ?: "Search failed"
                        )
                    }
                }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoadingMore || state.isSearching || !state.hasMore || state.activeQuery.isBlank()) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val nextPage = state.currentPage + 1
            repository.searchArticles(page = nextPage, keyword = state.activeQuery)
                .onSuccess { pageData ->
                    _uiState.update { current ->
                        current.copy(
                            isLoadingMore = false,
                            results = (current.results + pageData.datas).distinctBy { it.id },
                            currentPage = nextPage,
                            hasMore = !pageData.over
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
        }
    }

    fun toggleBookmark(
        article: Article,
        onRequireAuth: () -> Unit,
        onResult: (String) -> Unit
    ) {
        if (!repository.isLoggedIn()) {
            onRequireAuth()
            return
        }
        viewModelScope.launch {
            repository.toggleCollect(article)
                .onSuccess { added ->
                    onResult(if (added) "Saved to bookmarks" else "Removed from bookmarks")
                }
                .onFailure { err ->
                    onResult(err.localizedMessage ?: "Bookmark update failed")
                }
        }
    }

    class Factory(private val repository: WandroidRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SearchViewModel(repository) as T
    }
}
