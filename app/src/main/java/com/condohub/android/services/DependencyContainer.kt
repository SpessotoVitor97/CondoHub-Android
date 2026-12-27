package com.condohub.android.services

import android.content.Context
import com.condohub.android.BuildConfig
import com.condohub.android.data.*
import com.condohub.android.data.api.*
import com.condohub.android.domain.*
import java.time.Clock

class DependencyContainer private constructor(
    val mockDataAssets: MockDataAssets,
    val clock: Clock,
    backend: Backend?,
) {
    constructor(mockDataAssets: MockDataAssets, clock: Clock = Clock.systemDefaultZone()) :
        this(mockDataAssets, clock, null)

    constructor(context: Context, mockDataAssets: MockDataAssets, clock: Clock = Clock.systemDefaultZone()) :
        this(mockDataAssets, clock, Backend(context.applicationContext, clock))

    internal val usesApi = backend != null
    internal val facilityClock: Clock = backend?.facilityClock ?: clock
    internal val apiHomeRepository = backend?.let { ApiHomeRepository(it.api) }
    val demoSessionStore = DemoSessionStore(clock)
    private val mockUserRepository = MockUserRepository(demoSessionStore)
    private val apiPayments = backend?.let { ApiPaymentRepository(it.api, it.session::user) }
    private val apiUsers = backend?.let {
        ApiUserRepository(it.api, it.session) { it.facilityTimeZone.refresh() }
    }
    val userRepository: UserRepository = apiUsers ?: mockUserRepository
    private val apiApartments = backend?.let { ApiApartmentRepository(it.api, it.session::user) }
    val apartmentRepository: ApartmentRepository = apiApartments ?: MockApartmentRepository(demoSessionStore)

    internal fun staffApartmentLoader(role: UserRole?): (suspend (String) -> List<Apartment>)? =
        if (role == UserRole.STAFF || role == UserRole.ADMINISTRATOR) {
            apiApartments?.let { repo -> { query -> repo.searchApartments(query) } }
        } else {
            null
        }
    val visitorRepository: VisitorRepository =
        backend?.let { ApiVisitorRepository(it.api, clock, it.session::user) } ?: MockVisitorRepository(demoSessionStore)
    val deliveryRepository: DeliveryRepository =
        backend?.let { ApiDeliveryRepository(it.api, clock, it.session::user) } ?: MockDeliveryRepository(demoSessionStore)
    val maintenanceRepository: MaintenanceRepository =
        backend?.let { ApiMaintenanceRepository(it.api, it.session::user) } ?: MockMaintenanceRepository(demoSessionStore)
    val paymentRepository: PaymentRepository = apiPayments ?: MockPaymentRepository(demoSessionStore)
    val reservationRepository: ReservationRepository =
        backend?.let { ApiReservationRepository(it.api, facilityClock, it.session::user) } ?: MockReservationRepository(demoSessionStore)
    val announcementRepository: AnnouncementRepository =
        backend?.let { ApiAnnouncementRepository(it.api) } ?: MockAnnouncementRepository(demoSessionStore)
    val documentRepository: DocumentRepository =
        backend?.let { ApiDocumentRepository(it.api) } ?: MockDocumentRepository(demoSessionStore)
    val notificationRepository: NotificationRepository =
        backend?.let { ApiNotificationRepository(it.api, it.session::user) } ?: MockNotificationRepository(demoSessionStore)
    val communityRepository: CommunityRepository =
        backend?.let { ApiCommunityRepository(it.api, it.session::user) } ?: MockCommunityRepository(demoSessionStore)
    val authService = if (apiUsers != null) {
        AuthService(userRepository, AuthState(isRestoring = true), apiUsers::restoreSession)
    } else {
        AuthService(userRepository, AuthState(demoSessionStore.state.value.currentUser, true))
    }
    val notificationService: NotificationService = MockNotificationService(notificationRepository)
    val homeUseCase = HomeUseCase(facilityClock)
    val visitorsUseCase = VisitorsUseCase(clock)
    val deliveriesUseCase = DeliveriesUseCase(clock.zone)
    val maintenanceUseCase = MaintenanceUseCase()
    val paymentsUseCase = PaymentsUseCase()
    val reservationsUseCase = ReservationsUseCase(facilityClock)

    init {
        backend?.session?.onInvalidated = {
            backend.facilityTimeZone.clear()
            authService.clearAuthentication()
        }
    }

    fun resetDemoSession() {
        if (usesApi) return
        demoSessionStore.reset()
        val user = demoSessionStore.state.value.currentUser
        mockUserRepository.restoreDemoUser(user)
        authService.restoreDemoSession(user)
    }

    private class Backend(context: Context, clock: Clock) {
        private val baseUrl = BuildConfig.API_BASE_URL.takeIf { BuildConfig.DEBUG || it.startsWith("https://") }.orEmpty()
        val session = ApiSession(AndroidSessionStorage(context, baseUrl.trimEnd('/')), clock)
        val api = CondoApi(baseUrl, session::token, session::invalidate)
        val facilityTimeZone = FacilityTimeZone({ api.facilityTimeZone(session.user().role) }, clock.zone)
        val facilityClock: Clock = FacilityClock(clock, facilityTimeZone::current)
    }
}
