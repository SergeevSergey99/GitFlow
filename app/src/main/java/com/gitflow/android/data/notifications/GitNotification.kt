package com.gitflow.android.data.notifications

import com.gitflow.android.data.models.GitProvider
import java.time.OffsetDateTime

enum class NotificationKind { ISSUE, PULL_REQUEST, COMMIT, RELEASE, CI, OTHER }

enum class NotificationReason { ASSIGNED, MENTIONED, REVIEW_REQUESTED, CI, AUTHORED, COMMENTED, SUBSCRIBED, OTHER }

data class GitNotification(
    val id: String,
    val provider: GitProvider,
    val repository: String,
    val title: String,
    val kind: NotificationKind,
    val reason: NotificationReason,
    val updatedAt: Long,
    val isUnread: Boolean,
    val url: String?
)

data class StarredRelease(
    val repository: String,
    val title: String,
    val tagName: String,
    val publishedAt: Long,
    val url: String,
    val isNew: Boolean
)

/** Repositories without releases are skipped; [seenAt] is the publish time of the newest release already shown. */
internal fun GitHubStarredConnection.toReleases(seenAt: Long): List<StarredRelease> = nodes.mapNotNull { repository ->
    val release = repository.latestRelease ?: return@mapNotNull null
    val publishedAt = parseTimestamp(release.publishedAt)
    StarredRelease(
        repository = repository.nameWithOwner,
        title = release.name?.takeIf { it.isNotBlank() } ?: release.tagName,
        tagName = release.tagName,
        publishedAt = publishedAt,
        url = release.url,
        isNew = publishedAt > seenAt
    )
}

internal fun GitHubNotificationDto.toNotification() = GitNotification(
    id = id,
    provider = GitProvider.GITHUB,
    repository = repository.full_name,
    title = subject.title,
    kind = when (subject.type) {
        "Issue" -> NotificationKind.ISSUE
        "PullRequest" -> NotificationKind.PULL_REQUEST
        "Commit" -> NotificationKind.COMMIT
        "Release" -> NotificationKind.RELEASE
        "CheckSuite", "WorkflowRun" -> NotificationKind.CI
        else -> NotificationKind.OTHER
    },
    reason = when (reason) {
        "assign" -> NotificationReason.ASSIGNED
        "mention", "team_mention" -> NotificationReason.MENTIONED
        "review_requested" -> NotificationReason.REVIEW_REQUESTED
        "ci_activity" -> NotificationReason.CI
        "author" -> NotificationReason.AUTHORED
        "comment" -> NotificationReason.COMMENTED
        "subscribed", "state_change" -> NotificationReason.SUBSCRIBED
        else -> NotificationReason.OTHER
    },
    updatedAt = parseTimestamp(updated_at),
    isUnread = unread,
    url = gitHubWebUrl(subject.url) ?: repository.html_url
)

/** GitHub only gives the API address of the subject; its page differs by host and by path. */
internal fun gitHubWebUrl(apiUrl: String?): String? {
    val path = apiUrl?.removePrefix("https://api.github.com/repos/")?.takeIf { it != apiUrl } ?: return null
    val webPath = path
        .replace("/pulls/", "/pull/")
        .replace("/commits/", "/commit/")
        .replace(Regex("/releases/\\d+$"), "/releases")
    return "https://github.com/$webPath"
}

internal fun GitLabTodoDto.toNotification() = GitNotification(
    id = id.toString(),
    provider = GitProvider.GITLAB,
    repository = project?.path_with_namespace.orEmpty(),
    title = target?.title ?: body.orEmpty(),
    kind = when (target_type) {
        "Issue", "WorkItem" -> NotificationKind.ISSUE
        "MergeRequest" -> NotificationKind.PULL_REQUEST
        "Commit" -> NotificationKind.COMMIT
        else -> NotificationKind.OTHER
    }.let { kind -> if (action_name == "build_failed") NotificationKind.CI else kind },
    reason = when (action_name) {
        "assigned" -> NotificationReason.ASSIGNED
        "mentioned", "directly_addressed" -> NotificationReason.MENTIONED
        "review_requested", "approval_required" -> NotificationReason.REVIEW_REQUESTED
        "build_failed" -> NotificationReason.CI
        else -> NotificationReason.OTHER
    },
    updatedAt = parseTimestamp(updated_at ?: created_at),
    isUnread = state != "done",
    url = target_url
)

internal fun GiteaNotificationDto.toNotification() = GitNotification(
    id = id.toString(),
    provider = GitProvider.GITEA,
    repository = repository?.full_name.orEmpty(),
    title = subject.title,
    kind = when (subject.type) {
        "Issue" -> NotificationKind.ISSUE
        "Pull" -> NotificationKind.PULL_REQUEST
        "Commit" -> NotificationKind.COMMIT
        else -> NotificationKind.OTHER
    },
    reason = NotificationReason.OTHER,
    updatedAt = parseTimestamp(updated_at),
    isUnread = unread,
    url = subject.html_url ?: repository?.html_url
)

private fun parseTimestamp(value: String?): Long =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L
