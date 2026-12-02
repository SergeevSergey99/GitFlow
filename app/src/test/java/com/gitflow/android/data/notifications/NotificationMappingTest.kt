package com.gitflow.android.data.notifications

import com.gitflow.android.data.models.GitProvider
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMappingTest {

    private val gson = Gson()

    @Test
    fun gitHubPullRequest_pointsToItsWebPage() {
        val dto = gson.fromJson(
            """
            {"id":"42","unread":true,"reason":"review_requested","updated_at":"2026-11-30T10:00:00Z",
             "subject":{"title":"Fix login","url":"https://api.github.com/repos/owner/app/pulls/7","type":"PullRequest"},
             "repository":{"full_name":"owner/app","html_url":"https://github.com/owner/app"}}
            """,
            GitHubNotificationDto::class.java
        )

        val notification = dto.toNotification()

        assertEquals(GitProvider.GITHUB, notification.provider)
        assertEquals("owner/app", notification.repository)
        assertEquals(NotificationKind.PULL_REQUEST, notification.kind)
        assertEquals(NotificationReason.REVIEW_REQUESTED, notification.reason)
        assertEquals("https://github.com/owner/app/pull/7", notification.url)
        assertEquals(1_796_032_800_000L, notification.updatedAt)
        assertTrue(notification.isUnread)
    }

    @Test
    fun gitHubSubjectWithoutUrl_fallsBackToTheRepository() {
        val dto = gson.fromJson(
            """
            {"id":"1","unread":false,"reason":"ci_activity","updated_at":null,
             "subject":{"title":"CI failed","url":null,"type":"CheckSuite"},
             "repository":{"full_name":"owner/app","html_url":"https://github.com/owner/app"}}
            """,
            GitHubNotificationDto::class.java
        )

        val notification = dto.toNotification()

        assertEquals(NotificationKind.CI, notification.kind)
        assertEquals("https://github.com/owner/app", notification.url)
        assertEquals(0L, notification.updatedAt)
        assertFalse(notification.isUnread)
    }

    @Test
    fun gitHubApiUrls_becomeWebUrls() {
        assertEquals("https://github.com/o/r/issues/3", gitHubWebUrl("https://api.github.com/repos/o/r/issues/3"))
        assertEquals("https://github.com/o/r/commit/abc", gitHubWebUrl("https://api.github.com/repos/o/r/commits/abc"))
        assertEquals("https://github.com/o/r/releases", gitHubWebUrl("https://api.github.com/repos/o/r/releases/123"))
        assertEquals(null, gitHubWebUrl("https://example.com/other"))
    }

    @Test
    fun gitLabFailedPipeline_isACiNotificationWithItsOwnLink() {
        val dto = gson.fromJson(
            """
            {"id":9,"project":{"path_with_namespace":"group/app"},"action_name":"build_failed",
             "target_type":"MergeRequest","target":{"title":"Add cache"},"body":"Add cache","state":"pending",
             "created_at":"2026-11-30T10:00:00.000Z","updated_at":"2026-11-30T13:00:00.000+03:00",
             "target_url":"https://gitlab.com/group/app/-/merge_requests/5"}
            """,
            GitLabTodoDto::class.java
        )

        val notification = dto.toNotification()

        assertEquals("9", notification.id)
        assertEquals("group/app", notification.repository)
        assertEquals(NotificationKind.CI, notification.kind)
        assertEquals(NotificationReason.CI, notification.reason)
        assertEquals("https://gitlab.com/group/app/-/merge_requests/5", notification.url)
        assertEquals(1_796_032_800_000L, notification.updatedAt)
        assertTrue(notification.isUnread)
    }

    @Test
    fun gitLabDoneTodo_isRead() {
        val dto = gson.fromJson(
            """{"id":1,"project":null,"action_name":"assigned","target_type":"Issue","target":null,
                "body":"Crash on start","state":"done","created_at":null,"updated_at":null,"target_url":null}""",
            GitLabTodoDto::class.java
        )

        val notification = dto.toNotification()

        assertEquals("Crash on start", notification.title)
        assertEquals(NotificationReason.ASSIGNED, notification.reason)
        assertFalse(notification.isUnread)
    }

    @Test
    fun starredReleases_skipRepositoriesWithoutReleasesAndMarkNewerThanTheLastViewing() {
        val response = gson.fromJson(
            """
            {"data":{"viewer":{"starredRepositories":{
              "pageInfo":{"hasNextPage":false,"endCursor":"abc"},
              "nodes":[
                {"nameWithOwner":"jetbrains/kotlin","latestRelease":{"name":"Kotlin 2.4.0","tagName":"v2.4.0",
                  "publishedAt":"2026-11-30T10:00:00Z","url":"https://github.com/jetbrains/kotlin/releases/tag/v2.4.0"}},
                {"nameWithOwner":"owner/no-releases","latestRelease":null},
                {"nameWithOwner":"owner/old","latestRelease":{"name":"","tagName":"1.0",
                  "publishedAt":"2026-01-01T00:00:00Z","url":"https://github.com/owner/old/releases/tag/1.0"}}
              ]}}}}
            """,
            GitHubStarredResponse::class.java
        )

        val releases = response.data!!.viewer.starredRepositories.toReleases(seenAt = 1_790_000_000_000L)

        assertEquals(listOf("jetbrains/kotlin", "owner/old"), releases.map { it.repository })
        assertEquals("Kotlin 2.4.0", releases[0].title)
        assertTrue(releases[0].isNew)
        assertEquals("1.0", releases[1].title)
        assertFalse(releases[1].isNew)
    }

    @Test
    fun giteaPull_usesTheGivenWebUrl() {
        val dto = gson.fromJson(
            """
            {"id":5,"unread":true,"updated_at":"2026-11-30T13:00:00+03:00",
             "subject":{"title":"Bump deps","html_url":"https://git.example.com/me/app/pulls/2","type":"Pull"},
             "repository":{"full_name":"me/app","html_url":"https://git.example.com/me/app"}}
            """,
            GiteaNotificationDto::class.java
        )

        val notification = dto.toNotification()

        assertEquals(GitProvider.GITEA, notification.provider)
        assertEquals(NotificationKind.PULL_REQUEST, notification.kind)
        assertEquals("https://git.example.com/me/app/pulls/2", notification.url)
        assertEquals(1_796_032_800_000L, notification.updatedAt)
    }
}
