package com.condohub.android.services

import com.condohub.android.domain.NotificationRepository
import java.time.Instant

interface NotificationService {
    suspend fun requestPermission(): Boolean
    suspend fun scheduleNotification(title: String, body: String, date: Instant)
    suspend fun cancelAllNotifications()
    suspend fun getUnreadCount(): Int
}

class MockNotificationService(private val repository: NotificationRepository) : NotificationService {
    override suspend fun requestPermission() = true
    override suspend fun scheduleNotification(title: String, body: String, date: Instant) = Unit
    override suspend fun cancelAllNotifications() = Unit
    override suspend fun getUnreadCount() = repository.getUnreadCount()
}
