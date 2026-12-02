package com.gitflow.android.ui.notifications

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Commit
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitflow.android.R
import com.gitflow.android.data.models.GitProvider
import com.gitflow.android.data.notifications.GitNotification
import com.gitflow.android.data.notifications.NotificationKind
import com.gitflow.android.data.notifications.NotificationReason
import com.gitflow.android.data.notifications.StarredRelease
import com.gitflow.android.ui.auth.providerDisplayName
import com.gitflow.android.ui.auth.providerIconColor
import com.gitflow.android.ui.util.timeAgo
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onOpenAccounts: () -> Unit,
    viewModel: NotificationsViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val releasesState by viewModel.releases.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val groups = remember(state.notifications) { state.notifications.groupBy { it.provider to it.repository } }

    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = if (filter == NotificationsFilter.RELEASES) releasesState.isLoading else state.isLoading,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filter == NotificationsFilter.UNREAD,
                            onClick = { viewModel.selectFilter(NotificationsFilter.UNREAD) },
                            label = { Text(stringResource(R.string.notifications_filter_unread)) }
                        )
                        FilterChip(
                            selected = filter == NotificationsFilter.ALL,
                            onClick = { viewModel.selectFilter(NotificationsFilter.ALL) },
                            label = { Text(stringResource(R.string.notifications_filter_all)) }
                        )
                        FilterChip(
                            selected = filter == NotificationsFilter.RELEASES,
                            onClick = { viewModel.selectFilter(NotificationsFilter.RELEASES) },
                            label = { Text(stringResource(R.string.notifications_filter_releases)) }
                        )
                    }
                }
                if (filter == NotificationsFilter.RELEASES) {
                    starredReleases(releasesState, onOpenAccounts) { url -> openInBrowser(context, url) }
                    return@LazyColumn
                }
                items(state.problems.entries.toList(), key = { "problem:${it.key}" }) { (provider, reason) ->
                    AccountProblemCard(provider = provider, reason = reason, onOpenAccounts = onOpenAccounts)
                }
                when {
                    state.connectedProviders.isEmpty() -> item {
                        EmptyMessage(text = stringResource(R.string.notifications_no_accounts), onOpenAccounts = onOpenAccounts)
                    }
                    state.notifications.isEmpty() && !state.isLoading -> item {
                        EmptyMessage(
                            text = stringResource(if (state.showRead) R.string.notifications_empty_all else R.string.notifications_empty)
                        )
                    }
                }
                groups.forEach { (group, notifications) ->
                    val (provider, repository) = group
                    item(key = "header:$provider:$repository") {
                        Text(
                            text = listOf(repository, providerDisplayName(provider)).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.titleSmall,
                            color = providerIconColor(provider),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(notifications, key = { "${it.provider}:${it.id}" }) { notification ->
                        NotificationRow(
                            notification = notification,
                            onOpen = {
                                if (notification.isUnread) viewModel.markRead(notification)
                                notification.url?.let { url -> openInBrowser(context, url) }
                            },
                            onMarkRead = { viewModel.markRead(notification) }
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
        )
    }
}

private fun LazyListScope.starredReleases(
    releasesState: StarredReleasesState,
    onOpenAccounts: () -> Unit,
    onOpen: (String) -> Unit
) {
    releasesState.error?.let { error ->
        item(key = "releases-error") {
            AccountProblemCard(provider = GitProvider.GITHUB, reason = error, onOpenAccounts = onOpenAccounts)
        }
    }
    when {
        !releasesState.isGitHubConnected -> item(key = "releases-no-account") {
            EmptyMessage(text = stringResource(R.string.notifications_releases_no_github), onOpenAccounts = onOpenAccounts)
        }
        releasesState.releases.isEmpty() && !releasesState.isLoading && releasesState.error == null -> item(key = "releases-empty") {
            EmptyMessage(text = stringResource(R.string.notifications_releases_empty))
        }
    }
    items(releasesState.releases, key = { "release:${it.repository}" }) { release ->
        ReleaseRow(release = release, onOpen = { onOpen(release.url) })
    }
}

@Composable
private fun ReleaseRow(release: StarredRelease, onOpen: () -> Unit) {
    val accent = if (release.isNew) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(10.dp),
        tonalElevation = if (release.isNew) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.NewReleases, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = release.repository,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (release.isNew) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = listOfNotNull(
                    release.tagName.takeIf { it != release.title },
                    release.publishedAt.takeIf { it > 0 }?.let { timeAgo(it) }
                )
                if (details.isNotEmpty()) {
                    Text(
                        text = details.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (release.isNew) {
                Badge { Text(stringResource(R.string.notifications_release_new)) }
            }
        }
    }
}

@Composable
private fun NotificationRow(notification: GitNotification, onOpen: () -> Unit, onMarkRead: () -> Unit) {
    val accent = if (notification.isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(10.dp),
        tonalElevation = if (notification.isUnread) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(kindIcon(notification.kind), contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (notification.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = listOfNotNull(
                    describe(notification),
                    notification.updatedAt.takeIf { it > 0 }?.let { timeAgo(it) }
                )
                Text(
                    text = details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (notification.isUnread) {
                IconButton(onClick = onMarkRead) {
                    Icon(Icons.Default.Done, contentDescription = stringResource(R.string.notifications_mark_read))
                }
            }
        }
    }
}

@Composable
private fun AccountProblemCard(provider: GitProvider, reason: String, onOpenAccounts: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${providerDisplayName(provider)}: $reason",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenAccounts) { Text(stringResource(R.string.notifications_open_accounts)) }
        }
    }
}

@Composable
private fun EmptyMessage(text: String, onOpenAccounts: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            Icons.Default.Notifications,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        onOpenAccounts?.let { open ->
            TextButton(onClick = open) { Text(stringResource(R.string.notifications_open_accounts)) }
        }
    }
}

@Composable
private fun describe(notification: GitNotification): String = when (notification.reason) {
    NotificationReason.ASSIGNED -> stringResource(R.string.notifications_reason_assigned)
    NotificationReason.MENTIONED -> stringResource(R.string.notifications_reason_mentioned)
    NotificationReason.REVIEW_REQUESTED -> stringResource(R.string.notifications_reason_review_requested)
    NotificationReason.CI -> stringResource(R.string.notifications_reason_ci)
    NotificationReason.AUTHORED -> stringResource(R.string.notifications_reason_authored)
    NotificationReason.COMMENTED -> stringResource(R.string.notifications_reason_commented)
    NotificationReason.SUBSCRIBED -> stringResource(R.string.notifications_reason_subscribed)
    NotificationReason.OTHER -> when (notification.kind) {
        NotificationKind.ISSUE -> stringResource(R.string.notifications_kind_issue)
        NotificationKind.PULL_REQUEST -> stringResource(R.string.notifications_kind_pull_request)
        NotificationKind.COMMIT -> stringResource(R.string.notifications_kind_commit)
        NotificationKind.RELEASE -> stringResource(R.string.notifications_kind_release)
        NotificationKind.CI -> stringResource(R.string.notifications_reason_ci)
        NotificationKind.OTHER -> stringResource(R.string.notifications_kind_other)
    }
}

private fun kindIcon(kind: NotificationKind): ImageVector = when (kind) {
    NotificationKind.ISSUE -> Icons.Default.ErrorOutline
    NotificationKind.PULL_REQUEST -> Icons.AutoMirrored.Filled.MergeType
    NotificationKind.COMMIT -> Icons.Default.Commit
    NotificationKind.RELEASE -> Icons.Default.NewReleases
    NotificationKind.CI -> Icons.Default.Build
    NotificationKind.OTHER -> Icons.Default.Notifications
}

private fun openInBrowser(context: Context, url: String) {
    try {
        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
    } catch (error: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.oauth_error_no_browser), Toast.LENGTH_SHORT).show()
    }
}
