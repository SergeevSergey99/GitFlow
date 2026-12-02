package com.gitflow.android.data.notifications

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

data class GitHubNotificationDto(
    val id: String,
    val unread: Boolean,
    val reason: String?,
    val updated_at: String?,
    val subject: GitHubNotificationSubject,
    val repository: GitHubNotificationRepository
)

data class GitHubNotificationSubject(val title: String, val url: String?, val type: String?)

data class GitHubNotificationRepository(val full_name: String, val html_url: String?)

data class GitLabTodoDto(
    val id: Long,
    val project: GitLabTodoProject?,
    val action_name: String?,
    val target_type: String?,
    val target: GitLabTodoTarget?,
    val body: String?,
    val state: String?,
    val updated_at: String?,
    val created_at: String?,
    val target_url: String?
)

data class GitLabTodoProject(val path_with_namespace: String?)

data class GitLabTodoTarget(val title: String?)

data class GiteaNotificationDto(
    val id: Long,
    val unread: Boolean,
    val updated_at: String?,
    val subject: GiteaNotificationSubject,
    val repository: GiteaNotificationRepository?
)

data class GiteaNotificationSubject(val title: String, val html_url: String?, val type: String?)

data class GiteaNotificationRepository(val full_name: String, val html_url: String?)

data class GraphQlRequest(val query: String, val variables: Map<String, String?>)

data class GitHubStarredResponse(val data: GitHubStarredData?, val errors: List<GraphQlError>?)

data class GraphQlError(val message: String)

data class GitHubStarredData(val viewer: GitHubStarredViewer)

data class GitHubStarredViewer(val starredRepositories: GitHubStarredConnection)

data class GitHubStarredConnection(val pageInfo: GraphQlPageInfo, val nodes: List<GitHubStarredRepository>)

data class GraphQlPageInfo(val hasNextPage: Boolean, val endCursor: String?)

data class GitHubStarredRepository(val nameWithOwner: String, val latestRelease: GitHubLatestRelease?)

data class GitHubLatestRelease(val name: String?, val tagName: String, val publishedAt: String?, val url: String)

/** Full URLs everywhere: GitLab and Gitea live on the user's own instance. */
interface NotificationsApi {

    @GET
    @Headers("Accept: application/vnd.github+json")
    suspend fun getGitHubNotifications(
        @Url url: String,
        @Header("Authorization") authorization: String,
        @Query("all") all: Boolean,
        @Query("per_page") perPage: Int = PAGE_SIZE
    ): Response<List<GitHubNotificationDto>>

    @PATCH
    @Headers("Accept: application/vnd.github+json")
    suspend fun markGitHubThreadRead(
        @Url url: String,
        @Header("Authorization") authorization: String
    ): Response<Unit>

    @GET
    suspend fun getGitLabTodos(
        @Url url: String,
        @Header("Authorization") authorization: String,
        @Query("state") state: String,
        @Query("per_page") perPage: Int = PAGE_SIZE
    ): Response<List<GitLabTodoDto>>

    @POST
    suspend fun markGitLabTodoDone(
        @Url url: String,
        @Header("Authorization") authorization: String
    ): Response<Unit>

    @GET
    suspend fun getGiteaNotifications(
        @Url url: String,
        @Header("Authorization") authorization: String,
        @Query("all") all: Boolean,
        @Query("limit") limit: Int = PAGE_SIZE
    ): Response<List<GiteaNotificationDto>>

    @PATCH
    suspend fun markGiteaThreadRead(
        @Url url: String,
        @Header("Authorization") authorization: String
    ): Response<Unit>

    @POST
    suspend fun queryGitHubStarred(
        @Url url: String,
        @Header("Authorization") authorization: String,
        @Body request: GraphQlRequest
    ): Response<GitHubStarredResponse>

    companion object {
        const val PAGE_SIZE = 50
    }
}
