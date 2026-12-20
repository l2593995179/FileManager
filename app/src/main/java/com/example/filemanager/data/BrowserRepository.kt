package com.example.filemanager.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 浏览器数据持久化：书签、历史、搜索引擎、用户脚本、各类开关。全部复用 fm_prefs。 */
class BrowserRepository(context: Context) {
    private val prefs = context.getSharedPreferences("fm_prefs", Context.MODE_PRIVATE)

    data class Bookmark(val title: String, val url: String)
    data class HistoryEntry(val title: String, val url: String, val time: Long)
    data class UserScript(val name: String, val code: String)

    // ---------- 书签 ----------

    fun bookmarks(): List<Bookmark> {
        val out = mutableListOf<Bookmark>()
        try {
            val arr = JSONArray(prefs.getString("browser_bookmarks", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Bookmark(o.optString("title"), o.optString("url")))
            }
        } catch (_: Throwable) {}
        return out
    }

    private fun saveBookmarks(list: List<Bookmark>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url)) }
        prefs.edit().putString("browser_bookmarks", arr.toString()).apply()
    }

    fun isBookmarked(url: String) = bookmarks().any { it.url == url }

    fun addBookmark(title: String, url: String) {
        val list = bookmarks().filter { it.url != url }.toMutableList()
        list.add(0, Bookmark(title.ifBlank { url }, url))
        saveBookmarks(list)
    }

    fun removeBookmark(url: String) = saveBookmarks(bookmarks().filter { it.url != url })

    // ---------- 历史 ----------

    fun history(): List<HistoryEntry> {
        val out = mutableListOf<HistoryEntry>()
        try {
            val arr = JSONArray(prefs.getString("browser_history", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(HistoryEntry(o.optString("title"), o.optString("url"), o.optLong("time")))
            }
        } catch (_: Throwable) {}
        return out
    }

    fun addHistory(title: String, url: String) {
        val list = history().filter { it.url != url }.toMutableList()
        list.add(0, HistoryEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        prefs.edit().putString("browser_history", toJson(list.take(500))).apply()
    }

    private fun toJson(list: List<HistoryEntry>): String {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url).put("time", it.time)) }
        return arr.toString()
    }

    fun clearHistory() = prefs.edit().remove("browser_history").apply()

    // ---------- 设置 ----------

    var searchEngine: String
        get() = prefs.getString("browser_engine", "baidu") ?: "baidu"
        set(v) = prefs.edit().putString("browser_engine", v).apply()

    var adBlock: Boolean
        get() = prefs.getBoolean("browser_adblock", true)
        set(v) = prefs.edit().putBoolean("browser_adblock", v).apply()

    var noImage: Boolean
        get() = prefs.getBoolean("browser_noimage", false)
        set(v) = prefs.edit().putBoolean("browser_noimage", v).apply()

    var nightMode: Boolean
        get() = prefs.getBoolean("browser_night", false)
        set(v) = prefs.edit().putBoolean("browser_night", v).apply()

    var desktopUa: Boolean
        get() = prefs.getBoolean("browser_desktop_ua", false)
        set(v) = prefs.edit().putBoolean("browser_desktop_ua", v).apply()

    var textZoom: Int
        get() = prefs.getInt("browser_text_zoom", 100).coerceIn(50, 200)
        set(v) = prefs.edit().putInt("browser_text_zoom", v.coerceIn(50, 200)).apply()

    var customUa: String
        get() = prefs.getString("browser_custom_ua", "") ?: ""
        set(v) = prefs.edit().putString("browser_custom_ua", v).apply()

    var customHome: String
        get() = prefs.getString("browser_home", "") ?: ""
        set(v) = prefs.edit().putString("browser_home", v).apply()

    // ---------- 用户脚本 ----------

    fun scripts(): List<UserScript> {
        val out = mutableListOf<UserScript>()
        try {
            val arr = JSONArray(prefs.getString("browser_scripts", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(UserScript(o.optString("name"), o.optString("code")))
            }
        } catch (_: Throwable) {}
        return out
    }

    fun addScript(name: String, code: String) {
        val list = scripts().toMutableList()
        list.add(UserScript(name.ifBlank { "脚本${list.size + 1}" }, code))
        saveScripts(list)
    }

    fun removeScript(index: Int) {
        val list = scripts().toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            saveScripts(list)
        }
    }

    private fun saveScripts(list: List<UserScript>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("name", it.name).put("code", it.code)) }
        prefs.edit().putString("browser_scripts", arr.toString()).apply()
    }
}
