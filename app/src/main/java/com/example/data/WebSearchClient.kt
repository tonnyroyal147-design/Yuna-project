package com.example.data

import com.example.model.WebSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Stage 6: Keyless web search returning titled sources with real URLs.
 * Uses DuckDuckGo Instant Answer JSON API (no API key, no fake mock entries).
 * Caller must block calls in Private or Offline mode.
 */
class WebSearchClient {

    suspend fun search(query: String, maxResults: Int = 6): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                require(trimmed.length >= 2) { "Enter at least 2 characters to search." }
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val url = URL("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9_000
                    readTimeout = 9_000
                    setRequestProperty("User-Agent", "YunaCompanion/1.0")
                }
                val body = try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("Search service returned HTTP $code.")
                    }
                    conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
                parseDuckDuckGoJson(body, maxResults)
            }
        }

    fun parseDuckDuckGoJson(rawJson: String, maxResults: Int = 6): List<WebSearchResult> {
        val root = JSONObject(rawJson)
        val results = mutableListOf<WebSearchResult>()

        val abstractText = root.optString("AbstractText").trim()
        val abstractUrl = root.optString("AbstractURL").trim()
        val heading = root.optString("Heading").trim()
        if (abstractText.isNotBlank() && abstractUrl.isNotBlank()) {
            results += WebSearchResult(
                title = heading.ifBlank { abstractUrl },
                snippet = abstractText.take(240),
                url = abstractUrl
            )
        }

        val related = root.optJSONArray("RelatedTopics") ?: JSONArray()
        collectTopics(related, results, maxResults)
        return results.distinctBy { it.url }.take(maxResults)
    }

    private fun collectTopics(array: JSONArray, out: MutableList<WebSearchResult>, maxResults: Int) {
        for (i in 0 until array.length()) {
            if (out.size >= maxResults) return
            val obj = array.optJSONObject(i) ?: continue
            val nested = obj.optJSONArray("Topics")
            if (nested != null) {
                collectTopics(nested, out, maxResults)
                continue
            }
            val text = obj.optString("Text").trim()
            val url = obj.optString("FirstURL").trim()
            if (text.isNotBlank() && url.isNotBlank()) {
                val title = text.substringBefore(" - ").take(64).ifBlank { url }
                out += WebSearchResult(
                    title = title,
                    snippet = text.take(220),
                    url = url
                )
            }
        }
    }
}
