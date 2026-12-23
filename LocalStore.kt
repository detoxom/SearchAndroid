package com.searchbrowser.android.data

import android.content.Context
import com.searchbrowser.android.model.BookmarkItem
import com.searchbrowser.android.model.BrowserSettings
import com.searchbrowser.android.model.BrowserTab
import com.searchbrowser.android.model.HistoryItem
import com.searchbrowser.android.model.SearchEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local-only flat-file persistence in app-private storage.
 * No accounts, no cloud sync, no telemetry — matching Search's privacy model.
 */
class LocalStore(context: Context) {

    private val dir = File(context.filesDir, "search_store").apply { mkdirs() }
    private val stateFile = File(dir, "state.json")

    data class PersistedState(
        val tabs: List<BrowserTab> = emptyList(),
        val activeTabId: String? = null,
        val history: List<HistoryItem> = emptyList(),
        val bookmarks: List<BookmarkItem> = emptyList(),
        val adBlockDisabledHosts: Set<String> = emptySet(),
        val hiddenSelectorsByHost: Map<String, List<String>> = emptyMap(),
        val settings: BrowserSettings = BrowserSettings()
    )

    fun load(): PersistedState {
        if (!stateFile.exists()) return PersistedState()
        return runCatching {
            val root = JSONObject(stateFile.readText())

            val tabs = mutableListOf<BrowserTab>()
            root.optJSONArray("tabs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    if (obj.optBoolean("isPrivate", false)) continue
                    tabs.add(
                        BrowserTab(
                            id = obj.optString("id"),
                            url = obj.optString("url"),
                            title = obj.optString("title", "New Tab"),
                            isPinned = obj.optBoolean("isPinned", false),
                            isPrivate = false,
                            desktopMode = obj.optBoolean("desktopMode", false),
                            lastActiveAt = obj.optLong("lastActiveAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val history = mutableListOf<HistoryItem>()
            root.optJSONArray("history")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    history.add(
                        HistoryItem(
                            url = obj.optString("url"),
                            title = obj.optString("title"),
                            visitedAt = obj.optLong("visitedAt", 0L),
                            visitCount = obj.optInt("visitCount", 1)
                        )
                    )
                }
            }

            val bookmarks = mutableListOf<BookmarkItem>()
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    bookmarks.add(
                        BookmarkItem(
                            url = obj.optString("url"),
                            title = obj.optString("title"),
                            createdAt = obj.optLong("createdAt", 0L)
                        )
                    )
                }
            }

            val disabledHosts = mutableSetOf<String>()
            root.optJSONArray("adBlockDisabledHosts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    disabledHosts.add(arr.optString(i))
                }
            }

            val hiddenSelectors = mutableMapOf<String, List<String>>()
            root.optJSONObject("hiddenSelectorsByHost")?.let { mapObj ->
                val keys = mapObj.keys()
                while (keys.hasNext()) {
                    val host = keys.next()
                    val selArr = mapObj.optJSONArray(host) ?: continue
                    val list = mutableListOf<String>()
                    for (i in 0 until selArr.length()) {
                        list.add(selArr.optString(i))
                    }
                    if (list.isNotEmpty()) hiddenSelectors[host] = list
                }
            }

            val settingsObj = root.optJSONObject("settings")
            val engineName = settingsObj?.optString("searchEngine", SearchEngine.DUCKDUCKGO.name)
            val engine = SearchEngine.entries.firstOrNull { it.name == engineName }
                ?: SearchEngine.DUCKDUCKGO
            val settings = BrowserSettings(
                searchEngine = engine,
                adBlockerEnabled = settingsObj?.optBoolean("adBlockerEnabled", true) ?: true,
                httpsFirst = settingsObj?.optBoolean("httpsFirst", true) ?: true,
                darkWebPages = settingsObj?.optBoolean("darkWebPages", false) ?: false
            )

            PersistedState(
                tabs = tabs,
                activeTabId = root.optString("activeTabId").ifBlank { null },
                history = history,
                bookmarks = bookmarks,
                adBlockDisabledHosts = disabledHosts,
                hiddenSelectorsByHost = hiddenSelectors,
                settings = settings
            )
        }.getOrDefault(PersistedState())
    }

    fun save(state: PersistedState) {
        runCatching {
            val root = JSONObject()

            val tabsArr = JSONArray()
            state.tabs.filterNot { it.isPrivate }.forEach { tab ->
                tabsArr.put(
                    JSONObject().apply {
                        put("id", tab.id)
                        put("url", tab.url)
                        put("title", tab.title)
                        put("isPinned", tab.isPinned)
                        put("isPrivate", false)
                        put("desktopMode", tab.desktopMode)
                        put("lastActiveAt", tab.lastActiveAt)
                    }
                )
            }
            root.put("tabs", tabsArr)
            root.put("activeTabId", state.activeTabId ?: "")

            val historyArr = JSONArray()
            state.history.take(500).forEach { item ->
                historyArr.put(
                    JSONObject().apply {
                        put("url", item.url)
                        put("title", item.title)
                        put("visitedAt", item.visitedAt)
                        put("visitCount", item.visitCount)
                    }
                )
            }
            root.put("history", historyArr)

            val bookmarksArr = JSONArray()
            state.bookmarks.forEach { item ->
                bookmarksArr.put(
                    JSONObject().apply {
                        put("url", item.url)
                        put("title", item.title)
                        put("createdAt", item.createdAt)
                    }
                )
            }
            root.put("bookmarks", bookmarksArr)

            val disabledArr = JSONArray()
            state.adBlockDisabledHosts.forEach { disabledArr.put(it) }
            root.put("adBlockDisabledHosts", disabledArr)

            val hiddenObj = JSONObject()
            state.hiddenSelectorsByHost.forEach { (host, selectors) ->
                val arr = JSONArray()
                selectors.forEach { arr.put(it) }
                hiddenObj.put(host, arr)
            }
            root.put("hiddenSelectorsByHost", hiddenObj)

            root.put(
                "settings",
                JSONObject().apply {
                    put("searchEngine", state.settings.searchEngine.name)
                    put("adBlockerEnabled", state.settings.adBlockerEnabled)
                    put("httpsFirst", state.settings.httpsFirst)
                    put("darkWebPages", state.settings.darkWebPages)
                }
            )

            val tmpFile = File(dir, "state.json.tmp")
            tmpFile.writeText(root.toString())
            tmpFile.renameTo(stateFile)
        }
    }
}
