package com.haraan.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The bell's unread count, shared by every surface that shows a dot (the header bell,
 * the floating nav's Alerts tab). Refreshed from /api/notifications by
 * [com.haraan.app.ui.main.NotificationUnreadSync]; zeroed the moment the inbox opens
 * (opening marks everything read server-side).
 */
object NotificationUnread {
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count

    fun set(value: Int) {
        _count.value = value.coerceAtLeast(0)
    }

    fun clear() = set(0)
}
