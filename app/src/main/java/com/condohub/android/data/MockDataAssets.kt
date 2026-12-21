package com.condohub.android.data

import com.condohub.android.domain.*
import com.condohub.android.util.DemoDateParser.parseOptional
import com.condohub.android.util.DemoDateParser.parseRequired
import com.condohub.android.util.DemoDateParser.timeString
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PaymentDTO(
    val id: String,
    val referenceMonth: String,
    val amount: Double,
    val dueDate: String,
    val paidDate: String? = null,
    val status: String,
    val paymentMethod: String? = null,
) {
    fun toModel(): Payment = Payment(UUID.fromString(id), referenceMonth, amount, parseRequired(dueDate), parseOptional(paidDate),
            PaymentStatus.entries.first { it.wireValue == status },
            paymentMethod?.let { value -> PaymentMethod.entries.first { it.wireValue == value } })
}

@Serializable
data class DeliveryDTO(
    val id: String,
    val recipientName: String,
    val packageType: String,
    val deliveryDate: String,
    val status: String,
    val carrier: String,
    val trackingNumber: String,
    val notes: String? = null,
) {
    fun toModel(): Delivery = run {
        val date = parseRequired(deliveryDate)
        val pickedUp = status.equals("delivered", ignoreCase = true)
        Delivery(UUID.fromString(id), carrier, trackingNumber, date,
            if (pickedUp) DeliveryStatus.PICKED_UP else DeliveryStatus.RECEIVED, date.takeIf { pickedUp })
    }
}

@Serializable
data class UserDTO(
    val id: String,
    val name: String,
    val email: String,
    val phone: String,
    val apartmentId: String,
    val isVerified: Boolean,
    val profilePicture: String? = null,
) {
    fun toModel(): User = User(UUID.fromString(id), name, email, phone, UserRole.RESIDENT, profilePicture, runCatching { UUID.fromString(apartmentId) }.getOrNull())
}

@Serializable
data class ReservationDTO(
    val id: String,
    val facilityName: String,
    val reservationDate: String,
    val endTime: String,
    val status: String,
    val numberOfPeople: Int,
    val residentName: String,
    val notes: String? = null,
) {
    fun toModel(): Reservation = run {
        val date = parseRequired(reservationDate)
        val area = when (facilityName.lowercase()) {
            "tennis court", "sports court" -> ReservationArea.SPORTS_COURT
            "gym" -> ReservationArea.GYM
            "party room" -> ReservationArea.PARTY_ROOM
            else -> ReservationArea.POOL
        }
        Reservation(UUID.fromString(id), area, date, timeString(date), timeString(parseRequired(endTime)),
            ReservationStatus.entries.firstOrNull { it.wireValue == status.lowercase() } ?: ReservationStatus.PENDING,
            "", area.fee)
    }
}

@Serializable
data class VisitorDTO(
    val id: String,
    val name: String,
    val phone: String,
    val arrivalDate: String,
    val expirationDate: String,
    val vehicle: String? = null,
    val accessCode: String,
    val status: String,
    val visitorType: String,
    val notes: String? = null,
) {
    fun toModel(): Visitor = Visitor(UUID.fromString(id), name, phone, parseRequired(arrivalDate), parseRequired(expirationDate), vehicle,
            accessCode, VisitorStatus.entries.first { it.wireValue == status },
            VisitorType.entries.first { it.wireValue == visitorType }, notes)
}

@Serializable
data class MaintenanceRequestDTO(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val priority: String,
    val status: String,
    val requestDate: String,
    val scheduledDate: String? = null,
    val completedDate: String? = null,
    val requesterName: String,
    val unitNumber: String,
    val photos: List<String>,
    val notes: String? = null,
) {
    fun toModel(): MaintenanceRequest = run {
        parseOptional(completedDate)
        val mappedCategory = when (category.lowercase()) {
            "plumbing" -> MaintenanceCategory.PLUMBING
            "carpentry" -> MaintenanceCategory.COMMON_AREA
            "locksmith" -> MaintenanceCategory.SECURITY
            else -> MaintenanceCategory.ELECTRICAL
        }
        val mappedStatus = when (status.lowercase()) {
            "in_progress" -> MaintenanceStatus.IN_PROGRESS
            "completed" -> MaintenanceStatus.COMPLETED
            else -> MaintenanceStatus.REPORTED
        }
        MaintenanceRequest(UUID.fromString(id), mappedCategory, title, description,
            MaintenancePriority.entries.firstOrNull { it.wireValue == priority.lowercase() } ?: MaintenancePriority.MEDIUM,
            parseRequired(requestDate), parseOptional(scheduledDate), mappedStatus, photos, notes)
    }
}

class MockDataAssets(private val readAsset: (String) -> String) {
    fun users(): List<User> = decode<UserDTO>("users").map { it.toModel() }
    fun visitors(): List<Visitor> = decode<VisitorDTO>("visitors").map { it.toModel() }
    fun deliveries(): List<Delivery> = decode<DeliveryDTO>("deliveries").map { it.toModel() }
    fun maintenance(): List<MaintenanceRequest> = decode<MaintenanceRequestDTO>("maintenance").map { it.toModel() }
    fun payments(): List<Payment> = decode<PaymentDTO>("payments").map { it.toModel() }
    fun reservations(): List<Reservation> = decode<ReservationDTO>("reservations").map { it.toModel() }

    private inline fun <reified T> decode(name: String): List<T> =
        json.decodeFromString(readAsset("mockdata/$name.json"))

    private val json = Json { ignoreUnknownKeys = true }
}
