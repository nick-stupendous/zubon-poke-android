package com.pocket.repository

import android.content.Context
import com.pocket.data.models.Highlight
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HighlightRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("zubonpoke_highlights", Context.MODE_PRIVATE)
    private val _allHighlights = MutableStateFlow<Map<String, List<Highlight>>>(loadAll())

    private fun loadAll(): Map<String, List<Highlight>> {
        val raw = prefs.getString("data", "{}") ?: "{}"
        val root = JSONObject(raw)
        val result = mutableMapOf<String, List<Highlight>>()
        root.keys().forEach { url ->
            val arr = root.optJSONArray(url) ?: JSONArray()
            val list = mutableListOf<Highlight>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    Highlight(
                        id = obj.getString("id"),
                        quote = obj.getString("quote"),
                        patch = obj.optString("patch", ""),
                        version = 2
                    )
                )
            }
            result[url] = list
        }
        return result
    }

    private fun persist(map: Map<String, List<Highlight>>) {
        val root = JSONObject()
        map.forEach { (url, list) ->
            val arr = JSONArray()
            list.forEach { h ->
                arr.put(
                    JSONObject()
                        .put("id", h.id)
                        .put("quote", h.quote)
                        .put("patch", h.patch)
                )
            }
            root.put(url, arr)
        }
        prefs.edit().putString("data", root.toString()).apply()
        _allHighlights.value = map
    }

    suspend fun addHighlight(patch: String, text: String, itemUrl: String) {
        val current = _allHighlights.value.toMutableMap()
        val list = current[itemUrl].orEmpty().toMutableList()
        list.add(Highlight(id = UUID.randomUUID().toString(), quote = text, patch = patch, version = 2))
        current[itemUrl] = list
        persist(current)
    }

    fun getHighlightsFlow(url: String): Flow<List<Highlight>> =
        _allHighlights.map { it[url].orEmpty() }

    fun getAllHighlightedUrls(): Set<String> =
        _allHighlights.value.filterValues { it.isNotEmpty() }.keys

    suspend fun deleteHighlight(highlightId: String, itemUrl: String) {
        val current = _allHighlights.value.toMutableMap()
        val updated = current[itemUrl].orEmpty().filterNot { it.id == highlightId }
        if (updated.isEmpty()) current.remove(itemUrl) else current[itemUrl] = updated
        persist(current)
    }
}
