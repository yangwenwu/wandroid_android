package com.example.data.model

import androidx.core.text.HtmlCompat
import kotlinx.serialization.Serializable

@Serializable
data class ApiResponse<T>(
    val data: T? = null,
    val errorCode: Int = 0,
    val errorMsg: String = ""
)

@Serializable
data class PageData<T>(
    val curPage: Int = 0,
    val datas: List<T> = emptyList(),
    val offset: Int = 0,
    val over: Boolean = false,
    val pageCount: Int = 0,
    val size: Int = 0,
    val total: Int = 0
)

@Serializable
data class BannerItem(
    val id: Int = 0,
    val desc: String = "",
    val imagePath: String = "",
    val isVisible: Int = 1,
    val order: Int = 0,
    val title: String = "",
    val type: Int = 0,
    val url: String = ""
)

@Serializable
data class ArticleTag(
    val name: String = "",
    val url: String = ""
)

@Serializable
data class Article(
    val id: Int = 0,
    val title: String = "",
    val author: String = "",
    val shareUser: String = "",
    val niceDate: String = "",
    val niceShareDate: String = "",
    val link: String = "",
    val superChapterName: String = "",
    val chapterName: String = "",
    val chapterId: Int = 0,
    val superChapterId: Int = 0,
    val collect: Boolean = false,
    val fresh: Boolean = false,
    val envelopePic: String = "",
    val desc: String = "",
    val originId: Int = -1,
    val projectLink: String = "",
    val publishTime: Long = 0L,
    val tags: List<ArticleTag> = emptyList(),
    val isPinned: Boolean = false
) {
    val cleanTitle: String
        get() = decodeHtml(title)

    val cleanDesc: String
        get() = decodeHtml(desc)

    val displayAuthor: String
        get() = when {
            author.isNotBlank() -> author
            shareUser.isNotBlank() -> shareUser
            else -> "Community"
        }

    val displayDate: String
        get() = niceDate.ifBlank { niceShareDate }

    val categoryLabel: String
        get() = listOf(superChapterName, chapterName)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
}

@Serializable
data class TreeNode(
    val id: Int = 0,
    val name: String = "",
    val courseId: Int = 0,
    val order: Int = 0,
    val parentChapterId: Int = 0,
    val visible: Int = 1,
    val children: List<TreeNode> = emptyList()
) {
    val cleanName: String
        get() = decodeHtml(name)
}

@Serializable
data class NavigationGroup(
    val cid: Int = 0,
    val name: String = "",
    val articles: List<Article> = emptyList()
)

@Serializable
data class HotKey(
    val id: Int = 0,
    val name: String = "",
    val link: String = "",
    val order: Int = 0,
    val visible: Int = 1
)

@Serializable
data class UserInfo(
    val id: Int = 0,
    val username: String = "",
    val nickname: String = "",
    val email: String = "",
    val icon: String = "",
    val coinCount: Int = 0,
    val collectIds: List<Int> = emptyList()
) {
    val displayName: String
        get() = nickname.ifBlank { username }
}

@Serializable
data class CoinInfo(
    val coinCount: Int = 0,
    val level: Int = 0,
    val rank: String = "",
    val userId: Int = 0,
    val username: String = "",
    val nickname: String = ""
)

@Serializable
data class UserProfilePayload(
    val coinInfo: CoinInfo = CoinInfo(),
    val userInfo: UserInfo = UserInfo()
)

@Serializable
data class ReadingHistoryEntry(
    val id: Int,
    val title: String,
    val author: String,
    val category: String,
    val link: String,
    val timestampMillis: Long
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

fun decodeHtml(raw: String): String {
    if (raw.isBlank()) return ""
    return HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_LEGACY)
        .toString()
        .replace(Regex("<[^>]*>"), "")
        .trim()
}
