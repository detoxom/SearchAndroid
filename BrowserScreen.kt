package com.searchbrowser.android.ui

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.searchbrowser.android.engine.WebViewCallbacks
import com.searchbrowser.android.engine.WebViewPool
import com.searchbrowser.android.model.ActiveOverlay
import com.searchbrowser.android.ui.components.ActionSheet
import com.searchbrowser.android.ui.components.AddressOverlay
import com.searchbrowser.android.ui.components.BottomPill
import com.searchbrowser.android.ui.components.FindBar
import com.searchbrowser.android.ui.components.LibrarySheet
import com.searchbrowser.android.ui.components.TabsSheet
import com.searchbrowser.android.viewmodel.BrowserViewModel
import kotlinx.coroutines.delay

@Composable
fun BrowserScreen(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val isDarkTheme = isSystemInDarkTheme()
    val activeTab = uiState.activeTab ?: return

    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val pool = remember {
        WebViewPool(
            context = context,
            callbacks = object : WebViewCallbacks {
                override fun onPageStarted(tabId: String, url: String) =
                    viewModel.onPageStarted(tabId, url)

                override fun onPageFinished(
                    tabId: String,
                    url: String,
                    title: String,
                    canGoBack: Boolean,
                    canGoForward: Boolean
                ) = viewModel.onPageFinished(tabId, url, title, canGoBack, canGoForward)

                override fun onProgressChanged(tabId: String, progress: Int) =
                    viewModel.onProgressChanged(tabId, progress)

                override fun onTitleChanged(tabId: String, title: String) =
                    viewModel.onTitleChanged(tabId, title)

                override fun onAdBlocked(tabId: String) =
                    viewModel.onAdBlocked(tabId)

                override fun onElementZapped(tabId: String, host: String, selector: String) =
                    viewModel.onElementZapped(tabId, host, selector)

                override fun isAdBlockEnabledForHost(host: String): Boolean =
                    viewModel.isAdBlockEnabledForHost(host)

                override fun getHiddenSelectorsForHost(host: String): List<String> =
                    viewModel.getHiddenSelectorsForHost(host)

                override fun onCustomViewShow(view: View, callback: WebChromeClient.CustomViewCallback) {
                    fullscreenView = view
                    fullscreenCallback = callback
                }

                override fun onCustomViewHide() {
                    fullscreenCallback?.onCustomViewHidden()
                    fullscreenView = null
                    fullscreenCallback = null
                }

                override fun onOpenNewTab(url: String) = viewModel.openExternalUrl(url)
            }
        ).also { viewModel.webViewPool = it }
    }

    DisposableEffect(Unit) {
        onDispose {
            pool.destroyAll()
            viewModel.webViewPool = null
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2200)
            viewModel.consumeToast()
        }
    }

    BackHandler(
        enabled = fullscreenView != null ||
            uiState.overlay != ActiveOverlay.NONE ||
            uiState.isZapperMode ||
            activeTab.canGoBack ||
            activeTab.isReaderMode
    ) {
        when {
            fullscreenView != null -> {
                fullscreenCallback?.onCustomViewHidden()
                fullscreenView = null
                fullscreenCallback = null
            }
            uiState.overlay != ActiveOverlay.NONE -> viewModel.dismissOverlay()
            uiState.isZapperMode -> viewModel.setZapperMode(false)
            else -> viewModel.goBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (activeTab.url.isBlank()) {
            QuietBlankPage(
                isPrivate = activeTab.isPrivate,
                onTapToSearch = { viewModel.setOverlay(ActiveOverlay.ADDRESS_BAR) }
            )
        } else {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    val targetWebView = pool.getOrCreate(
                        tabId = activeTab.id,
                        isPrivate = activeTab.isPrivate,
                        desktopMode = activeTab.desktopMode,
                        darkWebPages = uiState.settings.darkWebPages
                    )
                    if (container.childCount == 0 || container.getChildAt(0) !== targetWebView) {
                        container.removeAllViews()
                        (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                        container.addView(
                            targetWebView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                    if (targetWebView.url.isNullOrBlank() && activeTab.url.isNotBlank()) {
                        targetWebView.loadUrl(activeTab.url)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = uiState.isZapperMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.error,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Tap any element to hide it forever",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Done",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { viewModel.setZapperMode(false) }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 90.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }

        if (uiState.overlay != ActiveOverlay.ADDRESS_BAR &&
            uiState.overlay != ActiveOverlay.FIND_ON_PAGE &&
            fullscreenView == null
        ) {
            BottomPill(
                tab = activeTab,
                tabCount = uiState.tabs.size,
                onTap = { viewModel.setOverlay(ActiveOverlay.ADDRESS_BAR) },
                onLongPress = { viewModel.setOverlay(ActiveOverlay.ACTION_SHEET) },
                onSwipeUp = { viewModel.setOverlay(ActiveOverlay.TABS_SHEET) },
                onSwipeLeft = { viewModel.cycleTab(+1) },
                onSwipeRight = { viewModel.cycleTab(-1) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        when (uiState.overlay) {
            ActiveOverlay.ADDRESS_BAR -> {
                AddressOverlay(
                    initialUrl = activeTab.url,
                    searchEngine = uiState.settings.searchEngine,
                    suggestionsProvider = { q -> viewModel.localSuggestions(q) },
                    onSubmit = { viewModel.submitAddress(it) },
                    onDismiss = { viewModel.dismissOverlay() }
                )
            }

            ActiveOverlay.TABS_SHEET -> {
                TabsSheet(
                    pinnedTabs = uiState.pinnedTabs,
                    regularTabs = uiState.regularTabs,
                    activeTabId = uiState.activeTabId,
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onNewTab = { isPrivate -> viewModel.createNewTab(isPrivate = isPrivate) },
                    onDismiss = { viewModel.dismissOverlay() }
                )
            }

            ActiveOverlay.ACTION_SHEET -> {
                ActionSheet(
                    tab = activeTab,
                    isAdBlockOnForSite = uiState.isCurrentHostAdBlockEnabled(),
                    isBookmarked = uiState.isCurrentUrlBookmarked(),
                    hiddenElementCount = uiState.hiddenSelectorsByHost[activeTab.host].orEmpty().size,
                    onBack = { viewModel.goBack() },
                    onForward = { viewModel.goForward() },
                    onReload = { viewModel.reloadOrStop() },
                    onShare = {
                        if (activeTab.url.isNotBlank()) {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                                putExtra(Intent.EXTRA_TEXT, activeTab.url)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share page"))
                        }
                    },
                    onTogglePin = { viewModel.togglePinActiveTab() },
                    onToggleReaderMode = { viewModel.toggleReaderMode(isDarkTheme) },
                    onStartZapper = { viewModel.setZapperMode(true) },
                    onResetHiddenElements = { viewModel.resetHiddenElementsForActiveSite() },
                    onToggleAdBlockSite = { viewModel.toggleAdBlockForActiveSite() },
                    onFindOnPage = { viewModel.setOverlay(ActiveOverlay.FIND_ON_PAGE) },
                    onToggleBookmark = { viewModel.toggleBookmarkActiveTab() },
                    onToggleDesktopMode = { viewModel.toggleDesktopMode() },
                    onOpenLibrary = { viewModel.setOverlay(ActiveOverlay.LIBRARY_SHEET) },
                    onDismiss = { viewModel.dismissOverlay() }
                )
            }

            ActiveOverlay.LIBRARY_SHEET -> {
                LibrarySheet(
                    bookmarks = uiState.bookmarks,
                    history = uiState.history,
                    settings = uiState.settings,
                    onOpenUrl = { viewModel.submitAddress(it) },
                    onDeleteBookmark = { viewModel.deleteBookmark(it) },
                    onClearHistory = { viewModel.clearHistory() },
                    onClearAllData = { viewModel.clearBrowsingData() },
                    onSelectEngine = { viewModel.updateSearchEngine(it) },
                    onToggleAdBlocker = { viewModel.updateGlobalAdBlocker(it) },
                    onToggleHttpsFirst = { viewModel.updateHttpsFirst(it) },
                    onToggleDarkPages = { viewModel.updateDarkWebPages(it) },
                    onDismiss = { viewModel.dismissOverlay() }
                )
            }

            ActiveOverlay.FIND_ON_PAGE -> {
                FindBar(
                    query = uiState.findQuery,
                    onQueryChange = { viewModel.updateFindQuery(it) },
                    onPrev = { viewModel.findNext(false) },
                    onNext = { viewModel.findNext(true) },
                    onClose = { viewModel.dismissOverlay() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            ActiveOverlay.NONE -> Unit
        }

        fullscreenView?.let { customView ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (customView.parent as? ViewGroup)?.removeView(customView)
                        addView(
                            customView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun QuietBlankPage(
    isPrivate: Boolean,
    onTapToSearch: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isPrivate) Color(0xFF130E1D) else MaterialTheme.colorScheme.background)
            .clickable(onClick = onTapToSearch)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (isPrivate) "Private" else "Search",
                color = if (isPrivate) Color(0xFFE9DDFF) else MaterialTheme.colorScheme.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (isPrivate) {
                    "No history saved. Cookies stay isolated."
                } else {
                    "Tap to type  ·  Drag pill to switch tabs\nSwipe up for tabs  ·  Hold pill for tools"
                },
                color = if (isPrivate) Color(0xFFA78BFA).copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontSize = 13.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
