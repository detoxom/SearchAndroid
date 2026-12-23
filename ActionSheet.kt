package com.searchbrowser.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.searchbrowser.android.model.BrowserTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(
    tab: BrowserTab,
    isAdBlockOnForSite: Boolean,
    isBookmarked: Boolean,
    hiddenElementCount: Int,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onShare: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReaderMode: () -> Unit,
    onStartZapper: () -> Unit,
    onResetHiddenElements: () -> Unit,
    onToggleAdBlockSite: () -> Unit,
    onFindOnPage: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasPage = tab.url.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "Back",
                    enabled = tab.canGoBack,
                    onClick = { onBack(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    label = "Forward",
                    enabled = tab.canGoForward,
                    onClick = { onForward(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    icon = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    label = if (tab.isLoading) "Stop" else "Reload",
                    enabled = hasPage,
                    onClick = { onReload(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    enabled = hasPage,
                    onClick = { onShare(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            if (hasPage) {
                ActionRow(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = if (tab.isReaderMode) "Exit Reading Mode" else "Reading Mode",
                    subtitle = "Strip page down to the article",
                    onClick = onToggleReaderMode
                )
                ActionRow(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Hide Element on This Site",
                    subtitle = "Tap any banner or overlay to remove it permanently",
                    onClick = onStartZapper
                )
                if (hiddenElementCount > 0) {
                    ActionRow(
                        icon = Icons.Rounded.Restore,
                        title = "Restore Hidden Elements ($hiddenElementCount)",
                        subtitle = "Undo element rules on ${tab.host}",
                        onClick = onResetHiddenElements
                    )
                }
                ActionRow(
                    icon = Icons.Rounded.Shield,
                    title = if (isAdBlockOnForSite) "Ads & Trackers: Blocked (${tab.blockedCount})" else "Ads & Trackers: Allowed on Site",
                    subtitle = "Toggle network blocker for ${tab.host}",
                    onClick = onToggleAdBlockSite
                )
                ActionRow(
                    icon = Icons.Rounded.FindInPage,
                    title = "Find on Page",
                    onClick = onFindOnPage
                )
                ActionRow(
                    icon = Icons.Rounded.PushPin,
                    title = if (tab.isPinned) "Unpin Tab" else "Pin Tab",
                    onClick = onTogglePin
                )
                ActionRow(
                    icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    title = if (isBookmarked) "Remove Bookmark" else "Bookmark Page",
                    onClick = onToggleBookmark
                )
                ActionRow(
                    icon = Icons.Rounded.DesktopWindows,
                    title = if (tab.desktopMode) "Request Mobile Site" else "Request Desktop Site",
                    onClick = onToggleDesktopMode
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }

            ActionRow(
                icon = Icons.Rounded.History,
                title = "Bookmarks, History & Settings",
                onClick = onOpenLibrary
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .height(58.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}
