package com.condohub.android.data.api

import com.condohub.android.domain.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.UUID

internal class ApiApartmentRepository(
    private val api: CondoApi,
    private val currentUser: () -> User,
) : ApartmentRepository {
    suspend fun getApartments() = api.list("apartments", JsonObject::toApartment)

    suspend fun searchApartments(query: String = ""): List<Apartment> {
        val trimmed = query.trim()
        val path = if (trimmed.isEmpty()) {
            "apartments/search"
        } else {
            val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name()).replace("+", "%20")
            "apartments/search?q=$encoded"
        }
        return api.list(path, JsonObject::toApartment)
    }

    override suspend fun getApartment(id: UUID) = api.record("apartments/$id", map = JsonObject::toApartment)

    override suspend fun getApartmentByUser(userId: UUID): Apartment {
        val current = currentUser()
        val user = if (current.id == userId) current else api.record("users/$userId", map = JsonObject::toUser)
        return getApartment(user.apartmentId ?: throw AppError.Data("Nenhum apartamento vinculado à conta."))
    }

    override suspend fun updateApartment(apartment: Apartment) = api.record(
        "apartments/${apartment.id}", "PATCH", buildJsonObject {
            put("number", apartment.number)
            put("building", apartment.building)
            put("floor", apartment.floor)
            putStrings("parkingSpaces", apartment.parkingSpaces)
            putNullable("storageUnit", apartment.storageUnit)
        }, map = JsonObject::toApartment,
    )
}

internal class ApiAnnouncementRepository(private val api: CondoApi) : AnnouncementRepository {
    override suspend fun getAnnouncements() = api.list("announcements", JsonObject::toAnnouncement).sortedByDescending { it.createdAt }
    override suspend fun getAnnouncement(id: UUID) = api.record("announcements/$id", map = JsonObject::toAnnouncement)
    override suspend fun markAsRead(id: UUID) = api.change("announcements/$id/read", "PUT")
    override suspend fun getUnreadAnnouncements() = getAnnouncements().filterNot { it.isRead }
}

internal class ApiDocumentRepository(private val api: CondoApi) : DocumentRepository {
    override suspend fun getDocuments() = api.list("documents", JsonObject::toDocument).sortedByDescending { it.date }
    override suspend fun getDocument(id: UUID) = api.record("documents/$id", map = JsonObject::toDocument)
    override suspend fun getDocumentsByCategory(category: DocumentCategory) = getDocuments().filter { it.category == category }
    override suspend fun searchDocuments(query: String) = getDocuments().filter {
        it.title.contains(query, ignoreCase = true) || it.category.displayName.contains(query, ignoreCase = true)
    }
}

internal class ApiNotificationRepository(private val api: CondoApi) : NotificationRepository {
    override suspend fun getNotifications() = api.list("notifications", JsonObject::toNotification).sortedByDescending { it.date }
    override suspend fun getNotification(id: UUID) = api.record("notifications/$id", map = JsonObject::toNotification)
    override suspend fun markAsRead(id: UUID) = api.change("notifications/$id", "PATCH", buildJsonObject { put("isRead", true) })
    override suspend fun markAllAsRead() = getUnreadNotifications().forEach { markAsRead(it.id) }
    override suspend fun getUnreadCount() = getUnreadNotifications().size
    override suspend fun getUnreadNotifications() = getNotifications().filterNot { it.isRead }
}

internal class ApiCommunityRepository(
    private val api: CondoApi,
    private val currentUser: () -> User,
) : CommunityRepository {
    override suspend fun getPosts() = api.list("community-posts", JsonObject::toPost).sortedByDescending { it.createdAt }
    override suspend fun getPost(id: UUID) = api.record("community-posts/$id", map = JsonObject::toPost)
    override suspend fun createPost(post: CommunityPost): CommunityPost {
        val user = currentUser()
        return api.record("community-posts", "POST", buildJsonObject {
            putUnit(user, post.apartmentId)
            put("title", post.title)
            put("body", post.body)
            put("category", post.category.wireValue)
            putNullable("imageUrl", post.imageUrl)
            if (user.role != UserRole.RESIDENT) {
                put("authorName", user.name)
                put("authorApartment", post.authorApartment)
            }
        }, map = JsonObject::toPost)
    }
    override suspend fun reportPost(id: UUID) = api.change("community-posts/$id", "PATCH", buildJsonObject { put("isReported", true) })
    override suspend fun getPostsByCategory(category: CommunityCategory) = getPosts().filter { it.category == category }
}
