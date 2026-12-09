package com.napplock.app.security

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Small, on-device security event log. It never records PIN values or screen content. */
object SecurityHistory {
    data class Entry(val timestamp: Long, val event: String, val packageName: String)

    private const val PREFS = "n_app_lock_history"
    private const val KEY = "events"
    private const val MAX_ENTRIES = 100
    private val lock = Any()

    fun record(context: Context, event: String, packageName: String = "") {
        synchronized(lock) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val entries = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
            entries.put(JSONObject().put("time", System.currentTimeMillis()).put("event", event).put("package", packageName))
            val trimmed = JSONArray()
            val start = (entries.length() - MAX_ENTRIES).coerceAtLeast(0)
            for (index in start until entries.length()) trimmed.put(entries.getJSONObject(index))
            prefs.edit().putString(KEY, trimmed.toString()).apply()
        }
    }

    fun recent(context: Context, limit: Int = 20): List<Entry> = synchronized(lock) {
        val entries = runCatching {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        }.getOrDefault(JSONArray())
        buildList {
            for (index in entries.length() - 1 downTo 0) {
                if (size >= limit.coerceIn(1, MAX_ENTRIES)) break
                val item = runCatching { entries.getJSONObject(index) }.getOrNull() ?: continue
                add(Entry(
                    timestamp = item.optLong("time"),
                    event = item.optString("event", "Security event"),
                    packageName = item.optString("package", "")
                ))
            }
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
