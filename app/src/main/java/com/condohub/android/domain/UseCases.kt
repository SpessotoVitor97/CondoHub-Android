package com.condohub.android.domain

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

class VisitorsUseCase(private val clock: Clock = Clock.systemDefaultZone()) {
    fun getUpcomingVisitors(visitors: List<Visitor>): List<Visitor> {
        val now = clock.instant()
        return visitors.filter { it.arrivalDate >= now && it.status != VisitorStatus.CANCELLED }.sortedBy { it.arrivalDate }
    }

    fun getActiveVisitors(visitors: List<Visitor>): List<Visitor> {
        val now = clock.instant()
        return visitors.filter {
            it.arrivalDate <= now && it.expirationDate >= now && it.status == VisitorStatus.ACTIVE
        }.sortedBy { it.arrivalDate }
    }

    fun getVisitorStatusMessage(visitor: Visitor) = when (visitor.status) {
        VisitorStatus.PENDING -> "Visitante pendente de aprovação"
        VisitorStatus.ACTIVE -> "Visitante ativo no condomínio"
        VisitorStatus.COMPLETED -> "Visita concluída"
        VisitorStatus.CANCELLED -> "Visita cancelada"
    }

    fun canAddNewVisitor(visitors: List<Visitor>) = getActiveVisitors(visitors).size < 5
}

class DeliveriesUseCase(private val zone: ZoneId = ZoneId.systemDefault()) {
    fun getPendingDeliveries(deliveries: List<Delivery>) = deliveries.filter { it.status != DeliveryStatus.PICKED_UP }
    fun getDeliveriesByDate(deliveries: List<Delivery>, date: Instant) =
        deliveries.filter { it.receivedAt.atZone(zone).toLocalDate() == date.atZone(zone).toLocalDate() }

    fun getDeliveryStatusMessage(delivery: Delivery) = when (delivery.status) {
        DeliveryStatus.EXPECTED -> "Aguardando chegada"
        DeliveryStatus.RECEIVED -> "Recebido na portaria"
        DeliveryStatus.READY_FOR_PICKUP -> "Pronto para retirada"
        DeliveryStatus.PICKED_UP -> "Retirado"
    }
}

class MaintenanceUseCase {
    fun getActiveRequests(requests: List<MaintenanceRequest>) =
        requests.filter { it.isActive }.sortedByDescending { it.createdAt }
    fun getUrgentRequests(requests: List<MaintenanceRequest>) =
        requests.filter { it.isActive && it.priority in setOf(MaintenancePriority.HIGH, MaintenancePriority.URGENT) }
    fun getMaintenanceStatusMessage(request: MaintenanceRequest) = request.status.displayName
    fun canCreateNewRequest(requests: List<MaintenanceRequest>) = getActiveRequests(requests).size < 3

    private val MaintenanceRequest.isActive
        get() = status != MaintenanceStatus.COMPLETED && status != MaintenanceStatus.CANCELLED
}

class PaymentsUseCase {
    fun getOutstandingBalance(payments: List<Payment>) = payments.filter(::canProcessPayment).sumOf { it.amount }
    fun getPendingPayments(payments: List<Payment>) = payments.filter { it.status == PaymentStatus.PENDING }.sortedBy { it.dueDate }
    fun getOverduePayments(payments: List<Payment>) = payments.filter { it.status == PaymentStatus.OVERDUE }.sortedBy { it.dueDate }
    fun canProcessPayment(payment: Payment) = payment.status == PaymentStatus.PENDING || payment.status == PaymentStatus.OVERDUE
    fun getPaymentStatusMessage(payment: Payment) = when (payment.status) {
        PaymentStatus.PENDING -> "Pagamento pendente"
        PaymentStatus.PAID -> "Pagamento realizado"
        PaymentStatus.OVERDUE -> "Pagamento atrasado"
        PaymentStatus.CANCELLED -> "Pagamento cancelado"
    }
}

class ReservationsUseCase(private val clock: Clock = Clock.systemDefaultZone()) {
    fun getUpcomingReservations(reservations: List<Reservation>) = ReservationSchedule.upcoming(reservations, clock.instant(), clock.zone)
    fun getReservationHistory(reservations: List<Reservation>) = ReservationSchedule.history(reservations, clock.instant(), clock.zone)

    fun getAvailableTimeSlots(area: ReservationArea): List<String> =
        openingMinutes(area).step(30).map { String.format(Locale.ROOT, "%02d:%02d", it / 60, it % 60) }

    fun isTimeSlotAvailable(area: ReservationArea, time: String): Boolean =
        ReservationSchedule.minutesSinceMidnight(time)?.let { it in openingMinutes(area) } ?: false

    private fun openingMinutes(area: ReservationArea): IntRange {
        val (start, end) = area.openingHours.split(" - ")
        return checkNotNull(ReservationSchedule.minutesSinceMidnight(start)) until
            checkNotNull(ReservationSchedule.minutesSinceMidnight(end))
    }

    fun getReservationStatusMessage(reservation: Reservation) = when (reservation.status) {
        ReservationStatus.PENDING -> "Pendente de aprovação"
        ReservationStatus.CONFIRMED -> "Reserva confirmada"
        ReservationStatus.CANCELLED -> "Reserva cancelada"
        ReservationStatus.COMPLETED -> "Reserva concluída"
    }
}

enum class UpcomingKind { VISITOR, RESERVATION, MAINTENANCE }

data class UpcomingItem(val id: UUID, val title: String, val date: Instant, val kind: UpcomingKind)

class HomeUseCase(private val clock: Clock = Clock.systemDefaultZone()) {
    fun getGreeting(user: User?): String {
        val name = user?.name ?: return "Olá"
        return when (clock.instant().atZone(clock.zone).hour) {
            in 0..11 -> "Bom dia, $name"
            in 12..17 -> "Boa tarde, $name"
            else -> "Boa noite, $name"
        }
    }

    fun getOutstandingBalance(payments: List<Payment>) = PaymentsUseCase().getOutstandingBalance(payments)
    fun getActiveMaintenanceCount(requests: List<MaintenanceRequest>) = MaintenanceUseCase().getActiveRequests(requests).size
    fun getUnreadNotificationCount(notifications: List<AppNotification>) = notifications.count { !it.isRead }
    fun getImportantAnnouncement(announcements: List<Announcement>) = announcements.firstOrNull { it.category == AnnouncementCategory.IMPORTANT }
    fun getRecentDeliveries(deliveries: List<Delivery>) =
        DeliveriesUseCase(clock.zone).getPendingDeliveries(deliveries).sortedByDescending { it.receivedAt }

    fun getUpcomingItems(visitors: List<Visitor>, reservations: List<Reservation>, maintenanceRequests: List<MaintenanceRequest>) =
        buildList {
            visitors.take(2).forEach { add(UpcomingItem(it.id, it.name, it.arrivalDate, UpcomingKind.VISITOR)) }
            reservations.take(2).forEach { add(UpcomingItem(it.id, it.area.displayName, it.startDate(clock.zone), UpcomingKind.RESERVATION)) }
            maintenanceRequests.firstOrNull()?.let { request ->
                request.scheduledAt?.let { add(UpcomingItem(request.id, request.title, it, UpcomingKind.MAINTENANCE)) }
            }
        }.sortedBy { it.date }

    fun getRecentAnnouncements(announcements: List<Announcement>) =
        announcements.filterNot { it.isRead }.sortedByDescending { it.createdAt }
}
