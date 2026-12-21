package com.buffy.photomusic.data

import android.content.Context
import com.buffy.photomusic.model.RecentItem
import org.json.JSONArray
import org.json.JSONObject

/** Small local list of finished exports. No account and no network. */
class RecentStore(context: Context) {
    private val prefs = context.getSharedPreferences("recent_exports", Context.MODE_PRIVATE)

    fun load(): List<RecentItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val uri = o.optString("uri")
                    if (uri.isBlank()) continue
                    add(
                        RecentItem(
                            uri = uri,
                            displayName = o.optString("name", "video.mp4"),
                            savedAt = o.optLong("savedAt"),
                            durationMs = o.optLong("durationMs"),
                            width = o.optInt("width"),
                            height = o.optInt("height"),
                            sizeBytes = o.optLong("sizeBytes"),
                            streamCopy = o.optBoolean("streamCopy", false),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun add(item: RecentItem) {
        val updated = (listOf(item) + load().filterNot { it.uri == item.uri }).take(MAX_ITEMS)
        save(updated)
    }

    fun remove(uri: String) {
        save(load().filterNot { it.uri == uri })
    }

    private fun save(items: List<RecentItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("uri", item.uri)
                    .put("name", item.displayName)
                    .put("savedAt", item.savedAt)
                    .put("durationMs", item.durationMs)
                    .put("width", item.width)
                    .put("height", item.height)
                    .put("sizeBytes", item.sizeBytes)
                    .put("streamCopy", item.streamCopy)
            )
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    private companion object {
        const val KEY_ITEMS = "items"
        const val MAX_ITEMS = 12
    }
}
