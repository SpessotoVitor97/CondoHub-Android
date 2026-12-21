package com.condohub.android.domain

import java.time.Instant
import java.util.UUID

interface AnnouncementRepository {
    suspend fun getAnnouncements(): List<Announcement>
    suspend fun getAnnouncement(id: UUID): Announcement
    suspend fun markAsRead(id: UUID)
    suspend fun getUnreadAnnouncements(): List<Announcement>
}

interface ApartmentRepository {
    suspend fun getApartment(id: UUID): Apartment
    suspend fun getApartmentByUser(userId: UUID): Apartment
    suspend fun updateApartment(apartment: Apartment): Apartment
}

interface CommunityRepository {
    suspend fun getPosts(): List<CommunityPost>
    suspend fun getPost(id: UUID): CommunityPost
    suspend fun createPost(post: CommunityPost): CommunityPost
    suspend fun reportPost(id: UUID)
    suspend fun getPostsByCategory(category: CommunityCategory): List<CommunityPost>
}

interface DeliveryRepository {
    suspend fun getDeliveries(): List<Delivery>
    suspend fun getDelivery(id: UUID): Delivery
    suspend fun createDelivery(delivery: Delivery): Delivery
    suspend fun markAsPickedUp(id: UUID): Delivery
    suspend fun getRecentDeliveries(): List<Delivery>
}

interface DocumentRepository {
    suspend fun getDocuments(): List<Document>
    suspend fun getDocument(id: UUID): Document
    suspend fun getDocumentsByCategory(category: DocumentCategory): List<Document>
    suspend fun searchDocuments(query: String): List<Document>
}

interface MaintenanceRepository {
    suspend fun getMaintenanceRequests(): List<MaintenanceRequest>
    suspend fun getMaintenanceRequest(id: UUID): MaintenanceRequest
    suspend fun createMaintenanceRequest(request: MaintenanceRequest): MaintenanceRequest
    suspend fun updateMaintenanceRequest(request: MaintenanceRequest): MaintenanceRequest
    suspend fun cancelMaintenanceRequest(id: UUID)
    suspend fun getActiveRequests(): List<MaintenanceRequest>
}

interface NotificationRepository {
    suspend fun getNotifications(): List<AppNotification>
    suspend fun getNotification(id: UUID): AppNotification
    suspend fun markAsRead(id: UUID)
    suspend fun markAllAsRead()
    suspend fun getUnreadCount(): Int
    suspend fun getUnreadNotifications(): List<AppNotification>
}

interface PaymentRepository {
    suspend fun getPayments(): List<Payment>
    suspend fun getPayment(id: UUID): Payment
    suspend fun createPayment(payment: Payment): Payment
    suspend fun processPayment(id: UUID, method: PaymentMethod): Payment
    suspend fun getOutstandingBalance(): Double
    suspend fun getPaymentHistory(): List<Payment>
}

interface ReservationRepository {
    suspend fun getReservations(): List<Reservation>
    suspend fun getReservation(id: UUID): Reservation
    suspend fun createReservation(reservation: Reservation): Reservation
    suspend fun cancelReservation(id: UUID)
    suspend fun getUpcomingReservations(): List<Reservation>
    suspend fun getBookedSlots(area: ReservationArea, date: Instant, zone: java.time.ZoneId): List<ReservationBookedSlot> =
        ReservationSchedule.bookedSlots(getReservations(), area, date, zone)
    suspend fun checkAvailability(area: ReservationArea, date: Instant, startTime: String, endTime: String): Boolean
}

interface UserRepository {
    suspend fun getCurrentUser(): User
    suspend fun signIn(email: String, password: String): User
    suspend fun signOut()
    suspend fun updateProfile(user: User): User
    suspend fun enableFaceID(user: User): User
    suspend fun setPIN(user: User, pin: String): User
}

interface VisitorRepository {
    suspend fun getVisitors(): List<Visitor>
    suspend fun getVisitor(id: UUID): Visitor
    suspend fun createVisitor(visitor: Visitor): Visitor
    suspend fun updateVisitor(visitor: Visitor): Visitor
    suspend fun cancelVisitor(id: UUID)
    suspend fun getUpcomingVisitors(): List<Visitor>
    suspend fun getVisitorHistory(): List<Visitor>
}
