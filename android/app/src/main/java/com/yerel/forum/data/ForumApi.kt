package com.yerel.forum.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Uygulamanın veri kaynağı: gerçek sunucu (ForumApi) ya da sahte demo (DemoBackend). */
interface ForumBackend {
    suspend fun info(): ServerInfo
    suspend fun categories(): List<Category>
    suspend fun threads(categoryId: Int?): List<ThreadSummary>
    suspend fun thread(id: Int): ThreadDetail
    suspend fun createThread(title: String, body: String, author: String, categoryId: Int): ThreadSummary
    suspend fun reply(threadId: Int, body: String, author: String): Post
}

/** Sunucuyla konuşan sınıf. baseUrl ayarlardan gelir, ör. http://192.168.1.20:3000 */
class ForumApi(private val baseUrl: String) : ForumBackend {

    override suspend fun info() = JSONObject(request("/api/info")).toInfo()

    override suspend fun categories() = JSONArray(request("/api/categories")).mapObjects { it.toCategory() }

    override suspend fun threads(categoryId: Int?): List<ThreadSummary> {
        val q = if (categoryId != null) "?category=$categoryId" else ""
        return JSONArray(request("/api/threads$q")).mapObjects { it.toThread() }
    }

    override suspend fun thread(id: Int): ThreadDetail {
        val o = JSONObject(request("/api/threads/$id"))
        return ThreadDetail(
            thread = o.getJSONObject("thread").toThread(),
            posts = o.getJSONArray("posts").mapObjects { it.toPost() },
        )
    }

    override suspend fun createThread(title: String, body: String, author: String, categoryId: Int): ThreadSummary {
        val payload = JSONObject()
            .put("title", title).put("body", body)
            .put("author", author).put("categoryId", categoryId)
        return JSONObject(request("/api/threads", "POST", payload)).toThread()
    }

    override suspend fun reply(threadId: Int, body: String, author: String): Post {
        val payload = JSONObject().put("body", body).put("author", author)
        return JSONObject(request("/api/threads/$threadId/posts", "POST", payload)).toPost()
    }

    private suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            val conn = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 5_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                    throw IOException(msg?.takeIf { it.isNotBlank() } ?: "Sunucu hatası ($code)")
                }
                text
            } finally {
                conn.disconnect()
            }
        }
}
