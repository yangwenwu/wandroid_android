package com.example.ui.screens.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Article
import com.example.data.model.NavigationGroup
import com.example.data.model.TreeNode
import com.example.data.model.decodeHtml
import com.example.ui.components.ArticleCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingCenter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onOpenChapter: (Int, String) -> Unit,
    onOpenArticle: (Article) -> Unit,
    onRequireAuth: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val collectedIds by viewModel.collectedIds.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.nav_explore),
                    style = MaterialTheme.typography.headlineMedium
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            val tabs = listOf(
                ExploreTab.HIERARCHY to stringResource(R.string.explore_hierarchy),
                ExploreTab.NAVIGATION to stringResource(R.string.explore_navigation),
                ExploreTab.COLUMNS to stringResource(R.string.explore_columns)
            )
            tabs.forEachIndexed { index, (tab, label) ->
                SegmentedButton(
                    selected = uiState.selectedTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    modifier = Modifier.testTag("explore_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        when (uiState.selectedTab) {
            ExploreTab.HIERARCHY -> {
                HierarchyContent(
                    isLoading = uiState.isLoadingTree,
                    nodes = uiState.treeNodes,
                    error = uiState.treeError,
                    onRetry = viewModel::loadTree,
                    onOpenChapter = onOpenChapter
                )
            }
            ExploreTab.NAVIGATION -> {
                NavigationContent(
                    isLoading = uiState.isLoadingNav,
                    groups = uiState.navGroups,
                    selectedCid = uiState.selectedNavGroupCid,
                    error = uiState.navError,
                    onSelectGroup = viewModel::selectNavGroup,
                    onRetry = viewModel::loadNavigation,
                    onOpenArticle = onOpenArticle
                )
            }
            ExploreTab.COLUMNS -> {
                ColumnsContent(
                    uiState = uiState,
                    collectedIds = collectedIds,
                    onSelectChapter = viewModel::selectWxChapter,
                    onQueryChange = viewModel::updateWxSearchQuery,
                    onSearchSubmit = viewModel::searchWithinColumn,
                    onLoadMore = viewModel::loadMoreWxArticles,
                    onRetry = viewModel::loadWxChapters,
                    onOpenArticle = onOpenArticle,
                    onToggleBookmark = { article ->
                        viewModel.toggleBookmark(
                            article = article,
                            onRequireAuth = onRequireAuth,
                            onResult = onShowMessage
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HierarchyContent(
    isLoading: Boolean,
    nodes: List<TreeNode>,
    error: String?,
    onRetry: () -> Unit,
    onOpenChapter: (Int, String) -> Unit
) {
    when {
        isLoading -> LoadingCenter()
        error != null -> ErrorStateView(message = error, onRetry = onRetry)
        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hierarchy_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(items = nodes, key = { "tree_${it.id}" }) { node ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountTree,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = node.cleanName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (node.children.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    node.children.forEach { child ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    onOpenChapter(child.id, child.cleanName)
                                                }
                                                .testTag("tree_chip_${child.id}")
                                        ) {
                                            Text(
                                                text = child.cleanName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(
                                                    horizontal = 12.dp,
                                                    vertical = 8.dp
                                                )
                                            )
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NavigationContent(
    isLoading: Boolean,
    groups: List<NavigationGroup>,
    selectedCid: Int?,
    error: String?,
    onSelectGroup: (Int) -> Unit,
    onRetry: () -> Unit,
    onOpenArticle: (Article) -> Unit
) {
    when {
        isLoading -> LoadingCenter()
        error != null -> ErrorStateView(message = error, onRetry = onRetry)
        groups.isEmpty() -> EmptyStateView(
            title = "No sites available",
            subtitle = "Pull or retry to fetch developer links."
        )
        else -> {
            val activeGroup = groups.firstOrNull { it.cid == selectedCid } ?: groups.first()
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 600.dp
                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier
                                .width(200.dp)
                                .fillMaxHeight()
                                .padding(vertical = 8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(groups, key = { "nav_side_${it.cid}" }) { group ->
                                val selected = group.cid == activeGroup.cid
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { onSelectGroup(group.cid) }
                                ) {
                                    Text(
                                        text = decodeHtml(group.name),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                        NavigationLinksPane(
                            group = activeGroup,
                            onOpenArticle = onOpenArticle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(groups, key = { "nav_pill_${it.cid}" }) { group ->
                                FilterChip(
                                    selected = group.cid == activeGroup.cid,
                                    onClick = { onSelectGroup(group.cid) },
                                    label = { Text(decodeHtml(group.name)) }
                                )
                            }
                        }
                        NavigationLinksPane(
                            group = activeGroup,
                            onOpenArticle = onOpenArticle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NavigationLinksPane(
    group: NavigationGroup,
    onOpenArticle: (Article) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header_${group.cid}") {
            Text(
                text = decodeHtml(group.name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        item(key = "links_${group.cid}") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                group.articles.forEach { linkItem ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onOpenArticle(linkItem) }
                            .testTag("nav_link_${linkItem.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = linkItem.cleanTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnsContent(
    uiState: ExploreUiState,
    collectedIds: Set<Int>,
    onSelectChapter: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenArticle: (Article) -> Unit,
    onToggleBookmark: (Article) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.wxChapters.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.wxChapters, key = { "wx_${it.id}" }) { chapter ->
                    FilterChip(
                        selected = chapter.id == uiState.selectedWxChapterId,
                        onClick = { onSelectChapter(chapter.id) },
                        label = { Text(chapter.cleanName) }
                    )
                }
            }

            OutlinedTextField(
                value = uiState.wxSearchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Filter articles in column…") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = onSearchSubmit) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.cd_search)
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        when {
            uiState.isLoadingColumns && uiState.wxArticles.isEmpty() -> LoadingCenter()
            uiState.wxError != null && uiState.wxArticles.isEmpty() -> ErrorStateView(
                message = uiState.wxError,
                onRetry = onRetry
            )
            uiState.wxArticles.isEmpty() -> EmptyStateView(
                title = "No column articles",
                subtitle = "Try selecting another author or clearing the filter."
            )
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(uiState.wxArticles, key = { "wx_art_${it.id}" }) { article ->
                        ArticleCard(
                            article = article,
                            isBookmarked = article.collect || collectedIds.contains(article.id),
                            onClick = { onOpenArticle(article) },
                            onToggleBookmark = { onToggleBookmark(article) },
                            modifier = Modifier.widthIn(max = 680.dp)
                        )
                    }
                    item(key = "wx_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isLoadingMoreWx) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else if (uiState.wxHasMore) {
                                OutlinedButton(onClick = onLoadMore) {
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
