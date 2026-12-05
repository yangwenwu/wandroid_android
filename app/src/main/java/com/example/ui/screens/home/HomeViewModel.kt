package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Article
import com.example.data.model.BannerItem
import com.example.data.repository.WandroidRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val banners: List<BannerItem> = emptyList(),
    val articles: List<Article> = emptyList(),
    val currentPage: Int = 0,
    val hasMore: Boolean = true,
    val errorMessage: String? = null
)

class HomeViewModel(
    private val repository: WandroidRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val collectedIds: StateFlow<Set<Int>> = repository.collectedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        loadInitial()
    }

    fun loadInitial() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            fetchFirstPage(isRefresh = false)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            fetchFirstPage(isRefresh = true)
        }
    }

    private suspend fun fetchFirstPage(isRefresh: Boolean) {
        val bannersDeferred = viewModelScope.async { repository.getBanners() }
        val topDeferred = viewModelScope.async { repository.getTopArticles() }
        val feedDeferred = viewModelScope.async { repository.getHomeArticles(0) }

        val bannersRes = bannersDeferred.await()
        val topRes = topDeferred.await()
        val feedRes = feedDeferred.await()

        val feedPage = feedRes.getOrNull()
        val topArticles = topRes.getOrDefault(emptyList())
        val banners = bannersRes.getOrDefault(_uiState.value.banners)

        if (feedPage == null && topArticles.isEmpty()) {
            val err = feedRes.exceptionOrNull()?.localizedMessage ?: "Unable to connect to WanAndroid"
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = if (it.articles.isEmpty()) err else null
                )
            }
            return
        }

        val combined = (topArticles + feedPage?.datas.orEmpty()).distinctBy { it.id }
        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                banners = banners,
                articles = combined,
                currentPage = 0,
                hasMore = !(feedPage?.over ?: true),
                errorMessage = null
            )
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoadingMore || state.isLoading || !state.hasMore) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val nextPage = state.currentPage + 1
            repository.getHomeArticles(nextPage)
                .onSuccess { pageData ->
                    _uiState.update { current ->
                        val merged = (current.articles + pageData.datas).distinctBy { it.id }
                        current.copy(
                            isLoadingMore = false,
                            articles = merged,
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
        override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(repository) as T
    }
}
