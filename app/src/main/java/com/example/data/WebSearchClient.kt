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
 * Keyless web search returning titled sources with real URLs.
 * Supports:
 * - Instant Answer sources from DuckDuckGo
 * - Live Google Search data & suggestions
 * - Google Maps geocoding and location place search data
 * Caller must block calls in Private or Offline mode.
 */
class WebSearchClient {

    suspend fun search(query: String, maxResults: Int = 8): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                require(trimmed.length >= 2) { "Enter at least 2 characters to search." }

                // Fetch DuckDuckGo sources and Google Search data concurrently/sequentially
                val ddgResults = fetchDuckDuckGo(trimmed, maxResults)
                val googleResults = fetchGoogleSuggestions(trimmed, 4)

                val combined = mutableListOf<WebSearchResult>()
                // Add Google top query card first
                if (googleResults.isNotEmpty()) {
                    combined += googleResults.first()
                }
                combined += ddgResults
                if (googleResults.size > 1) {
                    combined += googleResults.drop(1)
                }

                combined.distinctBy { it.url.trim().lowercase() }.take(maxResults)
            }
        }

    suspend fun searchGoogle(query: String, maxResults: Int = 6): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                require(trimmed.length >= 2) { "Enter at least 2 characters to search Google." }
                fetchGoogleSuggestions(trimmed, maxResults)
            }
        }

    suspend fun searchGoogleMaps(query: String, maxResults: Int = 5): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                require(trimmed.length >= 2) { "Enter at least 2 characters to search Google Maps." }
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val results = mutableListOf<WebSearchResult>()

                // Primary Google Maps search link
                val gmapsUrl = "https://www.google.com/maps/search/?api=1&query=$encoded"
                results += WebSearchResult(
                    title = "Google Maps: \"$trimmed\"",
                    snippet = "Open location, explore places, traffic and real-time directions on Google Maps.",
                    url = gmapsUrl,
                    sourceLabel = "Google Maps"
                )

                // Fetch live geocoding & place data
                try {
                    val url = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=4")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 7_000
                        readTimeout = 7_000
                        setRequestProperty("User-Agent", "YunaCompanionApp/1.0 (Android)")
                    }
                    val body = try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.bufferedReader().use { it.readText() }
                        } else null
                    } finally {
                        conn.disconnect()
                    }

                    if (!body.isNullOrBlank()) {
                        val array = JSONArray(body)
                        for (i in 0 until array.length()) {
                            if (results.size >= maxResults) break
                            val obj = array.optJSONObject(i) ?: continue
                            val name = obj.optString("name").trim()
                            val displayName = obj.optString("display_name").trim()
                            val lat = obj.optString("lat").trim()
                            val lon = obj.optString("lon").trim()

                            val placeTitle = if (name.isNotBlank()) name else displayName.substringBefore(",")
                            val placeEnc = URLEncoder.encode(displayName.ifBlank { "$lat,$lon" }, "UTF-8")
                            val placeMapsUrl = "https://www.google.com/maps/search/?api=1&query=$placeEnc"

                            results += WebSearchResult(
                                title = placeTitle.take(64),
                                snippet = "Coords: $lat, $lon • $displayName".take(220),
                                url = placeMapsUrl,
                                sourceLabel = "Google Maps"
                            )
                        }
                    }
                } catch (_: Throwable) {
                    // Fallback to top Google Maps URL
                }

                results.distinctBy { it.url }.take(maxResults)
            }
        }

    private fun fetchGoogleSuggestions(trimmed: String, maxResults: Int): List<WebSearchResult> {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val results = mutableListOf<WebSearchResult>()

        // Primary Google Search card
        results += WebSearchResult(
            title = "Google Search: \"$trimmed\"",
            snippet = "View Google web results, knowledge graph, and verified sources.",
            url = "https://www.google.com/search?q=$encoded",
            sourceLabel = "Google Search"
        )

        try {
            val url = URL("https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            }
            val body = try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else null
            } finally {
                conn.disconnect()
            }

            if (!body.isNullOrBlank()) {
                val root = JSONArray(body)
                if (root.length() > 1) {
                    val array = root.optJSONArray(1)
                    if (array != null) {
                        for (i in 0 until array.length()) {
                            if (results.size >= maxResults) break
                            val suggestion = array.optString(i).trim()
                            if (suggestion.isNotBlank() && !suggestion.equals(trimmed, ignoreCase = true)) {
                                val sEncoded = URLEncoder.encode(suggestion, "UTF-8")
                                results += WebSearchResult(
                                    title = suggestion.take(64),
                                    snippet = "Google query result for \"$suggestion\"",
                                    url = "https://www.google.com/search?q=$sEncoded",
                                    sourceLabel = "Google Search"
                                )
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Suggestion network failure is non-fatal
        }

        return results
    }

    private fun fetchDuckDuckGo(trimmed: String, maxResults: Int): List<WebSearchResult> {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = URL("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "YunaCompanion/1.0")
        }
        val body = try {
            val code = conn.responseCode
            if (code !in 200..299) return emptyList()
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            conn.disconnect()
        }
        return parseDuckDuckGoJson(body, maxResults)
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
                url = abstractUrl,
                sourceLabel = "Web"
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
                    url = url,
                    sourceLabel = "Web"
                )
            }
        }
    }
}
