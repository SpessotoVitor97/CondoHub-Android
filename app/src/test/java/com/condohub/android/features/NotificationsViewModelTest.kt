package com.condohub.android.features

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockNotificationRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.AppNotification
import com.condohub.android.domain.NotificationRepository
import com.condohub.android.features.notifications.NotificationsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = MockNotificationRepository(DemoSessionStore())

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun newestFirstAndReadActionsWriteThroughToRepository() = runTest(dispatcher) {
        val unordered = object : NotificationRepository by repository {
            override suspend fun getNotifications() = repository.getNotifications().sortedBy { it.date }
        }
        val model = NotificationsViewModel(unordered)
        model.refresh()
        assertTrue(model.state.value.isLoading)
        advanceUntilIdle()

        val items = model.state.value.items
        assertEquals(repository.getNotifications(), items)
        assertFalse(model.state.value.isLoading)
        val unread = items.first { !it.isRead }
        model.markAsRead(unread.id)
        advanceUntilIdle()
        assertTrue(repository.getNotification(unread.id).isRead)
        assertTrue(model.state.value.items.first { it.id == unread.id }.isRead)

        model.markAllAsRead()
        advanceUntilIdle()
        assertTrue(model.state.value.items.all { it.isRead })
        assertEquals(0, repository.getUnreadCount())
    }

    @Test fun failedLoadCanBeRetriedAndReturnsAnEmptyInbox() = runTest(dispatcher) {
        var shouldFail = true
        val flaky = object : NotificationRepository by repository {
            override suspend fun getNotifications(): List<AppNotification> {
                if (shouldFail) error("Offline")
                return emptyList()
            }
        }
        val model = NotificationsViewModel(flaky)
        model.refresh()
        advanceUntilIdle()
        assertTrue(model.state.value.error is AppError.Data)
        assertFalse(model.state.value.isLoading)

        shouldFail = false
        requireNotNull(model.refresh()).join()
        assertNull(model.state.value.error)
        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.hasLoaded)
        assertTrue(model.state.value.items.isEmpty())
    }
}
