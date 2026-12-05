package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object ExploreRoute

@Serializable
data object ProjectsRoute

@Serializable
data object ProfileRoute

@Serializable
data object SearchRoute

@Serializable
data class ChapterArticlesRoute(
    val cid: Int,
    val title: String
)

@Serializable
data class ArticleReaderRoute(
    val title: String,
    val url: String,
    val articleId: Int = -1,
    val author: String = "",
    val category: String = ""
)

@Serializable
data object BookmarksRoute

@Serializable
data object HistoryRoute

@Serializable
data object AuthRoute
