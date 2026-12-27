package com.condohub.android.data.api

import com.condohub.android.domain.*
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject

internal data class ApiHomeSummary(
    val apartmentId: java.util.UUID,
    val outstandingBalance: Double,
    val activeMaintenanceCount: Int,
    val unreadNotifications: Int,
    val deliveries: List<Delivery>,
    val upcoming: List<UpcomingItem>,
    val importantAnnouncement: Announcement?,
    val recentAnnouncements: List<Announcement>,
)

internal class ApiHomeRepository(private val api: CondoApi) {
    suspend fun load(user: User): ApiHomeSummary? {
        val path = user.summaryPath("home") ?: return null
        return api.record(path) { summary ->
            ApiHomeSummary(
                apartmentId = summary.id("apartmentId"),
                outstandingBalance = summary.getValue("payments").jsonObject.number("outstandingTotalMinor") / 100.0,
                activeMaintenanceCount = summary.int("activeMaintenanceCount"),
                unreadNotifications = summary.int("unreadNotificationCount"),
                deliveries = summary.array("pendingDeliveries").map { it.jsonObject.toDelivery() },
                upcoming = summary.array("upcomingItems").map {
                    with(it.jsonObject) {
                        val kind = enum<UpcomingKind>("kind")
                        val title = if (kind == UpcomingKind.RESERVATION) enum<ReservationArea>("area").displayName else string("title")
                        UpcomingItem(id(), title, instant("date"), kind)
                    }
                },
                importantAnnouncement = summary["importantAnnouncement"]?.takeUnless { it == JsonNull }?.jsonObject?.toAnnouncement(),
                recentAnnouncements = summary.array("recentUnreadAnnouncements").map { it.jsonObject.toAnnouncement() },
            )
        }
    }
}
