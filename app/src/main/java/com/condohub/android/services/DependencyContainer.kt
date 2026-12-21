package com.condohub.android.services

import com.condohub.android.data.*
import com.condohub.android.domain.*
import java.time.Clock

class DependencyContainer(
    val mockDataAssets: MockDataAssets,
    clock: Clock = Clock.systemDefaultZone(),
) {
    val demoSessionStore = DemoSessionStore(clock)
    private val mockUserRepository = MockUserRepository(demoSessionStore)
    val userRepository: UserRepository = mockUserRepository
    val apartmentRepository: ApartmentRepository = MockApartmentRepository(demoSessionStore)
    val visitorRepository: VisitorRepository = MockVisitorRepository(demoSessionStore)
    val deliveryRepository: DeliveryRepository = MockDeliveryRepository(demoSessionStore)
    val maintenanceRepository: MaintenanceRepository = MockMaintenanceRepository(demoSessionStore)
    val paymentRepository: PaymentRepository = MockPaymentRepository(demoSessionStore)
    val reservationRepository: ReservationRepository = MockReservationRepository(demoSessionStore)
    val announcementRepository: AnnouncementRepository = MockAnnouncementRepository(demoSessionStore)
    val documentRepository: DocumentRepository = MockDocumentRepository(demoSessionStore)
    val notificationRepository: NotificationRepository = MockNotificationRepository(demoSessionStore)
    val communityRepository: CommunityRepository = MockCommunityRepository(demoSessionStore)
    val authService = AuthService(userRepository, AuthState(demoSessionStore.state.value.currentUser, true))
    val notificationService: NotificationService = MockNotificationService(notificationRepository)
    val homeUseCase = HomeUseCase(clock)
    val visitorsUseCase = VisitorsUseCase(clock)
    val deliveriesUseCase = DeliveriesUseCase(clock.zone)
    val maintenanceUseCase = MaintenanceUseCase()
    val paymentsUseCase = PaymentsUseCase()
    val reservationsUseCase = ReservationsUseCase(clock)

    fun resetDemoSession() {
        demoSessionStore.reset()
        val user = demoSessionStore.state.value.currentUser
        mockUserRepository.restoreDemoUser(user)
        authService.restoreDemoSession(user)
    }
}
