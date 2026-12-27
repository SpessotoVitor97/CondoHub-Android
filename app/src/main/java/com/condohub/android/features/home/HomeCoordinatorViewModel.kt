package com.condohub.android.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.condohub.android.domain.*
import com.condohub.android.services.DependencyContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeQuickAction { VISITORS, RESERVATIONS, MAINTENANCE, DELIVERIES }

data class HomeUiState(
    val summary: HomeSummary = HomeSummary(),
    val deliveries: List<Delivery> = emptyList(),
    val upcoming: List<UpcomingItem> = emptyList(),
    val announcements: HomeAnnouncements = HomeAnnouncements(),
    val unreadNotifications: Int = 0,
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val error: AppError? = null,
    val selectedAnnouncement: Announcement? = null,
    val quickAction: HomeQuickAction? = null,
)

class HomeCoordinatorViewModel(
    private val summary: HomeSummaryViewModel,
    private val deliveries: HomeDeliveriesViewModel,
    private val upcoming: HomeUpcomingViewModel,
    private val announcements: HomeAnnouncementsViewModel,
    private val notifications: NotificationRepository,
    private val home: HomeUseCase,
    private val loadApiHome: (suspend (User) -> HomeUiState?)? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state = mutableState.asStateFlow()

    fun refresh(user: User?): Job? {
        if (mutableState.value.isLoading) return null
        mutableState.update { it.copy(isLoading = true, error = null) }
        return viewModelScope.launch {
            if (user != null && loadApiHome != null) {
                val result = load("Não foi possível carregar os dados do resumo") { loadApiHome.invoke(user) }
                val snapshot = result.getOrNull()
                if (snapshot != null || result.isFailure) {
                    mutableState.update { current ->
                        (snapshot ?: current).copy(
                            isLoading = false,
                            hasLoaded = true,
                            error = result.exceptionOrNull() as? AppError,
                            selectedAnnouncement = current.selectedAnnouncement,
                            quickAction = current.quickAction,
                        )
                    }
                    return@launch
                }
            }
            val summaryResult = async { load("Não foi possível carregar os dados do resumo") { summary.load(user) } }
            val deliveriesResult = async { load("Não foi possível carregar as encomendas") { deliveries.load() } }
            val upcomingResult = async { load("Não foi possível carregar os próximos eventos") { upcoming.load() } }
            val announcementsResult = async { load("Não foi possível carregar os anúncios") { announcements.load() } }
            val unreadResult = async {
                load("Não foi possível carregar as notificações") {
                    home.getUnreadNotificationCount(notifications.getNotifications())
                }
            }
            val summary = summaryResult.await()
            val deliveries = deliveriesResult.await()
            val upcoming = upcomingResult.await()
            val announcements = announcementsResult.await()
            val unread = unreadResult.await()
            mutableState.update {
                it.copy(
                    summary = summary.getOrDefault(it.summary),
                    deliveries = deliveries.getOrDefault(it.deliveries),
                    upcoming = upcoming.getOrDefault(it.upcoming),
                    announcements = announcements.getOrDefault(it.announcements),
                    unreadNotifications = unread.getOrDefault(it.unreadNotifications),
                    isLoading = false,
                    hasLoaded = true,
                    error = listOf(summary, deliveries, upcoming, announcements, unread)
                        .firstNotNullOfOrNull { result -> result.exceptionOrNull() as? AppError },
                )
            }
        }
    }

    fun clearError() = mutableState.update { it.copy(error = null) }
    fun selectAnnouncement(announcement: Announcement?) =
        mutableState.update { it.copy(selectedAnnouncement = announcement) }

    fun selectQuickAction(action: HomeQuickAction?) = mutableState.update { it.copy(quickAction = action) }

    private suspend fun <T> load(message: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        Result.failure(AppError.Data(message))
    }

    companion object {
        fun create(dependencies: DependencyContainer): HomeCoordinatorViewModel = with(dependencies) {
            HomeCoordinatorViewModel(
                HomeSummaryViewModel(paymentRepository, maintenanceRepository, apartmentRepository, homeUseCase),
                HomeDeliveriesViewModel(deliveryRepository, homeUseCase),
                HomeUpcomingViewModel(visitorRepository, reservationRepository, maintenanceRepository, homeUseCase),
                HomeAnnouncementsViewModel(announcementRepository, homeUseCase),
                notificationRepository,
                homeUseCase,
                apiHomeRepository?.let { repository ->
                    { user ->
                        repository.load(user)?.let { snapshot ->
                            val apartment = try {
                                apartmentRepository.getApartment(snapshot.apartmentId)
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                null
                            }
                            HomeUiState(
                                summary = HomeSummary(
                                    homeUseCase.getGreeting(user), apartment,
                                    snapshot.outstandingBalance, snapshot.activeMaintenanceCount,
                                ),
                                deliveries = snapshot.deliveries.take(2),
                                upcoming = snapshot.upcoming.take(3),
                                announcements = HomeAnnouncements(snapshot.importantAnnouncement, snapshot.recentAnnouncements.take(3)),
                                unreadNotifications = snapshot.unreadNotifications,
                            )
                        }
                    }
                },
            )
        }
    }
}
