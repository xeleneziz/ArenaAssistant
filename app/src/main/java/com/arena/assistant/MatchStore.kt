package com.arena.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local-only match history. No game data is read automatically. */
data class MatchResult(val won: Boolean, val trophies: Int, val time: Long)

object MatchStore {
    private const val PREFS = "arena_assistant"
    private const val KEY_MATCHES = "matches"
    private const val KEY_SESSION = "session_start"
    private const val KEY_ALPHA = "overlay_alpha"
    private const val KEY_SIZE = "overlay_size"
    private const val KEY_X = "overlay_x"
    private const val KEY_Y = "overlay_y"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun all(context: Context): List<MatchResult> {
        val json = prefs(context).getString(KEY_MATCHES, "[]") ?: "[]"
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                MatchResult(item.optBoolean("won"), item.optInt("trophies"), item.optLong("time"))
            }.sortedByDescending { it.time }
        } catch (_: Exception) { emptyList() }
    }

    fun add(context: Context, won: Boolean, trophies: Int) {
        val result = MatchResult(won, trophies, System.currentTimeMillis())
        val array = JSONArray()
        (listOf(result) + all(context)).take(300).forEach {
            array.put(JSONObject().put("won", it.won).put("trophies", it.trophies).put("time", it.time))
        }
        prefs(context).edit().putString(KEY_MATCHES, array.toString()).apply()
    }

    fun clear(context: Context) = prefs(context).edit().remove(KEY_MATCHES).apply()
    fun sessionStart(context: Context): Long {
        val p = prefs(context)
        val start = p.getLong(KEY_SESSION, 0L).takeIf { it > 0L } ?: System.currentTimeMillis().also {
            p.edit().putLong(KEY_SESSION, it).apply()
        }
        return start
    }
    fun beginSession(context: Context) = prefs(context).edit().putLong(KEY_SESSION, System.currentTimeMillis()).apply()
    fun alpha(context: Context) = prefs(context).getInt(KEY_ALPHA, 100)
    fun setAlpha(context: Context, value: Int) = prefs(context).edit().putInt(KEY_ALPHA, value.coerceIn(35, 100)).apply()
    fun size(context: Context) = prefs(context).getInt(KEY_SIZE, 56)
    fun setSize(context: Context, value: Int) = prefs(context).edit().putInt(KEY_SIZE, value.coerceIn(44, 80)).apply()
    fun position(context: Context): Pair<Int, Int> {
        val p = prefs(context)
        return p.getInt(KEY_X, -1) to p.getInt(KEY_Y, -1)
    }
    fun savePosition(context: Context, x: Int, y: Int) = prefs(context).edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply()

    fun durationLabel(start: Long): String {
        val seconds = ((System.currentTimeMillis() - start) / 1000).coerceAtLeast(0)
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        return if (hours > 0) String.format(Locale.getDefault(), "%d ч %02d мин", hours, minutes)
        else String.format(Locale.getDefault(), "%d мин", minutes)
    }

    fun dateLabel(time: Long): String = SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale("ru")).format(Date(time))
}
