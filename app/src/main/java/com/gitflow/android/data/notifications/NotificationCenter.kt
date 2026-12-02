package com.gitflow.android.data.notifications

import android.content.Context
import com.gitflow.android.R
import com.gitflow.android.data.auth.AuthManager
import com.gitflow.android.data.auth.RefreshResult
import com.gitflow.android.data.models.GitProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.Response

data class NotificationsState(
    val notifications: List<GitNotification> = emptyList(),
    val connectedProviders: List<GitProvider> = emptyList(),
    /** An account whose notifications failed to load, with the reason; the others still show. */
    val problems: Map<GitProvider, String> = emptyMap(),
    val showRead: Boolean = false,
    val isLoading: Boolean = false,
    val message: String? = null
) {
    val unreadCount: Int get() = notifications.count { it.isUnread }
}

/** Owns the notifications of all signed-in accounts, shared by the tab badge and the notifications screen. */
class NotificationCenter(
    private val context: Context,
    private val authManager: AuthManager,
    private val scope: CoroutineScope
) {
    private val api: NotificationsApi by lazy {
        authManager.buildRetrofit(GITHUB_API).create(NotificationsApi::class.java)
    }

    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    private var refreshJob: Job? = null

    fun refresh() {
        val providers = SUPPORTED_PROVIDERS.filter { authManager.isLoggedIn(it) }
        val showRead = _state.value.showRead
        refreshJob?.cancel()
        if (providers.isEmpty()) {
            refreshJob = null
            _state.update { it.copy(notifications = emptyList(), connectedProviders = emptyList(), problems = emptyMap(), isLoading = false) }
            return
        }
        _state.update { it.copy(connectedProviders = providers, isLoading = true) }
        refreshJob = scope.launch {
            val results = providers.map { provider -> async { provider to loadSafely(provider, showRead) } }.awaitAll()
            refreshJob = null
            _state.update { current ->
                current.copy(
                    notifications = results.flatMap { (_, result) -> result.getOrDefault(emptyList()) }
                        .sortedByDescending { it.updatedAt },
                    problems = results.mapNotNull { (provider, result) ->
                        result.exceptionOrNull()?.let { error -> provider to error.message.orEmpty() }
                    }.toMap(),
                    isLoading = false
                )
            }
        }
    }

    fun setShowRead(showRead: Boolean) {
        if (_state.value.showRead == showRead) return
        _state.update { it.copy(showRead = showRead) }
        refresh()
    }

    fun markRead(notification: GitNotification) {
        scope.launch {
            val marked = try {
                sendMarkRead(notification)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                false
            }
            _state.update { current ->
                if (!marked) return@update current.copy(message = context.getString(R.string.notifications_mark_read_failed))
                val updated = current.notifications.mapNotNull { item ->
                    when {
                        item != notification -> item
                        current.showRead -> item.copy(isUnread = false)
                        else -> null
                    }
                }
                current.copy(notifications = updated)
            }
        }
    }

    fun isGitHubConnected(): Boolean = authManager.isLoggedIn(GitProvider.GITHUB)

    /** Latest release of every starred GitHub repository, newest first; newer than [seenAt] counts as new. */
    suspend fun loadStarredReleases(seenAt: Long): List<StarredRelease> {
        val releases = mutableListOf<StarredRelease>()
        var cursor: String? = null
        repeat(STARRED_PAGE_LIMIT) {
            val response = api.queryGitHubStarred(
                "$GITHUB_API/graphql",
                "Bearer ${token(GitProvider.GITHUB)}",
                GraphQlRequest(STARRED_RELEASES_QUERY, mapOf("cursor" to cursor))
            )
            val body = response.body()
            val connection = body?.data?.viewer?.starredRepositories
            if (!response.isSuccessful || connection == null) {
                throw IllegalStateException(
                    body?.errors?.firstOrNull()?.message
                        ?: context.getString(R.string.notifications_error_load, "GitHub", response.code())
                )
            }
            releases += connection.toReleases(seenAt)
            if (!connection.pageInfo.hasNextPage) return releases.sortedByDescending { it.publishedAt }
            cursor = connection.pageInfo.endCursor
        }
        return releases.sortedByDescending { it.publishedAt }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private suspend fun loadSafely(provider: GitProvider, showRead: Boolean): Result<List<GitNotification>> = try {
        Result.success(load(provider, showRead))
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        Result.failure(error)
    }

    private suspend fun load(provider: GitProvider, showRead: Boolean): List<GitNotification> = when (provider) {
        GitProvider.GITHUB -> {
            val response = api.getGitHubNotifications("$GITHUB_API/notifications", "Bearer ${token(provider)}", all = showRead)
            checked(provider, response).map { it.toNotification() }
        }
        GitProvider.GITLAB -> {
            if (authManager.refreshGitLabTokenIfNeeded() != RefreshResult.OK) {
                throw IllegalStateException(context.getString(R.string.auth_error_gitlab_session_expired))
            }
            val states = if (showRead) listOf("pending", "done") else listOf("pending")
            states.flatMap { todoState ->
                val response = api.getGitLabTodos("${gitLabBase()}/api/v4/todos", "Bearer ${token(provider)}", todoState)
                checked(provider, response).map { it.toNotification() }
            }
        }
        GitProvider.GITEA -> {
            val response = api.getGiteaNotifications("${giteaBase()}/api/v1/notifications", "token ${token(provider)}", all = showRead)
            checked(provider, response).map { it.toNotification() }
        }
        GitProvider.BITBUCKET, GitProvider.AZURE_DEVOPS -> emptyList()
    }

    private suspend fun sendMarkRead(notification: GitNotification): Boolean {
        val provider = notification.provider
        val response = when (provider) {
            GitProvider.GITHUB ->
                api.markGitHubThreadRead("$GITHUB_API/notifications/threads/${notification.id}", "Bearer ${token(provider)}")
            GitProvider.GITLAB ->
                api.markGitLabTodoDone("${gitLabBase()}/api/v4/todos/${notification.id}/mark_as_done", "Bearer ${token(provider)}")
            GitProvider.GITEA ->
                api.markGiteaThreadRead("${giteaBase()}/api/v1/notifications/threads/${notification.id}", "token ${token(provider)}")
            GitProvider.BITBUCKET, GitProvider.AZURE_DEVOPS -> return false
        }
        return response.isSuccessful
    }

    private fun <T> checked(provider: GitProvider, response: Response<List<T>>): List<T> {
        if (response.isSuccessful) return response.body().orEmpty()
        val name = providerName(provider)
        val reason = when (response.code()) {
            401 -> context.getString(R.string.notifications_error_session_expired, name)
            403 -> when (provider) {
                GitProvider.GITLAB -> context.getString(R.string.notifications_error_gitlab_scope)
                GitProvider.GITEA -> context.getString(R.string.notifications_error_gitea_scope)
                else -> context.getString(R.string.notifications_error_github_token)
            }
            else -> context.getString(R.string.notifications_error_load, name, response.code())
        }
        throw IllegalStateException(reason)
    }

    private fun token(provider: GitProvider): String = authManager.getAccessToken(provider)
        ?: throw IllegalStateException(context.getString(R.string.auth_error_token_not_found, providerName(provider)))

    private fun gitLabBase(): String = authManager.getInstanceUrl(GitProvider.GITLAB)?.trim()?.trimEnd('/')
        ?.takeIf { it.isNotEmpty() } ?: GITLAB_DEFAULT

    private fun giteaBase(): String = authManager.getInstanceUrl(GitProvider.GITEA)?.trim()?.trimEnd('/')
        ?: throw IllegalStateException(context.getString(R.string.auth_error_gitea_instance_not_found))

    private fun providerName(provider: GitProvider): String = when (provider) {
        GitProvider.GITHUB -> "GitHub"
        GitProvider.GITLAB -> "GitLab"
        GitProvider.GITEA -> "Gitea"
        GitProvider.BITBUCKET -> "Bitbucket"
        GitProvider.AZURE_DEVOPS -> "Azure DevOps"
    }

    companion object {
        /** Bitbucket and Azure DevOps have no public notifications feed. */
        val SUPPORTED_PROVIDERS = listOf(GitProvider.GITHUB, GitProvider.GITLAB, GitProvider.GITEA)
        private const val GITHUB_API = "https://api.github.com"
        private const val GITLAB_DEFAULT = "https://gitlab.com"
        /** 100 repositories per page; beyond 500 stars the oldest ones are left out to keep the request quick. */
        private const val STARRED_PAGE_LIMIT = 5
        private val STARRED_RELEASES_QUERY = """
            query(${'$'}cursor: String) {
              viewer {
                starredRepositories(first: 100, after: ${'$'}cursor, orderBy: {field: STARRED_AT, direction: DESC}) {
                  pageInfo { hasNextPage endCursor }
                  nodes { nameWithOwner latestRelease { name tagName publishedAt url } }
                }
              }
            }
        """.trimIndent()
    }
}
