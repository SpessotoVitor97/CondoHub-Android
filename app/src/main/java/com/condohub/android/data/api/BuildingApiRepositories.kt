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
            "apartments/search?q=${encodeQuery(trimmed)}"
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
    override suspend fun getAnnouncements() = api.list("announcements?order=newest", JsonObject::toAnnouncement)
    override suspend fun getAnnouncement(id: UUID) = api.record("announcements/$id", map = JsonObject::toAnnouncement)
    override suspend fun markAsRead(id: UUID) = api.change("announcements/$id/read", "PUT")
    override suspend fun getUnreadAnnouncements() = api.list("announcements?order=newest&unread=true", JsonObject::toAnnouncement)
}

internal class ApiDocumentRepository(private val api: CondoApi) : DocumentRepository {
    override suspend fun getDocuments() = api.list("documents?order=newest", JsonObject::toDocument)
    override suspend fun getDocument(id: UUID) = api.record("documents/$id", map = JsonObject::toDocument)
    override suspend fun getDocumentsByCategory(category: DocumentCategory) =
        api.list("documents?order=newest&category=${category.wireValue}", JsonObject::toDocument)
    override suspend fun searchDocuments(query: String): List<Document> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) getDocuments()
        else api.list("documents?order=newest&q=${encodeQuery(trimmed)}", JsonObject::toDocument)
    }
}

internal class ApiNotificationRepository(
    private val api: CondoApi,
    private val currentUser: () -> User,
) : NotificationRepository {
    override suspend fun getNotifications() = api.list("notifications?order=newest", JsonObject::toNotification)
    override suspend fun getNotification(id: UUID) = api.record("notifications/$id", map = JsonObject::toNotification)
    override suspend fun markAsRead(id: UUID) = api.change("notifications/$id", "PATCH", buildJsonObject { put("isRead", true) })
    override suspend fun markAllAsRead() = getUnreadNotifications().forEach { markAsRead(it.id) }
    override suspend fun getUnreadCount(): Int {
        val path = currentUser().summaryPath("notifications") ?: return getUnreadNotifications().size
        return api.record(path) { it.int("unreadCount") }
    }
    override suspend fun getUnreadNotifications() = api.list("notifications?order=newest&unread=true", JsonObject::toNotification)
}

internal class ApiCommunityRepository(
    private val api: CondoApi,
    private val currentUser: () -> User,
) : CommunityRepository {
    override suspend fun getPosts() = api.list("community-posts?order=newest", JsonObject::toPost)
    override suspend fun getPost(id: UUID) = api.record("community-posts/$id", map = JsonObject::toPost)
    override suspend fun createPost(post: CommunityPost): CommunityPost {
        val user = currentUser()
        return api.record("community-posts", "POST", buildJsonObject {
            if (user.role != UserRole.RESIDENT) post.apartmentId?.let { put("apartmentId", it.toString()) }
            put("title", post.title)
            put("body", post.body)
            put("category", post.category.wireValue)
            putNullable("imageUrl", post.imageUrl)
        }, map = JsonObject::toPost)
    }
    override suspend fun reportPost(id: UUID) = api.change("community-posts/$id", "PATCH", buildJsonObject { put("isReported", true) })
    override suspend fun getPostsByCategory(category: CommunityCategory) =
        api.list("community-posts?order=newest&category=${category.wireValue}", JsonObject::toPost)
}

private fun encodeQuery(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
