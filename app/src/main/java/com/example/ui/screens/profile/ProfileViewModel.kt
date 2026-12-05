package com.example.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Article
import com.example.data.model.ReadingHistoryEntry
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfilePayload
import com.example.data.repository.WandroidRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isRegisterMode: Boolean = false,
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class BookmarksUiState(
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val items: List<Article> = emptyList(),
    val currentPage: Int = 0,
    val hasMore: Boolean = true,
    val errorMessage: String? = null
)

class ProfileViewModel(
    private val repository: WandroidRepository
) : ViewModel() {

    val userProfile: StateFlow<UserProfilePayload?> = repository.userProfile

    val themeMode: StateFlow<ThemeMode> = repository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    val readingHistory: StateFlow<List<ReadingHistoryEntry>> = repository.readingHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _bookmarksState = MutableStateFlow(BookmarksUiState())
    val bookmarksState: StateFlow<BookmarksUiState> = _bookmarksState.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun refreshProfile() {
        viewModelScope.launch {
            repository.refreshProfile()
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            _bookmarksState.value = BookmarksUiState()
        }
    }

    fun clearReadingHistory() {
        viewModelScope.launch {
            repository.clearReadingHistory()
        }
    }

    fun toggleAuthMode() {
        _authState.update {
            it.copy(isRegisterMode = !it.isRegisterMode, errorMessage = null)
        }
    }

    fun updateUsername(value: String) {
        _authState.update { it.copy(username = value, errorMessage = null) }
    }

    fun updatePassword(value: String) {
        _authState.update { it.copy(password = value, errorMessage = null) }
    }

    fun updateConfirmPassword(value: String) {
        _authState.update { it.copy(confirmPassword = value, errorMessage = null) }
    }

    fun submitAuth(onSuccess: () -> Unit) {
        val state = _authState.value
        val user = state.username.trim()
        val pass = state.password
        val confirm = state.confirmPassword

        if (user.isBlank() || pass.isBlank()) {
            _authState.update { it.copy(errorMessage = "Please enter username and password.") }
            return
        }
        if (state.isRegisterMode && pass != confirm) {
            _authState.update { it.copy(errorMessage = "Passwords do not match.") }
            return
        }

        viewModelScope.launch {
            _authState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = if (state.isRegisterMode) {
                repository.register(user, pass, confirm)
            } else {
                repository.login(user, pass)
            }
            result
                .onSuccess {
                    _authState.value = AuthUiState()
                    onSuccess()
                }
                .onFailure { err ->
                    _authState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = err.localizedMessage ?: "Authentication failed"
                        )
                    }
                }
        }
    }

    fun loadBookmarks() {
        if (!repository.isLoggedIn()) {
            _bookmarksState.value = BookmarksUiState(errorMessage = null)
            return
        }
        viewModelScope.launch {
            _bookmarksState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.getBookmarks(0)
                .onSuccess { pageData ->
                    _bookmarksState.update {
                        it.copy(
                            isLoading = false,
                            items = pageData.datas.map { art -> art.copy(collect = true) },
                            currentPage = 0,
                            hasMore = !pageData.over
                        )
                    }
                }
                .onFailure { err ->
                    _bookmarksState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to load saved articles"
                        )
                    }
                }
        }
    }

    fun loadMoreBookmarks() {
        val state = _bookmarksState.value
        if (state.isLoadingMore || state.isLoading || !state.hasMore) return
        viewModelScope.launch {
            _bookmarksState.update { it.copy(isLoadingMore = true) }
            val next = state.currentPage + 1
            repository.getBookmarks(next)
                .onSuccess { pageData ->
                    _bookmarksState.update { current ->
                        val added = pageData.datas.map { it.copy(collect = true) }
                        current.copy(
                            isLoadingMore = false,
                            items = (current.items + added).distinctBy { it.id },
                            currentPage = next,
                            hasMore = !pageData.over
                        )
                    }
                }
                .onFailure {
                    _bookmarksState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    fun removeBookmark(article: Article, onResult: (String) -> Unit) {
        viewModelScope.launch {
            repository.removeBookmark(article)
                .onSuccess {
                    _bookmarksState.update { current ->
                        current.copy(items = current.items.filterNot { it.id == article.id })
                    }
                    onResult("Removed from bookmarks")
                }
                .onFailure { err ->
                    onResult(err.localizedMessage ?: "Failed to remove bookmark")
                }
        }
    }

    class Factory(private val repository: WandroidRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ProfileViewModel(repository) as T
    }
}
