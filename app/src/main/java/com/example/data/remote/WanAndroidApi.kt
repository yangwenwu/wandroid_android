package com.example.data.remote

import com.example.data.local.SessionPreferences
import com.example.data.model.ApiResponse
import com.example.data.model.Article
import com.example.data.model.BannerItem
import com.example.data.model.HotKey
import com.example.data.model.NavigationGroup
import com.example.data.model.PageData
import com.example.data.model.TreeNode
import com.example.data.model.UserInfo
import com.example.data.model.UserProfilePayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class WanAndroidApiException(
    val errorCode: Int,
    override val message: String
) : IOException(message)

class PersistentCookieJar(
    private val preferences: SessionPreferences
) : CookieJar {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

    @Volatile
    private var loaded = false

    suspend fun ensureLoaded() {
        if (loaded) return
        val saved = preferences.getCookiesJson()
        saved.forEach { (host, rawCookies) ->
            val parsed = rawCookies.mapNotNull { Cookie.parse(HttpUrl.Builder().scheme("https").host(host).build(), it) }
            if (parsed.isNotEmpty()) {
                cookieStore[host] = parsed
            }
        }
        loaded = true
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val existing = cookieStore[url.host].orEmpty().toMutableList()
        cookies.forEach { newCookie ->
            existing.removeAll { it.name == newCookie.name }
            if (newCookie.expiresAt > System.currentTimeMillis()) {
                existing.add(newCookie)
            }
        }
        cookieStore[url.host] = existing
        persistAsync()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val list = cookieStore[url.host].orEmpty().filter { it.expiresAt > now }
        if (list.size != cookieStore[url.host]?.size) {
            cookieStore[url.host] = list
        }
        return list
    }

    fun clearAll() {
        cookieStore.clear()
        scope.launch { preferences.clearSession() }
    }

    private fun persistAsync() {
        val snapshot = cookieStore.mapValues { (_, list) -> list.map { it.toString() } }
        scope.launch {
            preferences.saveCookiesMap(snapshot)
        }
    }
}

class WanAndroidApi(
    private val preferences: SessionPreferences
) {
    private val baseUrl = "https://www.wanandroid.com"

    val cookieJar = PersistentCookieJar(preferences)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private suspend fun <T> executeGet(
        path: String,
        serializer: KSerializer<T>
    ): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            cookieJar.ensureLoaded()
            val request = Request.Builder()
                .url("$baseUrl$path")
                .get()
                .build()
            executeRequest(request, serializer)
        }
    }

    private suspend fun <T> executePost(
        path: String,
        formParams: Map<String, String> = emptyMap(),
        serializer: KSerializer<T>
    ): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            cookieJar.ensureLoaded()
            val bodyBuilder = FormBody.Builder()
            formParams.forEach { (k, v) -> bodyBuilder.add(k, v) }
            val request = Request.Builder()
                .url("$baseUrl$path")
                .post(bodyBuilder.build())
                .build()
            executeRequest(request, serializer)
        }
    }

    private suspend fun executePostUnit(
        path: String,
        formParams: Map<String, String> = emptyMap()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            cookieJar.ensureLoaded()
            val bodyBuilder = FormBody.Builder()
            formParams.forEach { (k, v) -> bodyBuilder.add(k, v) }
            val request = Request.Builder()
                .url("$baseUrl$path")
                .post(bodyBuilder.build())
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: ${response.message}")
                }
                val parsed = json.decodeFromString(
                    ApiResponse.serializer(kotlinx.serialization.json.JsonElement.serializer()),
                    raw
                )
                if (parsed.errorCode != 0) {
                    throw WanAndroidApiException(
                        parsed.errorCode,
                        parsed.errorMsg.ifBlank { "Request failed (${parsed.errorCode})" }
                    )
                }
            }
        }
    }

    private fun <T> executeRequest(request: Request, serializer: KSerializer<T>): T {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val parsed = json.decodeFromString(ApiResponse.serializer(serializer), raw)
            if (parsed.errorCode != 0) {
                throw WanAndroidApiException(
                    parsed.errorCode,
                    parsed.errorMsg.ifBlank { "API error ${parsed.errorCode}" }
                )
            }
            return parsed.data ?: throw IOException("Empty response payload")
        }
    }

    suspend fun getBanners(): Result<List<BannerItem>> =
        executeGet("/banner/json", ListSerializer(BannerItem.serializer()))

    suspend fun getTopArticles(): Result<List<Article>> =
        executeGet("/article/top/json", ListSerializer(Article.serializer()))
            .map { list -> list.map { it.copy(isPinned = true) } }

    suspend fun getHomeArticles(page: Int): Result<PageData<Article>> =
        executeGet("/article/list/$page/json", PageData.serializer(Article.serializer()))

    suspend fun getTree(): Result<List<TreeNode>> =
        executeGet("/tree/json", ListSerializer(TreeNode.serializer()))

    suspend fun getArticlesByChapter(page: Int, cid: Int): Result<PageData<Article>> =
        executeGet("/article/list/$page/json?cid=$cid", PageData.serializer(Article.serializer()))

    suspend fun getNavigation(): Result<List<NavigationGroup>> =
        executeGet("/navi/json", ListSerializer(NavigationGroup.serializer()))

    suspend fun getProjectCategories(): Result<List<TreeNode>> =
        executeGet("/project/tree/json", ListSerializer(TreeNode.serializer()))

    suspend fun getProjectsByCategory(page: Int, cid: Int): Result<PageData<Article>> =
        executeGet("/project/list/$page/json?cid=$cid", PageData.serializer(Article.serializer()))

    suspend fun getWxChapters(): Result<List<TreeNode>> =
        executeGet("/wxarticle/chapters/json", ListSerializer(TreeNode.serializer()))

    suspend fun getWxArticles(id: Int, page: Int, keyword: String? = null): Result<PageData<Article>> {
        val query = if (!keyword.isNullOrBlank()) "?k=${java.net.URLEncoder.encode(keyword, "UTF-8")}" else ""
        return executeGet("/wxarticle/list/$id/$page/json$query", PageData.serializer(Article.serializer()))
    }

    suspend fun getHotKeys(): Result<List<HotKey>> =
        executeGet("/hotkey/json", ListSerializer(HotKey.serializer()))

    suspend fun searchArticles(page: Int, keyword: String): Result<PageData<Article>> =
        executePost(
            path = "/article/query/$page/json",
            formParams = mapOf("k" to keyword),
            serializer = PageData.serializer(Article.serializer())
        )

    suspend fun login(username: String, password: String): Result<UserInfo> =
        executePost(
            path = "/user/login",
            formParams = mapOf("username" to username, "password" to password),
            serializer = UserInfo.serializer()
        )

    suspend fun register(username: String, password: String, repassword: String): Result<UserInfo> =
        executePost(
            path = "/user/register",
            formParams = mapOf(
                "username" to username,
                "password" to password,
                "repassword" to repassword
            ),
            serializer = UserInfo.serializer()
        )

    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url("$baseUrl/user/logout/json").get().build()
            client.newCall(request).execute().close()
            cookieJar.clearAll()
        }
    }

    suspend fun getUserProfile(): Result<UserProfilePayload> =
        executeGet("/user/lg/userinfo/json", UserProfilePayload.serializer())

    suspend fun getBookmarks(page: Int): Result<PageData<Article>> =
        executeGet("/lg/collect/list/$page/json", PageData.serializer(Article.serializer()))

    suspend fun collectArticle(id: Int): Result<Unit> =
        executePostUnit("/lg/collect/$id/json")

    suspend fun uncollectArticle(id: Int): Result<Unit> =
        executePostUnit("/lg/uncollect_originId/$id/json")

    suspend fun uncollectFromBookmark(id: Int, originId: Int): Result<Unit> =
        executePostUnit("/lg/uncollect/$id/json", mapOf("originId" to originId.toString()))
}
