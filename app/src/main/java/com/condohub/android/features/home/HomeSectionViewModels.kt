package com.condohub.android.features.home

import androidx.lifecycle.ViewModel
import com.condohub.android.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class HomeSummary(
    val greeting: String = "Olá",
    val apartment: Apartment? = null,
    val outstandingBalance: Double = 0.0,
    val activeMaintenanceCount: Int = 0,
)

class HomeSummaryViewModel(
    private val payments: PaymentRepository,
    private val maintenance: MaintenanceRepository,
    private val apartments: ApartmentRepository,
    private val home: HomeUseCase,
) : ViewModel() {
    suspend fun load(user: User?): HomeSummary = coroutineScope {
        val balance = async { home.getOutstandingBalance(payments.getPayments()) }
        val active = async { home.getActiveMaintenanceCount(maintenance.getActiveRequests()) }
        val apartment = async {
            user?.let {
                try {
                    apartments.getApartmentByUser(it.id)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            }
        }
        HomeSummary(home.getGreeting(user), apartment.await(), balance.await(), active.await())
    }
}

class HomeDeliveriesViewModel(
    private val deliveries: DeliveryRepository,
    private val home: HomeUseCase,
) : ViewModel() {
    suspend fun load() = home.getRecentDeliveries(deliveries.getDeliveries()).take(2)
}

class HomeUpcomingViewModel(
    private val visitors: VisitorRepository,
    private val reservations: ReservationRepository,
    private val maintenance: MaintenanceRepository,
    private val home: HomeUseCase,
) : ViewModel() {
    suspend fun load(): List<UpcomingItem> = coroutineScope {
        val upcomingVisitors = async { visitors.getUpcomingVisitors() }
        val upcomingReservations = async { reservations.getUpcomingReservations() }
        val activeMaintenance = async { maintenance.getActiveRequests() }
        home.getUpcomingItems(upcomingVisitors.await(), upcomingReservations.await(), activeMaintenance.await()).take(3)
    }
}

data class HomeAnnouncements(
    val important: Announcement? = null,
    val recent: List<Announcement> = emptyList(),
)

class HomeAnnouncementsViewModel(
    private val announcements: AnnouncementRepository,
    private val home: HomeUseCase,
) : ViewModel() {
    suspend fun load(): HomeAnnouncements {
        val items = announcements.getAnnouncements()
        return HomeAnnouncements(home.getImportantAnnouncement(items), home.getRecentAnnouncements(items).take(3))
    }
}
