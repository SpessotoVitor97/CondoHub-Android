package com.condohub.android.data

import com.condohub.android.domain.*
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID

private fun <T> List<T>.findRequired(matches: (T) -> Boolean): T =
    firstOrNull(matches) ?: throw AppError.Data("Registro não encontrado")

private fun <T> List<T>.replace(existing: T, updated: T) = map { if (it == existing) updated else it }

class MockVisitorRepository(private val store: DemoSessionStore) : VisitorRepository {
    override suspend fun getVisitors() = store.current.visitors
    override suspend fun getVisitor(id: UUID) = getVisitors().findRequired { it.id == id }

    override suspend fun createVisitor(visitor: Visitor) = store.modify { session ->
        val created = if (visitor.accessCode.isEmpty()) visitor.copy(accessCode = buildString {
            repeat(6) { append("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".random()) }
        }) else visitor
        session.copy(visitors = listOf(created) + session.visitors) to created
    }

    override suspend fun updateVisitor(visitor: Visitor) = modify(visitor.id) { visitor }
    override suspend fun cancelVisitor(id: UUID) { modify(id) { it.copy(status = VisitorStatus.CANCELLED) } }
    override suspend fun getUpcomingVisitors(): List<Visitor> {
        val now = store.clock.instant()
        return getVisitors().filter { it.arrivalDate >= now && it.status != VisitorStatus.CANCELLED }
    }
    override suspend fun getVisitorHistory(): List<Visitor> {
        val now = store.clock.instant()
        return getVisitors().filter { it.arrivalDate < now || it.status == VisitorStatus.CANCELLED }
    }

    private fun modify(id: UUID, change: (Visitor) -> Visitor) = store.modify { session ->
        val original = session.visitors.findRequired { it.id == id }
        val updated = change(original)
        session.copy(visitors = session.visitors.replace(original, updated)) to updated
    }
}

class MockDeliveryRepository(private val store: DemoSessionStore) : DeliveryRepository {
    override suspend fun getDeliveries() = store.current.deliveries
    override suspend fun getDelivery(id: UUID) = getDeliveries().findRequired { it.id == id }

    override suspend fun createDelivery(delivery: Delivery) = store.modify {
        it.copy(deliveries = listOf(delivery) + it.deliveries) to delivery
    }

    override suspend fun markAsPickedUp(id: UUID) = store.modify { session ->
        val original = session.deliveries.findRequired { it.id == id }
        val updated = original.copy(status = DeliveryStatus.PICKED_UP, pickupAt = store.clock.instant())
        session.copy(deliveries = session.deliveries.replace(original, updated)) to updated
    }

    override suspend fun getRecentDeliveries(): List<Delivery> {
        val weekAgo = store.clock.instant().atZone(store.clock.zone).minusWeeks(1).toInstant()
        return getDeliveries().filter { it.receivedAt >= weekAgo }
    }
}

class MockMaintenanceRepository(private val store: DemoSessionStore) : MaintenanceRepository {
    override suspend fun getMaintenanceRequests() = store.current.maintenanceRequests
    override suspend fun getMaintenanceRequest(id: UUID) = getMaintenanceRequests().findRequired { it.id == id }
    override suspend fun createMaintenanceRequest(request: MaintenanceRequest) = store.modify {
        it.copy(maintenanceRequests = listOf(request) + it.maintenanceRequests) to request
    }
    override suspend fun updateMaintenanceRequest(request: MaintenanceRequest) = modify(request.id) { request }
    override suspend fun cancelMaintenanceRequest(id: UUID) { modify(id) { it.copy(status = MaintenanceStatus.CANCELLED) } }
    override suspend fun getActiveRequests() = getMaintenanceRequests().filter {
        it.status != MaintenanceStatus.COMPLETED && it.status != MaintenanceStatus.CANCELLED
    }

    private fun modify(id: UUID, change: (MaintenanceRequest) -> MaintenanceRequest) = store.modify { session ->
        val original = session.maintenanceRequests.findRequired { it.id == id }
        val updated = change(original)
        session.copy(maintenanceRequests = session.maintenanceRequests.replace(original, updated)) to updated
    }
}

class MockPaymentRepository(private val store: DemoSessionStore) : PaymentRepository {
    override suspend fun getPayments() = store.current.payments
    override suspend fun getPayment(id: UUID) = getPayments().findRequired { it.id == id }
    override suspend fun createPayment(payment: Payment) = store.modify {
        it.copy(payments = listOf(payment) + it.payments) to payment
    }

    override suspend fun processPayment(id: UUID, method: PaymentMethod) = store.modify { session ->
        val original = session.payments.findRequired { it.id == id }
        val updated = original.copy(status = PaymentStatus.PAID, paidDate = store.clock.instant(), paymentMethod = method)
        session.copy(payments = session.payments.replace(original, updated)) to updated
    }

    override suspend fun getOutstandingBalance() = PaymentsUseCase().getOutstandingBalance(getPayments())
    override suspend fun getPaymentHistory() = getPayments().filter { it.status == PaymentStatus.PAID }.sortedByDescending { it.paidDate }
}

class MockReservationRepository(private val store: DemoSessionStore) : ReservationRepository {
    override suspend fun getReservations() = store.current.reservations
    override suspend fun getReservation(id: UUID) = getReservations().findRequired { it.id == id }

    override suspend fun createReservation(reservation: Reservation) = store.modify { session ->
        if (!available(session.reservations, reservation.area, reservation.date, reservation.startTime, reservation.endTime)) {
            throw AppError.Validation("O horário selecionado não está disponível.")
        }
        val day = store.clock.instant().atZone(store.clock.zone).toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
        val created = reservation.copy(reservationCode = "RES$day${(100..999).random()}")
        session.copy(reservations = listOf(created) + session.reservations) to created
    }

    override suspend fun cancelReservation(id: UUID) = store.modify { session ->
        val original = session.reservations.findRequired { it.id == id }
        session.copy(reservations = session.reservations.replace(original, original.copy(status = ReservationStatus.CANCELLED))) to Unit
    }

    override suspend fun getUpcomingReservations() = ReservationSchedule.upcoming(getReservations(), store.clock.instant(), store.clock.zone)

    override suspend fun checkAvailability(area: ReservationArea, date: Instant, startTime: String, endTime: String) =
        available(getReservations(), area, date, startTime, endTime)

    private fun available(reservations: List<Reservation>, area: ReservationArea, date: Instant, startTime: String, endTime: String): Boolean {
        val start = ReservationSchedule.minutesSinceMidnight(startTime) ?: return false
        val end = ReservationSchedule.minutesSinceMidnight(endTime) ?: return false
        val (opens, closes) = area.openingHours.split(" - ").map { checkNotNull(ReservationSchedule.minutesSinceMidnight(it)) }
        if (start >= end || start < opens || end > closes) return false
        val zone = store.clock.zone
        if (checkNotNull(ReservationSchedule.date(date, startTime, zone)) < store.clock.instant()) return false
        return reservations.none { existing ->
            existing.area == area && existing.date.atZone(zone).toLocalDate() == date.atZone(zone).toLocalDate() &&
                (existing.status == ReservationStatus.CONFIRMED || existing.status == ReservationStatus.PENDING) &&
                ReservationSchedule.minutesSinceMidnight(existing.startTime)?.let { it < end } == true &&
                ReservationSchedule.minutesSinceMidnight(existing.endTime)?.let { start < it } == true
        }
    }
}

class MockUserRepository(private val store: DemoSessionStore) : UserRepository {
    private var user: User? = store.current.currentUser

    override suspend fun getCurrentUser() = user ?: throw AppError.Authentication("Nenhum usuário autenticado")

    override suspend fun signIn(email: String, password: String): User {
        if (email != "resident@condohub.app" || password != "Demo1234") {
            throw AppError.Authentication("Credenciais inválidas")
        }
        return store.current.currentUser.also { user = it }
    }

    override suspend fun signUp(name: String, email: String, phone: String, password: String) =
        User(name = name, email = email, phone = phone, role = UserRole.RESIDENT).also { user = it }

    override suspend fun signOut() { user = null }
    override suspend fun updateProfile(user: User) = user.also { this.user = it }
    override suspend fun enableFaceID(user: User) = updateProfile(user.copy(isFaceIDEnabled = true))
    override suspend fun setPIN(user: User, pin: String) = updateProfile(user.copy(pin = pin))
    internal fun restoreDemoUser(user: User) { this.user = user }
}

class MockApartmentRepository(private val store: DemoSessionStore) : ApartmentRepository {
    override suspend fun getApartment(id: UUID) = store.current.apartment
    override suspend fun getApartmentByUser(userId: UUID) = store.current.apartment
    override suspend fun updateApartment(apartment: Apartment) = store.modify { it.copy(apartment = apartment) to apartment }
}

class MockAnnouncementRepository(private val store: DemoSessionStore) : AnnouncementRepository {
    override suspend fun getAnnouncements() = store.current.announcements.sortedByDescending { it.createdAt }
    override suspend fun getAnnouncement(id: UUID) = getAnnouncements().findRequired { it.id == id }
    override suspend fun markAsRead(id: UUID) = store.modify { session ->
        val original = session.announcements.findRequired { it.id == id }
        session.copy(announcements = session.announcements.replace(original, original.copy(isRead = true))) to Unit
    }
    override suspend fun getUnreadAnnouncements() = store.current.announcements.filterNot { it.isRead }
}

class MockDocumentRepository(private val store: DemoSessionStore) : DocumentRepository {
    override suspend fun getDocuments() = store.current.documents.sortedByDescending { it.date }
    override suspend fun getDocument(id: UUID) = getDocuments().findRequired { it.id == id }
    override suspend fun getDocumentsByCategory(category: DocumentCategory) = store.current.documents.filter { it.category == category }
    override suspend fun searchDocuments(query: String) = getDocuments().filter {
        it.title.contains(query, ignoreCase = true) || it.category.displayName.contains(query, ignoreCase = true)
    }
}

class MockNotificationRepository(private val store: DemoSessionStore) : NotificationRepository {
    override suspend fun getNotifications() = store.current.notifications.sortedByDescending { it.date }
    override suspend fun getNotification(id: UUID) = getNotifications().findRequired { it.id == id }
    override suspend fun markAsRead(id: UUID) = store.modify { session ->
        val original = session.notifications.findRequired { it.id == id }
        session.copy(notifications = session.notifications.replace(original, original.copy(isRead = true))) to Unit
    }
    override suspend fun markAllAsRead() = store.modify { session ->
        session.copy(notifications = session.notifications.map { it.copy(isRead = true) }) to Unit
    }
    override suspend fun getUnreadCount() = getUnreadNotifications().size
    override suspend fun getUnreadNotifications() = store.current.notifications.filterNot { it.isRead }
}

class MockCommunityRepository(private val store: DemoSessionStore) : CommunityRepository {
    override suspend fun getPosts() = store.current.posts.sortedByDescending { it.createdAt }
    override suspend fun getPost(id: UUID) = getPosts().findRequired { it.id == id }
    override suspend fun createPost(post: CommunityPost) = store.modify { it.copy(posts = listOf(post) + it.posts) to post }
    override suspend fun reportPost(id: UUID) = store.modify { session ->
        val original = session.posts.findRequired { it.id == id }
        session.copy(posts = session.posts.replace(original, original.copy(isReported = true))) to Unit
    }
    override suspend fun getPostsByCategory(category: CommunityCategory) = store.current.posts.filter { it.category == category }
}
