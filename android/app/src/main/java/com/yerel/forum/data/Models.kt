package com.yerel.forum.data

import org.json.JSONArray
import org.json.JSONObject

data class ServerInfo(val name: String, val threadCount: Int)

data class Category(val id: Int, val name: String, val emoji: String, val color: Long)

data class ThreadSummary(
    val id: Int,
    val categoryId: Int,
    val title: String,
    val author: String,
    val createdAt: Long,
    val replyCount: Int,
    val lastActivity: Long,
    val preview: String,
)

data class Post(val id: Int, val author: String, val body: String, val createdAt: Long)

data class ThreadDetail(val thread: ThreadSummary, val posts: List<Post>)

// ---- JSON çeviricileri (ek kütüphane yok, Android'in org.json'u) ----

internal fun JSONObject.toInfo() = ServerInfo(optString("name", "Forum"), optInt("threadCount"))

internal fun JSONObject.toCategory() = Category(
    id = getInt("id"),
    name = getString("name"),
    emoji = optString("emoji", "•"),
    color = parseHex(optString("color", "#C6F432")),
)

internal fun JSONObject.toThread() = ThreadSummary(
    id = getInt("id"),
    categoryId = optInt("categoryId"),
    title = getString("title"),
    author = optString("author", "Anonim"),
    createdAt = optLong("createdAt"),
    replyCount = optInt("replyCount"),
    lastActivity = optLong("lastActivity"),
    preview = optString("preview", ""),
)

internal fun JSONObject.toPost() = Post(
    id = getInt("id"),
    author = optString("author", "Anonim"),
    body = optString("body"),
    createdAt = optLong("createdAt"),
)

internal fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> =
    (0 until length()).map { f(getJSONObject(it)) }

private fun parseHex(hex: String): Long = try {
    0xFF000000 or hex.removePrefix("#").toLong(16)
} catch (_: NumberFormatException) {
    0xFFC6F432
}
