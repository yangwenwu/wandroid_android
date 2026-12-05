package com.example.ui.screens.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Article
import com.example.data.model.NavigationGroup
import com.example.data.model.TreeNode
import com.example.data.repository.WandroidRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExploreTab {
    HIERARCHY,
    NAVIGATION,
    COLUMNS
}

data class ExploreUiState(
    val selectedTab: ExploreTab = ExploreTab.HIERARCHY,
    val isLoadingTree: Boolean = true,
    val treeNodes: List<TreeNode> = emptyList(),
    val treeError: String? = null,
    val isLoadingNav: Boolean = false,
    val navGroups: List<NavigationGroup> = emptyList(),
    val selectedNavGroupCid: Int? = null,
    val navError: String? = null,
    val isLoadingColumns: Boolean = false,
    val wxChapters: List<TreeNode> = emptyList(),
    val selectedWxChapterId: Int? = null,
    val wxArticles: List<Article> = emptyList(),
    val wxPage: Int = 1,
    val wxHasMore: Boolean = true,
    val isLoadingMoreWx: Boolean = false,
    val wxSearchQuery: String = "",
    val wxError: String? = null
)

class ExploreViewModel(
    private val repository: WandroidRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val collectedIds: StateFlow<Set<Int>> = repository.collectedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        loadTree()
    }

    fun selectTab(tab: ExploreTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        when (tab) {
            ExploreTab.HIERARCHY -> if (_uiState.value.treeNodes.isEmpty()) loadTree()
            ExploreTab.NAVIGATION -> if (_uiState.value.navGroups.isEmpty()) loadNavigation()
            ExploreTab.COLUMNS -> if (_uiState.value.wxChapters.isEmpty()) loadWxChapters()
        }
    }

    fun loadTree() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTree = true, treeError = null) }
            repository.getTree()
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoadingTree = false, treeNodes = list) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingTree = false,
                            treeError = err.localizedMessage ?: "Failed to load knowledge tree"
                        )
                    }
                }
        }
    }

    fun loadNavigation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingNav = true, navError = null) }
            repository.getNavigation()
                .onSuccess { groups ->
                    val nonEmpty = groups.filter { it.articles.isNotEmpty() }
                    _uiState.update {
                        it.copy(
                            isLoadingNav = false,
                            navGroups = nonEmpty,
                            selectedNavGroupCid = it.selectedNavGroupCid ?: nonEmpty.firstOrNull()?.cid
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingNav = false,
                            navError = err.localizedMessage ?: "Failed to load site directory"
                        )
                    }
                }
        }
    }

    fun selectNavGroup(cid: Int) {
        _uiState.update { it.copy(selectedNavGroupCid = cid) }
    }

    fun loadWxChapters() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingColumns = true, wxError = null) }
            repository.getWxChapters()
                .onSuccess { chapters ->
                    val firstId = chapters.firstOrNull()?.id
                    _uiState.update {
                        it.copy(
                            wxChapters = chapters,
                            selectedWxChapterId = firstId
                        )
                    }
                    if (firstId != null) {
                        loadWxArticles(firstId, reset = true)
                    } else {
                        _uiState.update { it.copy(isLoadingColumns = false) }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingColumns = false,
                            wxError = err.localizedMessage ?: "Failed to load tech columns"
                        )
                    }
                }
        }
    }

    fun selectWxChapter(chapterId: Int) {
        if (_uiState.value.selectedWxChapterId == chapterId) return
        _uiState.update {
            it.copy(
                selectedWxChapterId = chapterId,
                wxArticles = emptyList(),
                wxPage = 1,
                wxHasMore = true
            )
        }
        loadWxArticles(chapterId, reset = true)
    }

    fun updateWxSearchQuery(query: String) {
        _uiState.update { it.copy(wxSearchQuery = query) }
    }

    fun searchWithinColumn() {
        val id = _uiState.value.selectedWxChapterId ?: return
        loadWxArticles(id, reset = true)
    }

    fun loadMoreWxArticles() {
        val state = _uiState.value
        val id = state.selectedWxChapterId ?: return
        if (state.isLoadingMoreWx || !state.wxHasMore) return
        loadWxArticles(id, reset = false)
    }

    private fun loadWxArticles(chapterId: Int, reset: Boolean) {
        viewModelScope.launch {
            val targetPage = if (reset) 1 else _uiState.value.wxPage + 1
            if (reset) {
                _uiState.update { it.copy(isLoadingColumns = true, wxError = null) }
            } else {
                _uiState.update { it.copy(isLoadingMoreWx = true) }
            }
            val query = _uiState.value.wxSearchQuery.trim().ifBlank { null }
            repository.getWxArticles(chapterId, targetPage, query)
                .onSuccess { pageData ->
                    _uiState.update { current ->
                        val items = if (reset) {
                            pageData.datas
                        } else {
                            (current.wxArticles + pageData.datas).distinctBy { it.id }
                        }
                        current.copy(
                            isLoadingColumns = false,
                            isLoadingMoreWx = false,
                            wxArticles = items,
                            wxPage = targetPage,
                            wxHasMore = !pageData.over
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingColumns = false,
                            isLoadingMoreWx = false,
                            wxError = if (it.wxArticles.isEmpty()) err.localizedMessage else null
                        )
                    }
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
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ExploreViewModel(repository) as T
    }
}
