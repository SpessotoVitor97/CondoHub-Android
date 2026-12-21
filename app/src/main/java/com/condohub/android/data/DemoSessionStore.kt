package com.condohub.android.data

import com.condohub.android.domain.*
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DemoSession(
    val currentUser: User,
    val apartment: Apartment,
    val visitors: List<Visitor>,
    val deliveries: List<Delivery>,
    val maintenanceRequests: List<MaintenanceRequest>,
    val payments: List<Payment>,
    val reservations: List<Reservation>,
    val announcements: List<Announcement>,
    val documents: List<Document>,
    val notifications: List<AppNotification>,
    val posts: List<CommunityPost>,
)

class DemoSessionStore(
    internal val clock: Clock = Clock.systemDefaultZone(),
    private val factory: MockDataFactory = MockDataFactory(clock),
) {
    private val mutableState = MutableStateFlow(seed(clock.instant()))
    val state = mutableState.asStateFlow()
    private val lock = Any()
    internal val current: DemoSession get() = state.value

    fun reset(now: Instant = clock.instant()) = synchronized(lock) { mutableState.value = seed(now) }

    internal fun <T> modify(transform: (DemoSession) -> Pair<DemoSession, T>): T = synchronized(lock) {
        val (session, result) = transform(mutableState.value)
        mutableState.value = session
        result
    }

    private fun seed(now: Instant) = DemoSession(
        factory.createMockUser(), factory.createMockApartment(), factory.createMockVisitors(now),
        factory.createMockDeliveries(now), factory.createMockMaintenanceRequests(now),
        factory.createMockPayments(now), factory.createMockReservations(now),
        factory.createMockAnnouncements(now), factory.createMockDocuments(now),
        factory.createMockNotifications(now), factory.createMockCommunityPosts(now),
    )
}
