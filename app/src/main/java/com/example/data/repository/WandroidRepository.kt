package com.example.data.repository

import com.example.data.local.SessionPreferences
import com.example.data.model.Article
import com.example.data.model.BannerItem
import com.example.data.model.HotKey
import com.example.data.model.NavigationGroup
import com.example.data.model.PageData
import com.example.data.model.ReadingHistoryEntry
import com.example.data.model.ThemeMode
import com.example.data.model.TreeNode
import com.example.data.model.UserProfilePayload
import com.example.data.remote.WanAndroidApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WandroidRepository(
    private val api: WanAndroidApi,
    private val preferences: SessionPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _userProfile = MutableStateFlow<UserProfilePayload?>(null)
    val userProfile: StateFlow<UserProfilePayload?> = _userProfile.asStateFlow()

    private val _collectedIds = MutableStateFlow<Set<Int>>(emptySet())
    val collectedIds: StateFlow<Set<Int>> = _collectedIds.asStateFlow()

    val themeMode: Flow<ThemeMode> = preferences.themeMode
    val searchHistory: Flow<List<String>> = preferences.searchHistory
    val readingHistory: Flow<List<ReadingHistoryEntry>> = preferences.readingHistory

    init {
        scope.launch {
            val cached = preferences.userProfile.first()
            if (cached != null) {
                _userProfile.value = cached
                _collectedIds.value = cached.userInfo.collectIds.toSet()
                refreshProfile()
            }
        }
    }

    suspend fun getBanners(): Result<List<BannerItem>> = api.getBanners()
    suspend fun getTopArticles(): Result<List<Article>> = api.getTopArticles()
    suspend fun getHomeArticles(page: Int): Result<PageData<Article>> = api.getHomeArticles(page)
    suspend fun getTree(): Result<List<TreeNode>> = api.getTree()
    suspend fun getArticlesByChapter(page: Int, cid: Int): Result<PageData<Article>> =
        api.getArticlesByChapter(page, cid)
    suspend fun getNavigation(): Result<List<NavigationGroup>> = api.getNavigation()
    suspend fun getProjectCategories(): Result<List<TreeNode>> = api.getProjectCategories()
    suspend fun getProjectsByCategory(page: Int, cid: Int): Result<PageData<Article>> =
        api.getProjectsByCategory(page, cid)
    suspend fun getWxChapters(): Result<List<TreeNode>> = api.getWxChapters()
    suspend fun getWxArticles(id: Int, page: Int, keyword: String? = null): Result<PageData<Article>> =
        api.getWxArticles(id, page, keyword)
    suspend fun getHotKeys(): Result<List<HotKey>> = api.getHotKeys()

    suspend fun searchArticles(page: Int, keyword: String): Result<PageData<Article>> {
        if (page == 0) {
            preferences.addSearchQuery(keyword)
        }
        return api.searchArticles(page, keyword)
    }

    suspend fun clearSearchHistory() = preferences.clearSearchHistory()

    suspend fun recordReading(article: Article) {
        preferences.recordReadingHistory(
            ReadingHistoryEntry(
                id = article.id,
                title = article.cleanTitle,
                author = article.displayAuthor,
                category = article.categoryLabel,
                link = article.link,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordReading(title: String, link: String, author: String = "WanAndroid", category: String = "") {
        preferences.recordReadingHistory(
            ReadingHistoryEntry(
                id = link.hashCode(),
                title = title,
                author = author,
                category = category,
                link = link,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearReadingHistory() = preferences.clearReadingHistory()

    suspend fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)

    suspend fun login(username: String, password: String): Result<UserProfilePayload> {
        val loginRes = api.login(username, password)
        if (loginRes.isFailure) {
            return Result.failure(loginRes.exceptionOrNull() ?: Exception("Login failed"))
        }
        val user = loginRes.getOrThrow()
        _collectedIds.value = user.collectIds.toSet()
        val profile = api.getUserProfile().getOrElse {
            UserProfilePayload(userInfo = user)
        }
        _userProfile.value = profile
        preferences.saveUserProfile(profile)
        return Result.success(profile)
    }

    suspend fun register(username: String, password: String, repassword: String): Result<UserProfilePayload> {
        val regRes = api.register(username, password, repassword)
        if (regRes.isFailure) {
            return Result.failure(regRes.exceptionOrNull() ?: Exception("Registration failed"))
        }
        val user = regRes.getOrThrow()
        _collectedIds.value = user.collectIds.toSet()
        val profile = api.getUserProfile().getOrElse {
            UserProfilePayload(userInfo = user)
        }
        _userProfile.value = profile
        preferences.saveUserProfile(profile)
        return Result.success(profile)
    }

    suspend fun refreshProfile(): Result<UserProfilePayload> {
        val result = api.getUserProfile()
        result.onSuccess { profile ->
            _userProfile.value = profile
            _collectedIds.value = profile.userInfo.collectIds.toSet()
            preferences.saveUserProfile(profile)
        }
        return result
    }

    suspend fun logout() {
        api.logout()
        _userProfile.value = null
        _collectedIds.value = emptySet()
        preferences.clearSession()
    }

    suspend fun getBookmarks(page: Int): Result<PageData<Article>> = api.getBookmarks(page)

    suspend fun toggleCollect(article: Article): Result<Boolean> {
        val currentlyCollected = article.collect || _collectedIds.value.contains(article.id)
        return if (currentlyCollected) {
            api.uncollectArticle(article.id).map {
                _collectedIds.value = _collectedIds.value - article.id
                false
            }
        } else {
            api.collectArticle(article.id).map {
                _collectedIds.value = _collectedIds.value + article.id
                true
            }
        }
    }

    suspend fun removeBookmark(article: Article): Result<Unit> {
        val originId = if (article.originId > 0) article.originId else -1
        return api.uncollectFromBookmark(article.id, originId).onSuccess {
            if (originId > 0) {
                _collectedIds.value = _collectedIds.value - originId
            }
        }
    }

    fun isLoggedIn(): Boolean = _userProfile.value != null
}
