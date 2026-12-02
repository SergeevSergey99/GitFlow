package com.gitflow.android.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitflow.android.data.notifications.GitNotification
import com.gitflow.android.data.notifications.NotificationCenter
import com.gitflow.android.data.notifications.NotificationsState
import com.gitflow.android.data.notifications.StarredRelease
import com.gitflow.android.data.settings.AppSettingsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NotificationsFilter { UNREAD, ALL, RELEASES }

data class StarredReleasesState(
    val releases: List<StarredRelease> = emptyList(),
    val isGitHubConnected: Boolean = true,
    val isLoading: Boolean = false,
    val error: String? = null
)

class NotificationsViewModel(
    private val center: NotificationCenter,
    private val settingsManager: AppSettingsManager
) : ViewModel() {

    val state: StateFlow<NotificationsState> = center.state

    private val _filter = MutableStateFlow(if (center.state.value.showRead) NotificationsFilter.ALL else NotificationsFilter.UNREAD)
    val filter: StateFlow<NotificationsFilter> = _filter.asStateFlow()

    private val _releases = MutableStateFlow(StarredReleasesState())
    val releases: StateFlow<StarredReleasesState> = _releases.asStateFlow()

    private var releasesJob: Job? = null

    fun refresh() {
        if (_filter.value == NotificationsFilter.RELEASES) loadReleases() else center.refresh()
    }

    fun selectFilter(filter: NotificationsFilter) {
        if (_filter.value == filter) return
        _filter.value = filter
        when (filter) {
            NotificationsFilter.UNREAD -> center.setShowRead(false)
            NotificationsFilter.ALL -> center.setShowRead(true)
            NotificationsFilter.RELEASES -> loadReleases()
        }
    }

    fun markRead(notification: GitNotification) = center.markRead(notification)

    fun consumeMessage() = center.consumeMessage()

    /** "New" is judged against the previous viewing, so new releases stay highlighted while the list is on screen. */
    private fun loadReleases() {
        releasesJob?.cancel()
        if (!center.isGitHubConnected()) {
            releasesJob = null
            _releases.value = StarredReleasesState(isGitHubConnected = false)
            return
        }
        _releases.update { it.copy(isGitHubConnected = true, isLoading = true, error = null) }
        releasesJob = viewModelScope.launch {
            try {
                val releases = center.loadStarredReleases(seenAt = settingsManager.getStarredReleasesSeenAt())
                releases.maxOfOrNull { it.publishedAt }?.let { latest ->
                    settingsManager.setStarredReleasesSeenAt(maxOf(latest, settingsManager.getStarredReleasesSeenAt()))
                }
                _releases.update { it.copy(releases = releases, isLoading = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _releases.update { it.copy(isLoading = false, error = error.message.orEmpty()) }
            }
        }
    }
}
