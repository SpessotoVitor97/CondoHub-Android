package com.condohub.android.features

import com.condohub.android.data.*
import com.condohub.android.data.api.ApiHomeRepository
import com.condohub.android.data.api.CondoApi
import com.condohub.android.domain.*
import com.condohub.android.features.home.*
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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
class HomeViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2026-09-10T12:00:00Z"), ZoneOffset.UTC)
    private val store = DemoSessionStore(clock)
    private val home = HomeUseCase(clock)
    private val payments = MockPaymentRepository(store)
    private val maintenance = MockMaintenanceRepository(store)
    private val apartments = MockApartmentRepository(store)
    private val deliveries = MockDeliveryRepository(store)
    private val visitors = MockVisitorRepository(store)
    private val reservations = MockReservationRepository(store)
    private val announcements = MockAnnouncementRepository(store)
    private val notifications = MockNotificationRepository(store)
    private val summaryModel = HomeSummaryViewModel(payments, maintenance, apartments, home)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun summaryUsesSignedInResidentAndOpenItems() = runTest(dispatcher) {
        val user = store.state.value.currentUser
        val summary = summaryModel.load(user)

        assertEquals("Boa tarde, ${user.name}", summary.greeting)
        assertEquals(apartments.getApartmentByUser(user.id), summary.apartment)
        assertEquals(
            payments.getPayments().filter { it.status in listOf(PaymentStatus.PENDING, PaymentStatus.OVERDUE) }.sumOf { it.amount },
            summary.outstandingBalance, 0.001,
        )
        assertEquals(maintenance.getActiveRequests().size, summary.activeMaintenanceCount)
        assertNull(summaryModel.load(null).apartment)
        assertEquals("Olá", summaryModel.load(null).greeting)
    }

    @Test fun coordinatorLoadsSectionsAndRefreshesUnreadCount() = runTest(dispatcher) {
        val model = coordinator()
        val user = store.state.value.currentUser
        model.refresh(user)
        assertTrue(model.state.value.isLoading)
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state.hasLoaded)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(
            deliveries.getDeliveries().filterNot { it.status == DeliveryStatus.PICKED_UP }.sortedByDescending { it.receivedAt }.take(2),
            state.deliveries,
        )
        assertEquals(
            home.getUpcomingItems(visitors.getUpcomingVisitors(), reservations.getUpcomingReservations(), maintenance.getActiveRequests()).take(3),
            state.upcoming,
        )
        assertEquals(announcements.getAnnouncements().first { it.category == AnnouncementCategory.IMPORTANT }, state.announcements.important)
        assertEquals(announcements.getUnreadAnnouncements().sortedByDescending { it.createdAt }.take(3), state.announcements.recent)
        assertTrue(state.unreadNotifications > 0)

        model.selectAnnouncement(state.announcements.important)
        assertEquals(state.announcements.important, model.state.value.selectedAnnouncement)
        model.selectAnnouncement(null)
        assertNull(model.state.value.selectedAnnouncement)
        model.selectQuickAction(HomeQuickAction.VISITORS)
        assertEquals(HomeQuickAction.VISITORS, model.state.value.quickAction)
        model.selectQuickAction(null)
        assertNull(model.state.value.quickAction)

        notifications.markAllAsRead()
        requireNotNull(model.refresh(user)).join()
        assertFalse(model.state.value.isLoading)
        assertEquals(0, model.state.value.unreadNotifications)
    }

    @Test fun sectionFailureDoesNotHideOtherSectionsAndCanBeRetried() = runTest(dispatcher) {
        var shouldFail = true
        val flaky = object : NotificationRepository by notifications {
            override suspend fun getNotifications(): List<AppNotification> {
                if (shouldFail) error("Offline")
                return notifications.getNotifications()
            }
        }
        val model = coordinator(flaky)
        val user = store.state.value.currentUser
        model.refresh(user)
        advanceUntilIdle()

        assertTrue(model.state.value.error is AppError.Data)
        assertTrue(model.state.value.hasLoaded)
        assertTrue(model.state.value.deliveries.isNotEmpty())
        assertNotNull(model.state.value.summary.apartment)
        model.clearError()
        assertNull(model.state.value.error)

        shouldFail = false
        model.refresh(user)
        advanceUntilIdle()
        assertEquals(notifications.getUnreadCount(), model.state.value.unreadNotifications)
    }

    @Test fun coordinatorUsesApiSnapshotAndKeepsItOnRefreshFailure() = runTest(dispatcher) {
        var fail = false
        val model = coordinator(loadApiHome = {
            if (fail) throw AppError.Network("Offline")
            HomeUiState(summary = HomeSummary(outstandingBalance = 12.34), unreadNotifications = 8)
        })
        val user = store.state.value.currentUser
        model.selectQuickAction(HomeQuickAction.VISITORS)
        requireNotNull(model.refresh(user)).join()
        assertEquals(12.34, model.state.value.summary.outstandingBalance, 0.0)
        assertEquals(8, model.state.value.unreadNotifications)
        assertEquals(HomeQuickAction.VISITORS, model.state.value.quickAction)
        assertTrue(model.state.value.deliveries.isEmpty())
        assertNull(model.state.value.error)

        fail = true
        requireNotNull(model.refresh(user)).join()
        assertEquals(8, model.state.value.unreadNotifications)
        assertTrue(model.state.value.error is AppError.Data)
        assertFalse(model.state.value.isLoading)
    }

    @Test fun coordinatorUsesExistingSectionsWhenApiHasNoApartmentScope() = runTest(dispatcher) {
        val model = coordinator(loadApiHome = { null })
        requireNotNull(model.refresh(store.state.value.currentUser.copy(role = UserRole.STAFF, apartmentId = null))).join()
        assertTrue(model.state.value.hasLoaded)
        assertTrue(model.state.value.deliveries.isNotEmpty())
        assertNull(model.state.value.error)
    }

    @Test fun residentWithoutApartmentStillLoadsBuildingAnnouncements() = runTest(dispatcher) {
        val repository = ApiHomeRepository(CondoApi("http://localhost", token = { error("No API request expected") }))
        val model = coordinator(loadApiHome = { user ->
            check(repository.load(user) == null)
            null
        })
        requireNotNull(model.refresh(store.state.value.currentUser.copy(apartmentId = null))).join()
        assertEquals(announcements.getAnnouncements().first { it.category == AnnouncementCategory.IMPORTANT },
            model.state.value.announcements.important)
        assertNull(model.state.value.error)
    }

    private fun coordinator(
        notificationRepository: NotificationRepository = notifications,
        loadApiHome: (suspend (User) -> HomeUiState?)? = null,
    ) =
        HomeCoordinatorViewModel(
            summaryModel,
            HomeDeliveriesViewModel(deliveries, home),
            HomeUpcomingViewModel(visitors, reservations, maintenance, home),
            HomeAnnouncementsViewModel(announcements, home),
            notificationRepository,
            home,
            loadApiHome,
        )
}
