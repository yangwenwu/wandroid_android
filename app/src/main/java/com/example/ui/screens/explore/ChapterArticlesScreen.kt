package com.example.ui.screens.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Article
import com.example.data.repository.WandroidRepository
import com.example.ui.components.ArticleCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingCenter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterArticlesScreen(
    cid: Int,
    title: String,
    repository: WandroidRepository,
    onBack: () -> Unit,
    onOpenArticle: (Article) -> Unit,
    onRequireAuth: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val collectedIds by repository.collectedIds.collectAsStateWithLifecycle()

    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var articles by remember { mutableStateOf<List<Article>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun loadFirstPage() {
        scope.launch {
            isLoading = true
            errorMessage = null
            repository.getArticlesByChapter(0, cid)
                .onSuccess { data ->
                    articles = data.datas
                    page = 0
                    hasMore = !data.over
                    isLoading = false
                }
                .onFailure { err ->
                    errorMessage = err.localizedMessage ?: "Unable to load topic articles"
                    isLoading = false
                }
        }
    }

    fun loadMore() {
        if (isLoadingMore || !hasMore) return
        scope.launch {
            isLoadingMore = true
            val next = page + 1
            repository.getArticlesByChapter(next, cid)
                .onSuccess { data ->
                    articles = (articles + data.datas).distinctBy { it.id }
                    page = next
                    hasMore = !data.over
                    isLoadingMore = false
                }
                .onFailure {
                    isLoadingMore = false
                }
        }
    }

    LaunchedEffect(cid) {
        loadFirstPage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading -> LoadingCenter()
                errorMessage != null && articles.isEmpty() -> ErrorStateView(
                    message = errorMessage ?: "Failed to load",
                    onRetry = ::loadFirstPage
                )
                articles.isEmpty() -> EmptyStateView(
                    title = "No articles in this topic",
                    subtitle = "Check back later for new community posts."
                )
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(articles, key = { "chap_${it.id}" }) { article ->
                            ArticleCard(
                                article = article,
                                isBookmarked = article.collect || collectedIds.contains(article.id),
                                onClick = { onOpenArticle(article) },
                                onToggleBookmark = {
                                    if (!repository.isLoggedIn()) {
                                        onRequireAuth()
                                    } else {
                                        scope.launch {
                                            repository.toggleCollect(article)
                                                .onSuccess { added ->
                                                    onShowMessage(
                                                        if (added) "Saved to bookmarks" else "Removed from bookmarks"
                                                    )
                                                }
                                                .onFailure { err ->
                                                    onShowMessage(err.localizedMessage ?: "Action failed")
                                                }
                                        }
                                    }
                                },
                                modifier = Modifier.widthIn(max = 680.dp)
                            )
                        }
                        item(key = "chap_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                } else if (hasMore) {
                                    OutlinedButton(onClick = ::loadMore) {
                                        Text(stringResource(R.string.load_more))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
