package com.example.ui.screens.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Article
import com.example.data.model.TreeNode
import com.example.data.repository.WandroidRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProjectsUiState(
    val isLoadingCategories: Boolean = true,
    val isLoadingProjects: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val categories: List<TreeNode> = emptyList(),
    val selectedCategoryId: Int? = null,
    val projects: List<Article> = emptyList(),
    val currentPage: Int = 1,
    val hasMore: Boolean = true,
    val errorMessage: String? = null
)

class ProjectsViewModel(
    private val repository: WandroidRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectsUiState())
    val uiState: StateFlow<ProjectsUiState> = _uiState.asStateFlow()

    val collectedIds: StateFlow<Set<Int>> = repository.collectedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        loadCategories()
    }

    fun loadCategories() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCategories = true, errorMessage = null) }
            repository.getProjectCategories()
                .onSuccess { categories ->
                    val firstId = categories.firstOrNull()?.id
                    _uiState.update {
                        it.copy(
                            isLoadingCategories = false,
                            categories = categories,
                            selectedCategoryId = firstId
                        )
                    }
                    if (firstId != null) {
                        fetchProjects(firstId, page = 1, isRefresh = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingCategories = false,
                            errorMessage = err.localizedMessage ?: "Failed to load project categories"
                        )
                    }
                }
        }
    }

    fun selectCategory(cid: Int) {
        if (_uiState.value.selectedCategoryId == cid) return
        _uiState.update {
            it.copy(
                selectedCategoryId = cid,
                projects = emptyList(),
                currentPage = 1,
                hasMore = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            fetchProjects(cid, page = 1, isRefresh = false)
        }
    }

    fun refresh() {
        val cid = _uiState.value.selectedCategoryId
        if (cid == null) {
            loadCategories()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            fetchProjects(cid, page = 1, isRefresh = true)
        }
    }

    fun loadMore() {
        val state = _uiState.value
        val cid = state.selectedCategoryId ?: return
        if (state.isLoadingMore || state.isLoadingProjects || !state.hasMore) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val nextPage = state.currentPage + 1
            repository.getProjectsByCategory(nextPage, cid)
                .onSuccess { pageData ->
                    _uiState.update { current ->
                        val merged = (current.projects + pageData.datas).distinctBy { it.id }
                        current.copy(
                            isLoadingMore = false,
                            projects = merged,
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

    private suspend fun fetchProjects(cid: Int, page: Int, isRefresh: Boolean) {
        if (!isRefresh) {
            _uiState.update { it.copy(isLoadingProjects = true, errorMessage = null) }
        }
        repository.getProjectsByCategory(page, cid)
            .onSuccess { pageData ->
                _uiState.update {
                    it.copy(
                        isLoadingProjects = false,
                        isRefreshing = false,
                        projects = pageData.datas,
                        currentPage = page,
                        hasMore = !pageData.over,
                        errorMessage = null
                    )
                }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingProjects = false,
                        isRefreshing = false,
                        errorMessage = if (it.projects.isEmpty()) {
                            err.localizedMessage ?: "Failed to load projects"
                        } else null
                    )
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
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ProjectsViewModel(repository) as T
    }
}
