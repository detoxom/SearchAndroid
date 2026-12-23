package com.searchbrowser.android.viewmodel

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import com.searchbrowser.android.data.LocalStore
import com.searchbrowser.android.engine.WebScripts
import com.searchbrowser.android.engine.WebViewPool
import com.searchbrowser.android.model.ActiveOverlay
import com.searchbrowser.android.model.BookmarkItem
import com.searchbrowser.android.model.BrowserSettings
import com.searchbrowser.android.model.BrowserTab
import com.searchbrowser.android.model.HistoryItem
import com.searchbrowser.android.model.SearchEngine
import com.searchbrowser.android.model.extractHost
import com.searchbrowser.android.model.resolveInputToUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BrowserUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: String = "",
    val history: List<HistoryItem> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val adBlockDisabledHosts: Set<String> = emptySet(),
    val hiddenSelectorsByHost: Map<String, List<String>> = emptyMap(),
    val settings: BrowserSettings = BrowserSettings(),
    val overlay: ActiveOverlay = ActiveOverlay.NONE,
    val isZapperMode: Boolean = false,
    val findQuery: String = "",
    val toastMessage: String? = null
) {
    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val pinnedTabs: List<BrowserTab>
        get() = tabs.filter { it.isPinned }

    val regularTabs: List<BrowserTab>
        get() = tabs.filterNot { it.isPinned }

    fun isCurrentHostAdBlockEnabled(): Boolean {
        if (!settings.adBlockerEnabled) return false
        val host = activeTab?.host.orEmpty()
        return host.isBlank() || !adBlockDisabledHosts.contains(host)
    }

    fun isCurrentUrlBookmarked(): Boolean {
        val url = activeTab?.url.orEmpty()
        return url.isNotBlank() && bookmarks.any { it.url == url }
    }
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val store = LocalStore(application)
    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    var webViewPool: WebViewPool? = null

    private fun loadInitialState(): BrowserUiState {
        val persisted = store.load()
        val initialTabs = persisted.tabs.ifEmpty { listOf(BrowserTab()) }
        val activeId = persisted.activeTabId
            ?.takeIf { id -> initialTabs.any { it.id == id } }
            ?: initialTabs.first().id

        return BrowserUiState(
            tabs = initialTabs,
            activeTabId = activeId,
            history = persisted.history,
            bookmarks = persisted.bookmarks,
            adBlockDisabledHosts = persisted.adBlockDisabledHosts,
            hiddenSelectorsByHost = persisted.hiddenSelectorsByHost,
            settings = persisted.settings
        )
    }

    private fun persist() {
        val s = _uiState.value
        store.save(
            LocalStore.PersistedState(
                tabs = s.tabs,
                activeTabId = s.activeTabId,
                history = s.history,
                bookmarks = s.bookmarks,
                adBlockDisabledHosts = s.adBlockDisabledHosts,
                hiddenSelectorsByHost = s.hiddenSelectorsByHost,
                settings = s.settings
            )
        )
    }

    fun setOverlay(overlay: ActiveOverlay) {
        if (overlay != ActiveOverlay.NONE && _uiState.value.isZapperMode) {
            setZapperMode(false)
        }
        _uiState.update { it.copy(overlay = overlay) }
    }

    fun dismissOverlay() {
        val wasFind = _uiState.value.overlay == ActiveOverlay.FIND_ON_PAGE
        _uiState.update { it.copy(overlay = ActiveOverlay.NONE, findQuery = "") }
        if (wasFind) {
            webViewPool?.get(_uiState.value.activeTabId)?.clearMatches()
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun submitAddress(rawInput: String) {
        val state = _uiState.value
        val url = resolveInputToUrl(
            rawInput = rawInput,
            searchEngine = state.settings.searchEngine,
            httpsFirst = state.settings.httpsFirst
        )
        if (url.isBlank()) return

        val tab = state.activeTab ?: return
        _uiState.update { current ->
            current.copy(
                overlay = ActiveOverlay.NONE,
                tabs = current.tabs.map {
                    if (it.id == tab.id) it.copy(
                        url = url,
                        isLoading = true,
                        progress = 10,
                        isReaderMode = false,
                        blockedCount = 0
                    ) else it
                }
            )
        }
        webViewPool?.get(tab.id)?.loadUrl(url)
        persist()
    }

    fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        val newTab = BrowserTab(url = url, title = extractHost(url).ifBlank { url })
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newTab.id,
                overlay = ActiveOverlay.NONE
            )
        }
        persist()
    }

    fun goBack(): Boolean {
        val tab = _uiState.value.activeTab ?: return false
        val wv = webViewPool?.get(tab.id) ?: return false
        if (tab.isReaderMode) {
            toggleReaderMode()
            return true
        }
        if (wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    fun goForward() {
        val tab = _uiState.value.activeTab ?: return
        webViewPool?.get(tab.id)?.takeIf { it.canGoForward() }?.goForward()
    }

    fun reloadOrStop() {
        val tab = _uiState.value.activeTab ?: return
        val wv = webViewPool?.get(tab.id) ?: return
        if (tab.isLoading) {
            wv.stopLoading()
        } else {
            wv.reload()
        }
    }

    fun createNewTab(isPrivate: Boolean = false, openAddressBar: Boolean = true) {
        val tab = BrowserTab(
            isPrivate = isPrivate,
            title = if (isPrivate) "Private Tab" else "New Tab"
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + tab,
                activeTabId = tab.id,
                overlay = if (openAddressBar) ActiveOverlay.ADDRESS_BAR else ActiveOverlay.NONE,
                isZapperMode = false
            )
        }
        persist()
    }

    fun selectTab(tabId: String) {
        if (_uiState.value.isZapperMode) setZapperMode(false)
        _uiState.update { state ->
            if (state.tabs.none { it.id == tabId }) return@update state
            state.copy(
                activeTabId = tabId,
                overlay = ActiveOverlay.NONE,
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(lastActiveAt = System.currentTimeMillis()) else it
                }
            )
        }
        persist()
    }

    fun cycleTab(delta: Int): Boolean {
        val state = _uiState.value
        if (state.tabs.size <= 1) return false
        val ordered = state.pinnedTabs + state.regularTabs
        val currentIdx = ordered.indexOfFirst { it.id == state.activeTabId }
        if (currentIdx == -1) return false
        val nextIdx = (currentIdx + delta).coerceIn(0, ordered.lastIndex)
        if (nextIdx == currentIdx) return false
        selectTab(ordered[nextIdx].id)
        return true
    }

    fun closeTab(tabId: String) {
        val state = _uiState.value
        val target = state.tabs.firstOrNull { it.id == tabId } ?: return
        webViewPool?.destroyTab(tabId, target.isPrivate)

        val remaining = state.tabs.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab()
            _uiState.update {
                it.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    overlay = ActiveOverlay.NONE
                )
            }
        } else {
            val newActive = if (state.activeTabId == tabId) {
                remaining.maxByOrNull { it.lastActiveAt }?.id ?: remaining.last().id
            } else {
                state.activeTabId
            }
            _uiState.update { it.copy(tabs = remaining, activeTabId = newActive) }
        }
        persist()
    }

    fun togglePinActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isPrivate) {
            showToast("Private tabs cannot be pinned")
            return
        }
        val willPin = !tab.isPinned
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tab.id) it.copy(isPinned = willPin) else it
                },
                overlay = ActiveOverlay.NONE
            )
        }
        showToast(if (willPin) "Tab pinned" else "Tab unpinned")
        persist()
    }

    fun toggleDesktopMode() {
        val tab = _uiState.value.activeTab ?: return
        val newDesktop = !tab.desktopMode
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tab.id) it.copy(desktopMode = newDesktop) else it
                },
                overlay = ActiveOverlay.NONE
            )
        }
        webViewPool?.get(tab.id)?.let { wv ->
            webViewPool?.applyDynamicSettings(wv, newDesktop, _uiState.value.settings.darkWebPages)
            wv.reload()
        }
        showToast(if (newDesktop) "Desktop site enabled" else "Mobile site enabled")
        persist()
    }

    fun toggleReaderMode(isDarkTheme: Boolean = true) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.url.isBlank()) return
        val enable = !tab.isReaderMode
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tab.id) it.copy(isReaderMode = enable) else it
                },
                overlay = ActiveOverlay.NONE
            )
        }
        webViewPool?.get(tab.id)?.evaluateJavascript(
            WebScripts.buildReaderModeScript(enable, isDarkTheme),
            null
        )
    }

    fun setZapperMode(enabled: Boolean) {
        val tab = _uiState.value.activeTab ?: return
        if (enabled && tab.url.isBlank()) return
        _uiState.update { it.copy(isZapperMode = enabled, overlay = ActiveOverlay.NONE) }
        val script = if (enabled) WebScripts.ACTIVATE_ZAPPER_JS else WebScripts.DEACTIVATE_ZAPPER_JS
        webViewPool?.get(tab.id)?.evaluateJavascript(script, null)
    }

    fun onElementZapped(tabId: String, host: String, selector: String) {
        val normalizedHost = host.lowercase().trim()
        if (normalizedHost.isBlank() || selector.isBlank()) return

        _uiState.update { state ->
            val existing = state.hiddenSelectorsByHost[normalizedHost].orEmpty()
            val updated = if (existing.contains(selector)) existing else existing + selector
            state.copy(
                hiddenSelectorsByHost = state.hiddenSelectorsByHost + (normalizedHost to updated),
                toastMessage = "Hidden on $normalizedHost"
            )
        }
        val selectors = _uiState.value.hiddenSelectorsByHost[normalizedHost].orEmpty()
        webViewPool?.get(tabId)?.evaluateJavascript(WebScripts.buildHideCssScript(selectors), null)
        persist()
    }

    fun resetHiddenElementsForActiveSite() {
        val tab = _uiState.value.activeTab ?: return
        val host = tab.host
        if (host.isBlank()) return
        _uiState.update { state ->
            state.copy(
                hiddenSelectorsByHost = state.hiddenSelectorsByHost - host,
                overlay = ActiveOverlay.NONE,
                toastMessage = "Restored hidden elements on $host"
            )
        }
        webViewPool?.get(tab.id)?.evaluateJavascript(WebScripts.buildHideCssScript(emptyList()), null)
        webViewPool?.get(tab.id)?.reload()
        persist()
    }

    fun toggleAdBlockForActiveSite() {
        val tab = _uiState.value.activeTab ?: return
        val host = tab.host
        if (host.isBlank()) return
        _uiState.update { state ->
            val disabled = state.adBlockDisabledHosts
            val nowDisabled = !disabled.contains(host)
            state.copy(
                adBlockDisabledHosts = if (nowDisabled) disabled + host else disabled - host,
                overlay = ActiveOverlay.NONE,
                toastMessage = if (nowDisabled) "Ads allowed on $host" else "Ad blocker on for $host"
            )
        }
        webViewPool?.get(tab.id)?.reload()
        persist()
    }

    fun isAdBlockEnabledForHost(host: String): Boolean {
        val s = _uiState.value
        if (!s.settings.adBlockerEnabled) return false
        return host.isBlank() || !s.adBlockDisabledHosts.contains(host.lowercase())
    }

    fun getHiddenSelectorsForHost(host: String): List<String> {
        return _uiState.value.hiddenSelectorsByHost[host.lowercase()].orEmpty()
    }

    fun updateFindQuery(query: String) {
        _uiState.update { it.copy(findQuery = query) }
        val wv = webViewPool?.get(_uiState.value.activeTabId) ?: return
        if (query.isBlank()) {
            wv.clearMatches()
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) {
        webViewPool?.get(_uiState.value.activeTabId)?.findNext(forward)
    }

    fun toggleBookmarkActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.url.isBlank()) return
        _uiState.update { state ->
            val exists = state.bookmarks.any { it.url == tab.url }
            val updated = if (exists) {
                state.bookmarks.filterNot { it.url == tab.url }
            } else {
                listOf(BookmarkItem(url = tab.url, title = tab.title.ifBlank { tab.displayLabel })) + state.bookmarks
            }
            state.copy(
                bookmarks = updated,
                overlay = ActiveOverlay.NONE,
                toastMessage = if (exists) "Bookmark removed" else "Bookmarked"
            )
        }
        persist()
    }

    fun deleteBookmark(url: String) {
        _uiState.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.url == url }) }
        persist()
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList(), toastMessage = "History cleared") }
        persist()
    }

    fun clearBrowsingData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        _uiState.update { it.copy(history = emptyList(), toastMessage = "History, cookies & site data cleared") }
        persist()
    }

    fun updateSearchEngine(engine: SearchEngine) {
        _uiState.update { it.copy(settings = it.settings.copy(searchEngine = engine)) }
        persist()
    }

    fun updateGlobalAdBlocker(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(adBlockerEnabled = enabled)) }
        persist()
    }

    fun updateHttpsFirst(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(httpsFirst = enabled)) }
        persist()
    }

    fun updateDarkWebPages(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(darkWebPages = enabled)) }
        val tab = _uiState.value.activeTab
        if (tab != null) {
            webViewPool?.get(tab.id)?.let { wv ->
                webViewPool?.applyDynamicSettings(wv, tab.desktopMode, enabled)
            }
        }
        persist()
    }

    fun localSuggestions(query: String): List<HistoryItem> {
        val q = query.trim().lowercase()
        val state = _uiState.value
        if (q.isEmpty()) {
            return state.history.take(6)
        }
        val fromBookmarks = state.bookmarks
            .filter { it.url.lowercase().contains(q) || it.title.lowercase().contains(q) }
            .map { HistoryItem(url = it.url, title = it.title, visitCount = 100) }
        val fromHistory = state.history
            .filter { it.url.lowercase().contains(q) || it.title.lowercase().contains(q) }

        return (fromBookmarks + fromHistory)
            .distinctBy { it.url }
            .sortedByDescending { it.visitCount }
            .take(8)
    }

    fun onPageStarted(tabId: String, url: String) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(
                        url = url,
                        isLoading = true,
                        progress = 15,
                        isReaderMode = false,
                        blockedCount = 0
                    ) else it
                }
            )
        }
    }

    fun onPageFinished(
        tabId: String,
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val currentTab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val isPrivate = currentTab?.isPrivate == true
        val resolvedTitle = title.ifBlank { extractHost(url).ifBlank { url } }

        _uiState.update { state ->
            val updatedTabs = state.tabs.map {
                if (it.id == tabId) it.copy(
                    url = url,
                    title = resolvedTitle,
                    isLoading = false,
                    progress = 100,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward
                ) else it
            }

            val updatedHistory = if (!isPrivate && url.startsWith("http")) {
                val existing = state.history.firstOrNull { it.url == url }
                val entry = HistoryItem(
                    url = url,
                    title = resolvedTitle,
                    visitedAt = System.currentTimeMillis(),
                    visitCount = (existing?.visitCount ?: 0) + 1
                )
                (listOf(entry) + state.history.filterNot { it.url == url }).take(500)
            } else {
                state.history
            }

            state.copy(tabs = updatedTabs, history = updatedHistory)
        }
        persist()
    }

    fun onProgressChanged(tabId: String, progress: Int) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(progress = progress, isLoading = progress < 100) else it
                }
            )
        }
    }

    fun onTitleChanged(tabId: String, title: String) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(title = title) else it
                }
            )
        }
    }

    fun onAdBlocked(tabId: String) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(blockedCount = it.blockedCount + 1) else it
                }
            )
        }
    }
}
