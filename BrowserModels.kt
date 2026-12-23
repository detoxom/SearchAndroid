package com.searchbrowser.android.model

import android.net.Uri
import java.util.UUID

enum class SearchEngine(val label: String, val queryTemplate: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    KAGI("Kagi", "https://kagi.com/search?q=%s"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s"),
    STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query=%s")
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "New Tab",
    val isPinned: Boolean = false,
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isReaderMode: Boolean = false,
    val blockedCount: Int = 0,
    val desktopMode: Boolean = false,
    val lastActiveAt: Long = System.currentTimeMillis()
) {
    val host: String
        get() = extractHost(url)

    val displayLabel: String
        get() = when {
            url.isBlank() -> if (isPrivate) "Private" else "Search"
            host.isNotBlank() -> host.removePrefix("www.")
            else -> title.ifBlank { url }
        }

    val pinMonogram: String
        get() {
            val base = displayLabel.ifBlank { title }.trim()
            return base.firstOrNull()?.uppercaseChar()?.toString() ?: "S"
        }
}

data class HistoryItem(
    val url: String,
    val title: String,
    val visitedAt: Long = System.currentTimeMillis(),
    val visitCount: Int = 1
)

data class BookmarkItem(
    val url: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class BrowserSettings(
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val adBlockerEnabled: Boolean = true,
    val httpsFirst: Boolean = true,
    val darkWebPages: Boolean = false
)

enum class ActiveOverlay {
    NONE,
    ADDRESS_BAR,
    TABS_SHEET,
    ACTION_SHEET,
    LIBRARY_SHEET,
    FIND_ON_PAGE
}

fun extractHost(rawUrl: String): String {
    if (rawUrl.isBlank()) return ""
    return runCatching {
        Uri.parse(rawUrl).host?.lowercase() ?: ""
    }.getOrDefault("")
}

fun resolveInputToUrl(
    rawInput: String,
    searchEngine: SearchEngine,
    httpsFirst: Boolean
): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""

    if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("about:", ignoreCase = true)
    ) {
        return trimmed
    }

    val looksLikeHost = !trimmed.contains(" ") && (
        trimmed.equals("localhost", ignoreCase = true) ||
            trimmed.startsWith("localhost:", ignoreCase = true) ||
            Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d+)?(/.*)?$").matches(trimmed) ||
            Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$").matches(trimmed)
        )

    if (looksLikeHost) {
        val scheme = if (httpsFirst && !trimmed.startsWith("localhost")) "https://" else "http://"
        return scheme + trimmed
    }

    val encoded = Uri.encode(trimmed)
    return searchEngine.queryTemplate.replace("%s", encoded)
}
