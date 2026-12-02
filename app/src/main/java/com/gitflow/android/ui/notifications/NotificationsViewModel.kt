package com.gitflow.android.ui.notifications

import androidx.lifecycle.ViewModel
import com.gitflow.android.data.notifications.GitNotification
import com.gitflow.android.data.notifications.NotificationCenter
import com.gitflow.android.data.notifications.NotificationsState
import kotlinx.coroutines.flow.StateFlow

class NotificationsViewModel(private val center: NotificationCenter) : ViewModel() {

    val state: StateFlow<NotificationsState> = center.state

    fun refresh() = center.refresh()

    fun setShowRead(showRead: Boolean) = center.setShowRead(showRead)

    fun markRead(notification: GitNotification) = center.markRead(notification)

    fun consumeMessage() = center.consumeMessage()
}
