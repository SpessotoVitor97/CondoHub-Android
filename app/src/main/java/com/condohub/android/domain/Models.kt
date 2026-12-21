package com.condohub.android.domain

import java.time.Instant
import java.util.UUID

data class Payment(
    val id: UUID = UUID.randomUUID(),
    val referenceMonth: String,
    val amount: Double,
    val dueDate: Instant,
    val paidDate: Instant? = null,
    val status: PaymentStatus,
    val paymentMethod: PaymentMethod? = null,
)

data class Document(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val category: DocumentCategory,
    val date: Instant,
    val fileType: String,
    val fileSize: Int,
    val fileUrl: String? = null,
)

data class Delivery(
    val id: UUID = UUID.randomUUID(),
    val company: String,
    val trackingNumber: String,
    val receivedAt: Instant,
    val status: DeliveryStatus,
    val pickupAt: Instant? = null,
)

data class Announcement(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val body: String,
    val category: AnnouncementCategory,
    val createdAt: Instant,
    val isRead: Boolean = false,
    val attachments: List<String> = emptyList(),
)

data class Message(
    val id: UUID = UUID.randomUUID(),
    val text: String,
    val isFromUser: Boolean = false,
    val timestamp: Instant,
    val imageUrl: String? = null,
    val documentUrl: String? = null,
)

data class HouseholdMember(
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val relationship: String,
    val apartmentId: UUID? = null,
)

data class CommunityPost(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val body: String,
    val category: CommunityCategory,
    val authorName: String,
    val authorApartment: String,
    val createdAt: Instant,
    val isReported: Boolean = false,
    val imageUrl: String? = null,
    val apartmentId: UUID? = null,
)

data class User(
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val email: String,
    val phone: String,
    val role: UserRole,
    val avatar: String? = null,
    val apartmentId: UUID? = null,
    val isFaceIDEnabled: Boolean = false,
    val pin: String? = null,
)

data class Reservation(
    val id: UUID = UUID.randomUUID(),
    val area: ReservationArea,
    val date: Instant,
    val startTime: String,
    val endTime: String,
    val status: ReservationStatus,
    val reservationCode: String,
    val fee: Double,
    val apartmentId: UUID? = null,
)

data class Visitor(
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val phone: String,
    val arrivalDate: Instant,
    val expirationDate: Instant,
    val vehicle: String? = null,
    val accessCode: String,
    val status: VisitorStatus,
    val visitorType: VisitorType,
    val notes: String? = null,
    val apartmentId: UUID? = null,
)

data class Vehicle(
    val id: UUID = UUID.randomUUID(),
    val licensePlate: String,
    val model: String,
    val color: String,
    val parkingSpace: String? = null,
    val apartmentId: UUID? = null,
)

data class MaintenanceRequest(
    val id: UUID = UUID.randomUUID(),
    val category: MaintenanceCategory,
    val title: String,
    val requestDescription: String,
    val priority: MaintenancePriority,
    val createdAt: Instant,
    val scheduledAt: Instant? = null,
    val status: MaintenanceStatus,
    val photos: List<String> = emptyList(),
    val staffComment: String? = null,
    val apartmentId: UUID? = null,
)

data class Pet(
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val species: String,
    val apartmentId: UUID? = null,
)

data class AppNotification(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val body: String,
    val date: Instant,
    val type: NotificationType,
    val isRead: Boolean = false,
)

data class Apartment(
    val id: UUID = UUID.randomUUID(),
    val number: String,
    val building: String,
    val floor: Int,
    val parkingSpaces: List<String> = emptyList(),
    val storageUnit: String? = null,
    val householdMembers: List<HouseholdMember>? = null,
    val pets: List<Pet>? = null,
    val vehicles: List<Vehicle>? = null,
)

enum class PaymentStatus(val wireValue: String, val displayName: String) {
    PENDING("pending", "Pendente"),
    PAID("paid", "Pago"),
    OVERDUE("overdue", "Atrasado"),
    CANCELLED("cancelled", "Cancelado"),
}

enum class PaymentMethod(val wireValue: String, val displayName: String) {
    PIX("pix", "Pix"),
    CREDIT_CARD("credit_card", "Cartão de crédito"),
    BANK_SLIP("bank_slip", "Boleto"),
}

enum class DocumentCategory(val wireValue: String, val displayName: String) {
    RULES("rules", "Regras do condomínio"),
    MEETING_MINUTES("meeting_minutes", "Atas de reunião"),
    FINANCIAL_REPORTS("financial_reports", "Relatórios financeiros"),
    REGULATIONS("regulations", "Regulamentos"),
    NOTICES("notices", "Avisos"),
    CONTRACTS("contracts", "Contratos"),
    FORMS("forms", "Formulários"),
}

enum class DeliveryStatus(val wireValue: String, val displayName: String) {
    EXPECTED("expected", "Esperado"),
    RECEIVED("received", "Recebido"),
    READY_FOR_PICKUP("ready_for_pickup", "Pronto para retirada"),
    PICKED_UP("picked_up", "Retirado"),
}

enum class AnnouncementCategory(val wireValue: String, val displayName: String) {
    IMPORTANT("important", "Importante"),
    MAINTENANCE("maintenance", "Manutenção"),
    COMMUNITY("community", "Comunidade"),
    GENERAL("general", "Geral"),
}

enum class CommunityCategory(val wireValue: String, val displayName: String) {
    FOR_SALE("for_sale", "Venda"),
    LOST_AND_FOUND("lost_and_found", "Achados e perdidos"),
    RECOMMENDATIONS("recommendations", "Recomendações"),
    GENERAL("general", "Geral"),
}

enum class UserRole(val wireValue: String, val displayName: String) {
    RESIDENT("resident", "Morador"),
    STAFF("staff", "Funcionário"),
    ADMINISTRATOR("administrator", "Administrador"),
}

enum class ReservationArea(val wireValue: String, val displayName: String, val capacity: Int, val openingHours: String, val fee: Double) {
    PARTY_ROOM("party_room", "Salão de festas", 50, "09:00 - 23:00", 150.0),
    BBQ_AREA("bbq_area", "Área de churrasco", 30, "10:00 - 22:00", 100.0),
    POOL("pool", "Piscina", 20, "06:00 - 22:00", 0.0),
    GYM("gym", "Academia", 15, "05:00 - 23:00", 0.0),
    MEETING_ROOM("meeting_room", "Sala de reunião", 10, "08:00 - 20:00", 50.0),
    SPORTS_COURT("sports_court", "Quadra esportiva", 20, "07:00 - 22:00", 80.0),
    COWORKING("coworking", "Coworking", 25, "08:00 - 20:00", 0.0),
}

enum class ReservationStatus(val wireValue: String, val displayName: String) {
    PENDING("pending", "Pendente"),
    CONFIRMED("confirmed", "Confirmado"),
    CANCELLED("cancelled", "Cancelado"),
    COMPLETED("completed", "Concluído"),
}

enum class VisitorStatus(val wireValue: String, val displayName: String) {
    PENDING("pending", "Pendente"),
    ACTIVE("active", "Ativo"),
    COMPLETED("completed", "Concluído"),
    CANCELLED("cancelled", "Cancelado"),
}

enum class VisitorType(val wireValue: String, val displayName: String) {
    GUEST("guest", "Convidado"),
    DELIVERY("delivery", "Entrega"),
    SERVICE("service", "Serviço"),
    FAMILY("family", "Família"),
}

enum class MaintenanceCategory(val wireValue: String, val displayName: String) {
    PLUMBING("plumbing", "Hidráulica"),
    ELECTRICAL("electrical", "Elétrica"),
    AIR_CONDITIONING("air_conditioning", "Ar condicionado"),
    ELEVATOR("elevator", "Elevador"),
    COMMON_AREA("common_area", "Área comum"),
    SECURITY("security", "Segurança"),
    OTHER("other", "Outro"),
}

enum class MaintenancePriority(val wireValue: String, val displayName: String) {
    LOW("low", "Baixa"),
    MEDIUM("medium", "Média"),
    HIGH("high", "Alta"),
    URGENT("urgent", "Urgente"),
}

enum class MaintenanceStatus(val wireValue: String, val displayName: String) {
    REPORTED("reported", "Reportado"),
    UNDER_REVIEW("under_review", "Em análise"),
    SCHEDULED("scheduled", "Agendado"),
    IN_PROGRESS("in_progress", "Em andamento"),
    COMPLETED("completed", "Concluído"),
    CANCELLED("cancelled", "Cancelado"),
}

enum class NotificationType(val wireValue: String, val displayName: String) {
    DELIVERY("delivery", "Entrega"),
    MAINTENANCE("maintenance", "Manutenção"),
    RESERVATION("reservation", "Reserva"),
    ANNOUNCEMENT("announcement", "Anúncio"),
    VISITOR("visitor", "Visitante"),
    PAYMENT("payment", "Pagamento"),
    GENERAL("general", "Geral"),
}
