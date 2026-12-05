package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.Article
import com.example.data.model.ThemeMode
import com.example.data.model.decodeHtml
import com.example.data.repository.WandroidRepository
import com.example.ui.navigation.ArticleReaderRoute
import com.example.ui.navigation.AuthRoute
import com.example.ui.navigation.BookmarksRoute
import com.example.ui.navigation.ChapterArticlesRoute
import com.example.ui.navigation.ExploreRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.ProjectsRoute
import com.example.ui.navigation.SearchRoute
import com.example.ui.screens.explore.ChapterArticlesScreen
import com.example.ui.screens.explore.ExploreScreen
import com.example.ui.screens.explore.ExploreViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.profile.AuthScreen
import com.example.ui.screens.profile.BookmarksScreen
import com.example.ui.screens.profile.HistoryScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.screens.profile.ProfileViewModel
import com.example.ui.screens.projects.ProjectsScreen
import com.example.ui.screens.projects.ProjectsViewModel
import com.example.ui.screens.reader.ArticleReaderScreen
import com.example.ui.screens.search.SearchScreen
import com.example.ui.screens.search.SearchViewModel
import com.example.ui.theme.WandroidTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = (application as WandroidApplication).repository

        setContent {
            val themeMode by repository.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val windowSizeClass = calculateWindowSizeClass(this)

            WandroidTheme(themeMode = themeMode) {
                WandroidRootApp(
                    repository = repository,
                    useNavRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
                )
            }
        }
    }
}

private data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun WandroidRootApp(
    repository: WandroidRepository,
    useNavRail: Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory(repository))
    val exploreViewModel: ExploreViewModel = viewModel(factory = ExploreViewModel.Factory(repository))
    val projectsViewModel: ProjectsViewModel = viewModel(factory = ProjectsViewModel.Factory(repository))
    val profileViewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory(repository))
    val searchViewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory(repository))

    val destinations = remember {
        listOf(
            TopLevelDestination(
                route = HomeRoute,
                labelRes = R.string.nav_home,
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_home"
            ),
            TopLevelDestination(
                route = ExploreRoute,
                labelRes = R.string.nav_explore,
                selectedIcon = Icons.Filled.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                testTag = "nav_explore"
            ),
            TopLevelDestination(
                route = ProjectsRoute,
                labelRes = R.string.nav_projects,
                selectedIcon = Icons.Filled.Code,
                unselectedIcon = Icons.Outlined.Code,
                testTag = "nav_projects"
            ),
            TopLevelDestination(
                route = ProfileRoute,
                labelRes = R.string.nav_profile,
                selectedIcon = Icons.Filled.Person,
                unselectedIcon = Icons.Outlined.Person,
                testTag = "nav_profile"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showTopLevelNav = destinations.any { dest ->
        currentDestination?.hierarchy?.any { it.hasRoute(dest.route::class) } == true
    }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun openArticle(article: Article) {
        if (article.link.isBlank()) return
        navController.navigate(
            ArticleReaderRoute(
                title = article.cleanTitle,
                url = article.link,
                articleId = article.id,
                author = article.displayAuthor,
                category = article.categoryLabel
            )
        )
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showTopLevelNav && !useNavRail) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    destinations.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.hasRoute(dest.route::class)
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            if (showTopLevelNav && useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    destinations.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.hasRoute(dest.route::class)
                        } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            viewModel = homeViewModel,
                            onOpenArticle = ::openArticle,
                            onOpenBanner = { banner ->
                                if (banner.url.isNotBlank()) {
                                    navController.navigate(
                                        ArticleReaderRoute(
                                            title = decodeHtml(banner.title),
                                            url = banner.url,
                                            author = "Featured",
                                            category = "Banner"
                                        )
                                    )
                                }
                            },
                            onOpenSearch = { navController.navigate(SearchRoute) },
                            onRequireAuth = {
                                showMessage("Sign in to save bookmarks")
                                navController.navigate(AuthRoute)
                            },
                            onShowMessage = ::showMessage
                        )
                    }

                    composable<ExploreRoute> {
                        ExploreScreen(
                            viewModel = exploreViewModel,
                            onOpenChapter = { cid, title ->
                                navController.navigate(ChapterArticlesRoute(cid = cid, title = title))
                            },
                            onOpenArticle = ::openArticle,
                            onRequireAuth = {
                                showMessage("Sign in to save bookmarks")
                                navController.navigate(AuthRoute)
                            },
                            onShowMessage = ::showMessage
                        )
                    }

                    composable<ProjectsRoute> {
                        ProjectsScreen(
                            viewModel = projectsViewModel,
                            onOpenArticle = ::openArticle,
                            onRequireAuth = {
                                showMessage("Sign in to save bookmarks")
                                navController.navigate(AuthRoute)
                            },
                            onShowMessage = ::showMessage
                        )
                    }

                    composable<ProfileRoute> {
                        ProfileScreen(
                            viewModel = profileViewModel,
                            onOpenAuth = { navController.navigate(AuthRoute) },
                            onOpenBookmarks = { navController.navigate(BookmarksRoute) },
                            onOpenHistory = { navController.navigate(HistoryRoute) }
                        )
                    }

                    composable<SearchRoute> {
                        SearchScreen(
                            viewModel = searchViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenArticle = ::openArticle,
                            onRequireAuth = {
                                showMessage("Sign in to save bookmarks")
                                navController.navigate(AuthRoute)
                            },
                            onShowMessage = ::showMessage
                        )
                    }

                    composable<ChapterArticlesRoute> { entry ->
                        val route = entry.toRoute<ChapterArticlesRoute>()
                        ChapterArticlesScreen(
                            cid = route.cid,
                            title = route.title,
                            repository = repository,
                            onBack = { navController.popBackStack() },
                            onOpenArticle = ::openArticle,
                            onRequireAuth = {
                                showMessage("Sign in to save bookmarks")
                                navController.navigate(AuthRoute)
                            },
                            onShowMessage = ::showMessage
                        )
                    }

                    composable<ArticleReaderRoute> { entry ->
                        val route = entry.toRoute<ArticleReaderRoute>()
                        ArticleReaderScreen(
                            title = route.title,
                            url = route.url,
                            author = route.author,
                            category = route.category,
                            repository = repository,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AuthRoute> {
                        AuthScreen(
                            viewModel = profileViewModel,
                            onBack = { navController.popBackStack() },
                            onAuthenticated = {
                                showMessage("Signed in successfully")
                                navController.popBackStack()
                            }
                        )
                    }

                    composable<BookmarksRoute> {
                        BookmarksScreen(
                            viewModel = profileViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenArticle = ::openArticle,
                            onShowMessage = ::showMessage
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            viewModel = profileViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenEntry = { item ->
                                navController.navigate(
                                    ArticleReaderRoute(
                                        title = item.title,
                                        url = item.link,
                                        articleId = item.id,
                                        author = item.author,
                                        category = item.category
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
