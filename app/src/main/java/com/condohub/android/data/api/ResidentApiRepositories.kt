package com.condohub.android.data.api

import com.condohub.android.domain.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.util.UUID

internal class ApiVisitorRepository(
    private val api: CondoApi,
    private val clock: Clock,
    private val currentUser: () -> User,
) : VisitorRepository {
    private val random = SecureRandom()

    override suspend fun getVisitors() = api.list("visitors", JsonObject::toVisitor)
    override suspend fun getVisitor(id: UUID) = api.record("visitors/$id", map = JsonObject::toVisitor)
    override suspend fun createVisitor(visitor: Visitor): Visitor {
        val body = buildJsonObject {
            putUnit(currentUser())
            putDetails(visitor)
            put("visitorType", visitor.visitorType.wireValue)
            put("accessCode", visitor.accessCode.ifBlank {
                val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
                buildString { repeat(6) { append(alphabet[random.nextInt(alphabet.length)]) } }
            })
        }
        return api.record("visitors", "POST", body, map = JsonObject::toVisitor)
    }
    override suspend fun updateVisitor(visitor: Visitor) = api.record(
        "visitors/${visitor.id}", "PATCH", buildJsonObject { putDetails(visitor) }, map = JsonObject::toVisitor,
    )
    override suspend fun cancelVisitor(id: UUID) = api.change("visitors/$id", "PATCH", statusBody("cancelled"))

    override suspend fun getUpcomingVisitors() = getVisitors().filter {
        it.arrivalDate >= clock.instant() && it.status != VisitorStatus.CANCELLED
    }
    override suspend fun getVisitorHistory() = getVisitors().filter {
        it.arrivalDate < clock.instant() || it.status == VisitorStatus.CANCELLED
    }

    private fun JsonObjectBuilder.putDetails(visitor: Visitor) {
        put("name", visitor.name)
        put("phone", visitor.phone)
        put("arrivalDate", visitor.arrivalDate.toString())
        put("expirationDate", visitor.expirationDate.toString())
        putNullable("vehicle", visitor.vehicle)
        putNullable("notes", visitor.notes)
    }
}

internal class ApiDeliveryRepository(
    private val api: CondoApi,
    private val clock: Clock,
    private val currentUser: () -> User,
) : DeliveryRepository {
    override suspend fun getDeliveries() = api.list("deliveries", JsonObject::toDelivery)
    override suspend fun getDelivery(id: UUID) = api.record("deliveries/$id", map = JsonObject::toDelivery)
    override suspend fun createDelivery(delivery: Delivery): Delivery =
        throw AppError.Validation("Somente a portaria pode registrar encomendas com os dados do destinatário.")
    override suspend fun markAsPickedUp(id: UUID): Delivery {
        if (currentUser().role == UserRole.RESIDENT) {
            throw AppError.Data("A portaria deve confirmar a retirada da encomenda.")
        }
        return api.record("deliveries/$id", "PATCH", buildJsonObject {
            putStatus("picked_up")
            put("pickupAt", clock.instant().toString())
        }, map = JsonObject::toDelivery)
    }
    override suspend fun getRecentDeliveries(): List<Delivery> {
        val weekAgo = clock.instant().atZone(clock.zone).minusWeeks(1).toInstant()
        return getDeliveries().filter { it.receivedAt >= weekAgo }
    }
}

internal class ApiPaymentRepository(
    private val api: CondoApi,
    private val clock: Clock,
    private val currentUser: () -> User,
) : PaymentRepository {
    private data class Simulation(val method: PaymentMethod, val time: Instant)
    private val simulations = mutableMapOf<Pair<UUID, UUID>, Simulation>()

    override suspend fun getPayments(): List<Payment> {
        val user = currentUser()
        return api.list("payments", JsonObject::toPayment).map { simulated(user, it) }
    }
    override suspend fun getPayment(id: UUID): Payment {
        val user = currentUser()
        return simulated(user, api.record("payments/$id", map = JsonObject::toPayment))
    }
    override suspend fun createPayment(payment: Payment) = api.record("payments", "POST", buildJsonObject {
        putUnit(currentUser())
        put("referenceMonth", payment.referenceMonth)
        put("amount", payment.amount)
        put("dueDate", payment.dueDate.toString())
        putNullable("paidDate", payment.paidDate?.toString())
        putStatus(payment.status.wireValue)
        putNullable("paymentMethod", payment.paymentMethod?.wireValue)
    }, map = JsonObject::toPayment)

    override suspend fun processPayment(id: UUID, method: PaymentMethod): Payment {
        val user = currentUser()
        val payment = api.record("payments/$id", map = JsonObject::toPayment)
        if (payment.status != PaymentStatus.PENDING && payment.status != PaymentStatus.OVERDUE) {
            throw AppError.Validation("Este pagamento não está em aberto.")
        }
        synchronized(simulations) {
            simulations[user.id to id] = Simulation(method, clock.instant())
        }
        return simulated(user, payment)
    }
    override suspend fun getOutstandingBalance() = PaymentsUseCase().getOutstandingBalance(getPayments())
    override suspend fun getPaymentHistory() = getPayments().filter { it.status == PaymentStatus.PAID }.sortedByDescending { it.paidDate }

    fun clearSimulations() = synchronized(simulations) { simulations.clear() }

    private fun simulated(user: User, payment: Payment): Payment {
        if (payment.status != PaymentStatus.PENDING && payment.status != PaymentStatus.OVERDUE) return payment
        val simulation = synchronized(simulations) { simulations[user.id to payment.id] } ?: return payment
        return payment.copy(status = PaymentStatus.PAID, paidDate = simulation.time, paymentMethod = simulation.method)
    }
}

internal class ApiReservationRepository(
    private val api: CondoApi,
    private val clock: Clock,
    private val currentUser: () -> User,
) : ReservationRepository {
    private fun decode(json: JsonObject) = json.toReservation(clock.zone)
    override suspend fun getReservations() = api.list("reservations", ::decode)
    override suspend fun getReservation(id: UUID) = api.record("reservations/$id", map = ::decode)
    override suspend fun createReservation(reservation: Reservation): Reservation {
        if (!checkAvailability(reservation.area, reservation.date, reservation.startTime, reservation.endTime)) {
            throw AppError.Validation("O horário selecionado não está disponível.")
        }
        val user = currentUser()
        return api.record("reservations", "POST", buildJsonObject {
            putUnit(user)
            put("area", reservation.area.wireValue)
            put("date", reservation.date.atZone(clock.zone).toLocalDate().toString())
            put("startTime", reservation.startTime)
            put("endTime", reservation.endTime)
            put("numberOfPeople", 1)
            if (user.role != UserRole.RESIDENT) {
                put("residentName", user.name)
                put("reservationCode", UUID.randomUUID().toString())
                put("fee", reservation.area.fee)
            }
        }, map = ::decode)
    }
    override suspend fun cancelReservation(id: UUID) = api.change("reservations/$id", "PATCH", statusBody("cancelled"))
    override suspend fun getUpcomingReservations() = ReservationSchedule.upcoming(getReservations(), clock.instant(), clock.zone)
    override suspend fun checkAvailability(area: ReservationArea, date: Instant, startTime: String, endTime: String) =
        ReservationSchedule.isAvailable(getReservations(), area, date, startTime, endTime, clock)
}

internal class ApiMaintenanceRepository(
    private val api: CondoApi,
    private val currentUser: () -> User,
) : MaintenanceRepository {
    override suspend fun getMaintenanceRequests() = api.list("maintenance", JsonObject::toMaintenance)
    override suspend fun getMaintenanceRequest(id: UUID) = api.record("maintenance/$id", map = JsonObject::toMaintenance)
    override suspend fun createMaintenanceRequest(request: MaintenanceRequest): MaintenanceRequest {
        val user = currentUser()
        return api.record("maintenance", "POST", buildJsonObject {
            putUnit(user)
            putDetails(request)
            put("category", request.category.wireValue)
            put("priority", request.priority.wireValue)
            if (user.role != UserRole.RESIDENT) put("requesterName", user.name)
        }, map = JsonObject::toMaintenance)
    }
    override suspend fun updateMaintenanceRequest(request: MaintenanceRequest) = api.record(
        "maintenance/${request.id}", "PATCH", buildJsonObject { putDetails(request) }, map = JsonObject::toMaintenance,
    )
    override suspend fun cancelMaintenanceRequest(id: UUID) = api.change("maintenance/$id", "PATCH", statusBody("cancelled"))
    override suspend fun getActiveRequests() = getMaintenanceRequests().filter {
        it.status != MaintenanceStatus.COMPLETED && it.status != MaintenanceStatus.CANCELLED
    }

    private fun JsonObjectBuilder.putDetails(request: MaintenanceRequest) {
        put("title", request.title)
        put("requestDescription", request.requestDescription)
        putStrings("photos", request.photos)
    }
}
