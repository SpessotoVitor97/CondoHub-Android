package com.condohub.android.data.api

import com.condohub.android.domain.*
import kotlinx.serialization.json.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

internal fun JsonObject.string(key: String) = requireNotNull(get(key)?.jsonPrimitive?.takeIf { it.isString }).content
internal fun JsonObject.optional(key: String) = get(key)?.jsonPrimitive?.contentOrNull
internal fun JsonObject.id(key: String = "id"): UUID = UUID.fromString(string(key))
internal fun JsonObject.instant(key: String): Instant = Instant.parse(string(key))
internal fun JsonObject.optionalInstant(key: String): Instant? = optional(key)?.let(Instant::parse)
internal fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int
internal fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.double
internal fun JsonObject.flag(key: String) = getValue(key).jsonPrimitive.boolean
internal fun JsonObject.array(key: String) = getValue(key).jsonArray
internal fun JsonObject.strings(key: String) = array(key).map { it.jsonPrimitive.content }
internal inline fun <reified T : Enum<T>> JsonObject.enum(key: String): T = wireEnum(string(key))
internal inline fun <reified T : Enum<T>> wireEnum(value: String): T =
    requireNotNull(enumValues<T>().firstOrNull { it.name.lowercase() == value })

internal fun JsonObject.toVisitor() = Visitor(
    id(), string("name"), string("phone"), instant("arrivalDate"), instant("expirationDate"),
    optional("vehicle"), string("accessCode"), enum("status"), enum("visitorType"), optional("notes"),
    optional("apartmentId")?.let(UUID::fromString),
)

internal fun JsonObject.toDelivery() = Delivery(
    id(), string("company"), string("trackingNumber"), instant("receivedAt"), enum("status"),
    optionalInstant("pickupAt"),
)

internal fun JsonObject.toPayment() = Payment(
    id(), string("referenceMonth"), number("amount"), instant("dueDate"), optionalInstant("paidDate"),
    enum("status"), optional("paymentMethod")?.let { wireEnum<PaymentMethod>(it) },
)

internal fun JsonObject.toReservation(zone: ZoneId) = Reservation(
    id(), enum("area"), LocalDate.parse(string("date")).atStartOfDay(zone).toInstant(),
    string("startTime"), string("endTime"), enum("status"), string("reservationCode"), number("fee"),
    optional("apartmentId")?.let(UUID::fromString),
)

internal fun JsonObject.toMaintenance() = MaintenanceRequest(
    id(), enum("category"), string("title"), string("requestDescription"), enum("priority"),
    instant("createdAt"), optionalInstant("scheduledAt"), enum("status"), strings("photos"), optional("staffComment"),
    optional("apartmentId")?.let(UUID::fromString),
)

internal fun JsonObject.toAnnouncement() = Announcement(
    id(), string("title"), string("body"), enum("category"), instant("createdAt"), flag("isRead"),
    strings("attachments"),
)

internal fun JsonObject.toNotification() = AppNotification(
    id(), string("title"), string("body"), instant("date"), enum("type"), flag("isRead"),
)

internal fun JsonObject.toDocument() = Document(
    id(), string("title"), enum("category"), instant("date"), string("fileType"), int("fileSize"),
    optional("fileUrl"),
)

internal fun JsonObject.toPost() = CommunityPost(
    id(), string("title"), string("body"), enum("category"), string("authorName"), string("authorApartment"),
    instant("createdAt"), flag("isReported"), optional("imageUrl"),
    optional("apartmentId")?.let(UUID::fromString),
)

internal fun JsonObject.toUser() = User(
    id(), string("name"), string("email"), string("phone"), enum("role"), optional("avatar"),
    optional("apartmentId")?.let(UUID::fromString), flag("isFaceIDEnabled"),
)

internal fun JsonObject.toApartment() = Apartment(
    id(), string("number"), string("building"), int("floor"), strings("parkingSpaces"), optional("storageUnit"),
    array("householdMembers").map {
        with(it.jsonObject) { HouseholdMember(id(), string("name"), string("relationship"), id("apartmentId")) }
    },
    array("pets").map {
        with(it.jsonObject) { Pet(id(), string("name"), string("species"), id("apartmentId")) }
    },
    array("vehicles").map {
        with(it.jsonObject) {
            Vehicle(id(), string("licensePlate"), string("model"), string("color"), optional("parkingSpace"), id("apartmentId"))
        }
    },
)

internal fun JsonObjectBuilder.putNullable(key: String, value: String?) = put(key, value?.let(::JsonPrimitive) ?: JsonNull)
internal fun JsonObjectBuilder.putStrings(key: String, value: List<String>) = putJsonArray(key) { value.forEach { add(it) } }
internal fun JsonObjectBuilder.putUnit(user: User, apartmentId: UUID?) {
    if (user.role != UserRole.RESIDENT) {
        val unit = apartmentId ?: throw AppError.Validation("Selecione o apartamento vinculado a este registro.")
        put("apartmentId", unit.toString())
    }
}
internal fun JsonObjectBuilder.putStatus(status: String) = put("status", status)
internal fun statusBody(status: String) = buildJsonObject { putStatus(status) }

internal fun User.summaryPath(resource: String): String? = if (role == UserRole.RESIDENT) {
    "$resource/summary"
} else {
    apartmentId?.let { "$resource/summary?apartmentId=$it" }
}
