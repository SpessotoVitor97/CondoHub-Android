package com.condohub.android.data.api

import com.condohub.android.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class ApiRepositoriesTest {
    private val server = MockWebServer().apply { start() }
    private val clock = Clock.fixed(Instant.parse("2026-12-21T11:00:00Z"), ZoneId.of("America/Sao_Paulo"))
    private val profile = """{"id":"$id","name":"Marina","phone":"123","email":"resident@example.com","role":"resident","apartmentId":"$id","isFaceIDEnabled":false}"""
    private val resident = Json.parseToJsonElement(profile).jsonObject.toUser()
    private val api = CondoApi(server.url("/").toString(), { "test-token" })

    @After
    fun closeServer() = server.shutdown()

    @Test
    fun listFollowsHeaderOffsetAndStopsOnExplicitLastPage() = runBlocking {
        server.enqueue(MockResponse().setBody("[{}]").addHeader("X-Has-More", "true").addHeader("X-Next-Offset", "15"))
        server.enqueue(MockResponse().setBody(List(100) { "{}" }.joinToString(",", "[", "]"))
            .addHeader("X-Has-More", "false"))
        assertEquals(101, api.list("visitors") { it }.size)
        assertEquals("/api/v1/visitors?limit=100&offset=0", server.takeRequest().path)
        assertEquals("/api/v1/visitors?limit=100&offset=15", server.takeRequest().path)
        assertEquals(2, server.requestCount)

        server.enqueue(MockResponse().setBody("[]").addHeader("X-Next-Offset", "0"))
        assertTrue(runCatching { api.list("visitors") { it } }.exceptionOrNull() is AppError.Data)
    }

    @Test
    fun featureListsSendServerFilters() = runBlocking {
        val visitors = ApiVisitorRepository(api, clock) { resident }
        val deliveries = ApiDeliveryRepository(api, clock) { resident }
        val reservations = ApiReservationRepository(api, clock) { resident }
        val payments = ApiPaymentRepository(api) { resident }
        val maintenance = ApiMaintenanceRepository(api) { resident }
        val announcements = ApiAnnouncementRepository(api)
        val documents = ApiDocumentRepository(api)
        val notifications = ApiNotificationRepository(api) { resident }
        val community = ApiCommunityRepository(api) { resident }

        suspend fun check(query: String, load: suspend () -> List<*>) {
            reply("[]")
            assertTrue(load().isEmpty())
            assertEquals("/api/v1/$query&limit=100&offset=0", server.takeRequest().path)
        }

        check("visitors?segment=upcoming", visitors::getUpcomingVisitors)
        check("visitors?segment=history", visitors::getVisitorHistory)
        check("deliveries?receivedSince=2026-12-14T11:00:00Z", deliveries::getRecentDeliveries)
        check("reservations?segment=upcoming", reservations::getUpcomingReservations)
        check("payments?segment=history", payments::getPaymentHistory)
        check("maintenance?segment=active", maintenance::getActiveRequests)
        check("announcements?order=newest", announcements::getAnnouncements)
        check("announcements?order=newest&unread=true", announcements::getUnreadAnnouncements)
        check("documents?order=newest", documents::getDocuments)
        check("documents?order=newest&category=meeting_minutes") { documents.getDocumentsByCategory(DocumentCategory.MEETING_MINUTES) }
        check("documents?order=newest&q=A%26B%20%2B%20C%23") { documents.searchDocuments(" A&B + C# ") }
        check("documents?order=newest") { documents.searchDocuments(" ") }
        check("notifications?order=newest", notifications::getNotifications)
        check("community-posts?order=newest", community::getPosts)
        check("community-posts?order=newest&category=general") { community.getPostsByCategory(CommunityCategory.GENERAL) }

        reply("""{"unreadCount":7}""")
        assertEquals(7, notifications.getUnreadCount())
        assertEquals("/api/v1/notifications/summary", server.takeRequest().path)
        reply("""{"unreadCount":0}""")
        assertEquals(0, ApiNotificationRepository(api) { resident.copy(role = UserRole.STAFF) }.getUnreadCount())
        assertEquals("/api/v1/notifications/summary?apartmentId=$id", server.takeRequest().path)
    }

    @Test
    fun homeSummaryScopesByRoleAndDecodesServerSections() = runBlocking {
        val repository = ApiHomeRepository(api)
        val empty = """{"apartmentId":"$id","payments":{"outstandingTotalMinor":0},"activeMaintenanceCount":0,
            "unreadNotificationCount":0,"pendingDeliveries":[],"upcomingItems":[],"importantAnnouncement":null,"recentUnreadAnnouncements":[]}"""
        val populated = """{"apartmentId":"$id","payments":{"outstandingTotalMinor":12345},"activeMaintenanceCount":2,
            "unreadNotificationCount":4,"pendingDeliveries":[{"id":"$id","company":"Correios","trackingNumber":"ABC",
            "receivedAt":"2026-12-21T11:00:00Z","status":"received","pickupAt":null}],"upcomingItems":[
            {"id":"$id","kind":"reservation","area":"bbq_area","title":"BBQ Area","date":"2026-12-23T13:00:00Z"}],
            "importantAnnouncement":{"id":"$id","title":"Aviso","body":"Importante","category":"important",
            "createdAt":"2026-12-21T11:00:00Z","isRead":true,"attachments":[]},"recentUnreadAnnouncements":[]}"""
        reply(populated)
        val snapshot = requireNotNull(repository.load(resident))
        assertEquals("/api/v1/home/summary", server.takeRequest().path)
        assertEquals(id, snapshot.apartmentId)
        assertEquals(123.45, snapshot.outstandingBalance, 0.0)
        assertEquals(2, snapshot.activeMaintenanceCount)
        assertEquals(4, snapshot.unreadNotifications)
        assertEquals("Correios", snapshot.deliveries.single().company)
        assertEquals(ReservationArea.BBQ_AREA.displayName, snapshot.upcoming.single().title)
        assertTrue(requireNotNull(snapshot.importantAnnouncement).isRead)
        assertTrue(snapshot.recentAnnouncements.isEmpty())

        val staff = resident.copy(role = UserRole.STAFF)
        assertNull(repository.load(staff.copy(apartmentId = null)))
        assertEquals(1, server.requestCount)
        reply(empty)
        val emptySnapshot = requireNotNull(repository.load(staff))
        assertEquals("/api/v1/home/summary?apartmentId=$id", server.takeRequest().path)
        assertTrue(emptySnapshot.upcoming.isEmpty())
        assertNull(emptySnapshot.importantAnnouncement)

        reply("{}", 500)
        assertTrue(runCatching { repository.load(resident) }.exceptionOrNull() is AppError.Network)
    }

    @Test
    fun staffWritesLeaveCommunityAuthorsAndPickupTimestampToServer() = runBlocking {
        val staff = resident.copy(role = UserRole.STAFF)
        val community = ApiCommunityRepository(api) { staff }
        val draft = CommunityPost(title = "Aviso", body = "Mensagem", category = CommunityCategory.GENERAL,
            authorName = "Local", authorApartment = "Local", createdAt = clock.instant())
        val post = """{"id":"$id","title":"Aviso","body":"Mensagem","category":"general","authorName":"Marina",
            "authorApartment":"","createdAt":"2026-12-21T11:00:00Z","isReported":false,"apartmentId":null}"""
        reply(post, 201)
        assertEquals("Marina", community.createPost(draft).authorName)
        val create = server.takeRequest()
        assertEquals("/api/v1/community-posts", create.path)
        val body = Json.parseToJsonElement(create.body.readUtf8()).jsonObject
        assertFalse(body.containsKey("apartmentId"))
        assertFalse(body.containsKey("authorName"))
        assertFalse(body.containsKey("authorApartment"))
        reply(post, 201)
        community.createPost(draft.copy(apartmentId = id))
        assertEquals(id, Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject.id("apartmentId"))

        val deliveries = ApiDeliveryRepository(api, clock) { staff }
        reply("""{"id":"$id","company":"Correios","trackingNumber":"ABC","receivedAt":"2026-12-21T10:00:00Z",
            "status":"picked_up","pickupAt":"2026-12-21T12:00:00Z"}""")
        assertEquals(Instant.parse("2026-12-21T12:00:00Z"), deliveries.markAsPickedUp(id).pickupAt)
        val pickup = server.takeRequest()
        assertEquals("/api/v1/deliveries/$id", pickup.path)
        assertEquals("""{"status":"picked_up"}""", pickup.body.readUtf8())
        reply("""{"code":"DELIVERY_NOT_READY"}""", 409)
        val conflict = runCatching { deliveries.markAsPickedUp(id) }.exceptionOrNull()
        assertTrue(conflict is AppError.Validation)
        assertTrue(requireNotNull(conflict?.message).contains("ainda não está disponível para retirada"))
    }

    @Test
    fun staffReservationSendsOnlyBookingFieldsAndSurfacesOverlapConflict() = runBlocking {
        val repository = ApiReservationRepository(api, clock) { resident.copy(role = UserRole.STAFF) }
        val item = """{"id":"$id","area":"bbq_area","date":"2026-12-23","startTime":"10:00","endTime":"11:00","status":"pending","reservationCode":"API-1","fee":100,"apartmentId":"$id"}"""
        reply(item)
        val reservation = repository.getReservation(id)
        server.takeRequest()
        reply("""{"bookedSlots":[]}""")
        reply("""{"code":"RESERVATION_OVERLAP"}""", 409)
        val conflict = runCatching { repository.createReservation(reservation) }.exceptionOrNull()
        assertTrue(conflict is AppError.Validation)
        assertTrue(requireNotNull(conflict?.message).contains("horário selecionado não está disponível"))
        server.takeRequest()
        val create = server.takeRequest()
        assertEquals("/api/v1/reservations", create.path)
        val body = Json.parseToJsonElement(create.body.readUtf8()).jsonObject
        assertEquals(setOf("apartmentId", "area", "date", "startTime", "endTime", "numberOfPeople"), body.keys)
        assertEquals(id, body.id("apartmentId"))
    }

    @Test
    fun upcomingVisitorsExcludePastArrivalsEvenWhenTheApiSegmentIncludesThem() = runBlocking {
        val repository = ApiVisitorRepository(api, clock) { resident }
        val visitor = """{"id":"$id","name":"Julia","phone":"123","arrivalDate":"%s","expirationDate":"2026-12-22T18:00:00Z","accessCode":"ABC123","status":"pending","visitorType":"guest"}"""
        val arrivals = listOf(clock.instant().minusSeconds(1), clock.instant(), clock.instant().plusSeconds(1))
        reply(arrivals.joinToString(",", "[", "]") { visitor.format(it) })
        assertEquals(arrivals.drop(1), repository.getUpcomingVisitors().map { it.arrivalDate })
        assertEquals("/api/v1/visitors?segment=upcoming&limit=100&offset=0", server.takeRequest().path)
    }

    @Test
    fun visitorsUsePagedModelReadsAndResidentWriteFields() = runBlocking {
        val repository = ApiVisitorRepository(api, clock) { resident }
        val item = """{"id":"$id","name":"Julia","phone":"123","arrivalDate":"2026-12-22T09:00:00Z","expirationDate":"2026-12-22T18:00:00Z","accessCode":"ABC123","status":"pending","visitorType":"guest"}"""
        reply("[" + List(100) { item }.joinToString(",") + "]")
        reply("[$item]")
        val visitors = repository.getUpcomingVisitors()
        assertEquals(101, visitors.size)
        assertEquals("/api/v1/visitors?segment=upcoming&limit=100&offset=0", server.takeRequest().path)
        assertEquals("/api/v1/visitors?segment=upcoming&limit=100&offset=100", server.takeRequest().path)

        reply(item, 201)
        assertEquals("ABC123", repository.createVisitor(visitors.first().copy(accessCode = "")).accessCode)
        val create = server.takeRequest()
        assertEquals("POST", create.method)
        assertEquals("Bearer test-token", create.getHeader("Authorization"))
        val body = Json.parseToJsonElement(create.body.readUtf8()).jsonObject
        assertFalse(body.containsKey("accessCode"))
        assertFalse(body.containsKey("apartmentId"))
        assertFalse(body.containsKey("status"))

        reply(item)
        repository.cancelVisitor(id)
        val cancel = server.takeRequest()
        assertEquals("PATCH", cancel.method)
        assertEquals("""{"status":"cancelled"}""", cancel.body.readUtf8())
    }

    @Test
    fun deliveryUsesAllModelStatusesAndAllowsAnUncollectedPackage() = runBlocking {
        val repository = ApiDeliveryRepository(api, clock) { resident }
        val item = """{"id":"$id","company":"Correios","trackingNumber":"DEMO123","receivedAt":"2026-12-21T13:55:51.552Z","pickupAt":null,"status":"received","recipientName":"Marina Silva","packageType":"Box"}"""
        reply("[$item]")
        val delivery = repository.getDeliveries().single()
        assertEquals("Correios", delivery.company)
        assertEquals(DeliveryStatus.RECEIVED, delivery.status)
        assertNull(delivery.pickupAt)
        assertEquals("/api/v1/deliveries?limit=100&offset=0", server.takeRequest().path)
    }

    @Test
    fun reservationsKeepTheCalendarDayAndSendServerRequiredGuestCount() = runBlocking {
        val repository = ApiReservationRepository(api, clock) { resident }
        val item = """{"id":"$id","area":"bbq_area","date":"2026-12-23","startTime":"10:00","endTime":"11:00","status":"pending","reservationCode":"API-1","fee":100}"""
        reply(item)
        val reservation = repository.getReservation(id)
        assertEquals(Instant.parse("2026-12-23T03:00:00Z"), reservation.date)
        assertEquals(ReservationArea.BBQ_AREA, reservation.area)
        assertEquals("/api/v1/reservations/$id", server.takeRequest().path)
        reply("[]")
        reply(item, 201)
        assertEquals("API-1", repository.createReservation(reservation).reservationCode)
        server.takeRequest()
        val create = server.takeRequest()
        val body = Json.parseToJsonElement(create.body.readUtf8()).jsonObject
        assertEquals("2026-12-23", body.string("date"))
        assertEquals(1, body.int("numberOfPeople"))
        assertFalse(body.containsKey("reservationCode"))
    }

    @Test
    fun staffLoadsApartmentsAndSendsOnlyTheCurrentFormsSelection() = runBlocking {
        val staff = resident.copy(role = UserRole.STAFF, apartmentId = null)
        val apartments = ApiApartmentRepository(api) { staff }
        val visitors = ApiVisitorRepository(api, clock) { staff }
        val unit = """{"id":"$id","number":"302","building":"A","floor":3,"parkingSpaces":[],"householdMembers":[],"pets":[],"vehicles":[]}"""
        val visitor = """{"id":"$id","name":"Julia","phone":"123","arrivalDate":"2026-12-22T09:00:00Z","expirationDate":"2026-12-22T18:00:00Z","accessCode":"ABC123","status":"pending","visitorType":"guest"}"""
        reply("[$unit]")
        val selected = apartments.getApartments().single()
        assertEquals("/api/v1/apartments?limit=100&offset=0", server.takeRequest().path)
        val draft = Json.parseToJsonElement(visitor).jsonObject.toVisitor()
        assertTrue(runCatching { visitors.createVisitor(draft) }.exceptionOrNull() is AppError.Validation)
        reply(visitor, 201)
        visitors.createVisitor(draft.copy(apartmentId = selected.id))
        val create = server.takeRequest()
        assertEquals("POST", create.method)
        assertEquals(selected.id, Json.parseToJsonElement(create.body.readUtf8()).jsonObject.id("apartmentId"))
        assertTrue(runCatching { visitors.createVisitor(draft) }.exceptionOrNull() is AppError.Validation)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun anonymizedAvailabilityBlocksOverlapsAndAcceptsTheIosAndApiShapes() = runBlocking {
        val repository = ApiReservationRepository(api, clock) { resident }
        val date = Instant.parse("2026-12-23T03:00:00Z")
        reply("""{"bookedSlots":[{"startTime":"10:00","endTime":"11:00"}]}""")
        assertFalse(repository.checkAvailability(ReservationArea.BBQ_AREA, date, "10:00", "11:00"))
        assertEquals("/api/v1/reservations/availability?area=bbq_area&date=2026-12-23&version=2", server.takeRequest().path)
        reply("""[{"startTime":"10:00","endTime":"11:00"}]""")
        assertTrue(repository.checkAvailability(ReservationArea.BBQ_AREA, date, "11:00", "12:00"))
    }

    @Test
    fun availabilityFallsBackOnlyWhenTheRouteIsMissing() = runBlocking {
        val repository = ApiReservationRepository(api, clock) { resident }
        val date = Instant.parse("2026-12-23T03:00:00Z")
        val own = """{"id":"$id","area":"bbq_area","date":"2026-12-23","startTime":"10:00","endTime":"11:00","status":"pending","reservationCode":"API-1","fee":100}"""
        reply("{}", 404)
        reply("[$own]")
        assertFalse(repository.checkAvailability(ReservationArea.BBQ_AREA, date, "10:00", "11:00"))
        assertEquals("/api/v1/reservations/availability?area=bbq_area&date=2026-12-23&version=2", server.takeRequest().path)
        assertEquals("/api/v1/reservations?limit=100&offset=0", server.takeRequest().path)
        reply("""{"error":"Invalid request","details":[{"path":[],"message":"Invalid UUID"}]}""", 400)
        reply("[]")
        assertTrue(repository.checkAvailability(ReservationArea.BBQ_AREA, date, "10:00", "11:00"))
        reply("""{"error":"Invalid request","details":[{"path":["area"],"message":"Invalid area"}]}""", 400)
        assertTrue(runCatching {
            repository.checkAvailability(ReservationArea.BBQ_AREA, date, "10:00", "11:00")
        }.exceptionOrNull() is AppError.Validation)
    }

    @Test
    fun checkoutHandlesDeclineAndApprovalAndReadsOutstandingBalance() = runBlocking {
        val repository = ApiPaymentRepository(api) { resident }
        val item = """{"id":"$id","referenceMonth":"2026-12","amount":580.5,"dueDate":"2026-12-24T00:00:00Z","status":"pending"}"""
        reply("""{"code":"MOCK_PAYMENT_DECLINED","mock":true}""", 402)
        val decline = runCatching { repository.processPayment(id, PaymentMethod.PIX) }.exceptionOrNull()
        assertTrue(decline is AppError.Validation)
        assertTrue(requireNotNull(decline?.message).contains("Pagamento simulado recusado"))
        val checkout = server.takeRequest()
        assertEquals("POST", checkout.method)
        assertEquals("/api/v1/payments/$id/pay", checkout.path)
        assertEquals("""{"paymentMethod":"pix"}""", checkout.body.readUtf8())
        reply(item)
        assertEquals(PaymentStatus.PENDING, repository.getPayment(id).status)
        val get = server.takeRequest()
        assertEquals("GET", get.method)
        assertEquals("/api/v1/payments/$id", get.path)
        reply("""{"outstandingTotalMinor":58050}""")
        assertEquals(580.5, repository.getOutstandingBalance(), 0.0)
        assertEquals("/api/v1/payments/summary", server.takeRequest().path)
        reply("""{"id":"$id","referenceMonth":"2026-12","amount":580.5,"dueDate":"2026-12-24T00:00:00Z","paidDate":"2026-12-21T11:00:00Z","status":"paid","paymentMethod":"pix","mock":true,"mockTransactionId":"mock-1"}""")
        val paid = repository.processPayment(id, PaymentMethod.PIX)
        assertEquals(PaymentStatus.PAID, paid.status)
        assertEquals(PaymentMethod.PIX, paid.paymentMethod)
    }

    @Test
    fun marksAnnouncementsAndNotificationsReadUsingTheirDistinctEndpoints() = runBlocking {
        reply("", 204)
        ApiAnnouncementRepository(api).markAsRead(id)
        val announcement = server.takeRequest()
        assertEquals("PUT", announcement.method)
        assertEquals("/api/v1/announcements/$id/read", announcement.path)

        reply("""[{"id":"$id","title":"Delivery","body":"Package","date":"2026-12-21T11:00:00Z","type":"delivery","isRead":false}]""")
        reply("{}", 200)
        ApiNotificationRepository(api) { resident }.markAllAsRead()
        assertEquals("/api/v1/notifications?order=newest&unread=true&limit=100&offset=0", server.takeRequest().path)
        val notification = server.takeRequest()
        assertEquals("PATCH", notification.method)
        assertEquals("/api/v1/notifications/$id", notification.path)
        assertEquals("""{"isRead":true}""", notification.body.readUtf8())
    }

    @Test
    fun userSessionRestoresAcrossInstancesAndUnauthorizedClearsIt() = runBlocking {
        val storage = MemoryStorage()
        val first = ApiSession(storage, clock)
        val authApi = CondoApi(server.url("/").toString(), first::token, first::invalidate)
        val users = ApiUserRepository(authApi, first)
        reply("""{"accessToken":"saved-token","expiresIn":3600,"user":$profile}""")
        assertEquals(resident, users.signIn("resident@example.com", "test-password"))
        assertNull(server.takeRequest().getHeader("Authorization"))

        val restarted = ApiSession(storage, clock)
        val restartedApi = CondoApi(server.url("/").toString(), restarted::token, restarted::invalidate)
        val restartedUsers = ApiUserRepository(restartedApi, restarted)
        reply(profile)
        assertEquals(resident, restartedUsers.restoreSession())
        val me = server.takeRequest()
        assertEquals("Bearer saved-token", me.getHeader("Authorization"))
        assertEquals("/api/v1/users/me", me.path)

        var invalidated = false
        restarted.onInvalidated = { invalidated = true }
        reply("{}", 401)
        assertTrue(runCatching { restartedUsers.getCurrentUser() }.exceptionOrNull() is AppError.Authentication)
        assertTrue(invalidated)
        assertNull(storage.read())
        assertNull(restarted.token())
    }

    @Test
    fun sessionRestoreCachesApartmentReassignmentWithoutExtendingExpiry() = runBlocking {
        val storage = MemoryStorage()
        ApiSession(storage, clock).save("saved-token", 3600, Json.parseToJsonElement(profile).jsonObject)
        val initialExpiry = storage.read()?.expiresAt
        val restarted = ApiSession(storage, Clock.offset(clock, java.time.Duration.ofMinutes(15)))
        val restartedApi = CondoApi(server.url("/").toString(), restarted::token, restarted::invalidate)
        val users = ApiUserRepository(restartedApi, restarted)
        val apartments = ApiApartmentRepository(restartedApi, restarted::user)
        val newUnit = UUID.fromString("00000000-0000-0000-0000-000000000002")
        reply(profile.replace("\"apartmentId\":\"$id\"", "\"apartmentId\":\"$newUnit\""))
        reply("""{"id":"$newUnit","number":"302","building":"A","floor":3,"parkingSpaces":[],"householdMembers":[],"pets":[],"vehicles":[]}""")

        assertEquals(newUnit, users.restoreSession()?.apartmentId)
        assertEquals(newUnit, apartments.getApartmentByUser(id).id)
        assertEquals("/api/v1/users/me", server.takeRequest().path)
        assertEquals("/api/v1/apartments/$newUnit", server.takeRequest().path)
        assertEquals(newUnit, storage.read()?.user?.apartmentId)
        assertEquals("saved-token", storage.read()?.token)
        assertEquals(initialExpiry, storage.read()?.expiresAt)
    }

    @Test
    fun sessionRestoreKeepsValidatedLoginWhenSavingRefreshedProfileFails() = runBlocking {
        val stored = MemoryStorage()
        ApiSession(stored, clock).save("saved-token", 3600, Json.parseToJsonElement(profile).jsonObject)
        val failingStorage = object : SessionStorage by stored {
            override fun write(session: SavedSession) {
                throw AppError.Data("Não foi possível salvar a sessão no dispositivo.")
            }
        }
        val session = ApiSession(failingStorage, clock)
        val users = ApiUserRepository(CondoApi(server.url("/").toString(), session::token), session)
        reply(profile.replace("Marina", "Marina Silva"))

        assertEquals("Marina Silva", users.restoreSession()?.name)
        assertEquals("Marina Silva", session.user().name)
        assertEquals("saved-token", session.token())
        assertEquals("saved-token", stored.read()?.token)
    }

    @Test
    fun cancellationDuringStartupValidationPreservesTheSavedSession() = runBlocking {
        val storage = MemoryStorage()
        val session = ApiSession(storage, clock)
        session.save("saved-token", 3600, Json.parseToJsonElement(profile).jsonObject)
        val cancelled = CancellationException("Startup was interrupted")
        val interruptedApi = CondoApi(server.url("/").toString(), { throw cancelled })
        val users = ApiUserRepository(interruptedApi, session)

        assertSame(cancelled, runCatching { users.restoreSession() }.exceptionOrNull())
        assertEquals("saved-token", storage.read()?.token)
    }

    @Test
    fun expiredSessionDoesNotMakeANetworkRequest() = runBlocking {
        val storage = MemoryStorage()
        ApiSession(storage, clock).save("short-token", 1, Json.parseToJsonElement(profile).jsonObject)
        val expired = ApiSession(storage, Clock.offset(clock, java.time.Duration.ofSeconds(1)))
        val users = ApiUserRepository(CondoApi(server.url("/").toString(), expired::token), expired)
        assertNull(users.restoreSession())
        assertNull(storage.read())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun staffApartmentSearchDelegatesToServerSearchEndpoint() = runBlocking {
        val staff = resident.copy(role = UserRole.STAFF, apartmentId = null)
        val apartments = ApiApartmentRepository(api) { staff }
        val unit = """{"id":"$id","number":"304","building":"A","floor":3,"parkingSpaces":[],"householdMembers":[],"pets":[],"vehicles":[]}"""
        reply("[$unit]")
        assertEquals(1, apartments.searchApartments("").size)
        assertEquals("/api/v1/apartments/search?limit=100&offset=0", server.takeRequest().path)

        reply("[$unit]")
        assertEquals("304", apartments.searchApartments("  marina silva  ").single().number)
        assertEquals("/api/v1/apartments/search?q=marina%20silva&limit=100&offset=0", server.takeRequest().path)
    }

    @Test
    fun staffUsesDeviceTimeZoneWhenCondoSettingsDoNotExist() = runBlocking {
        val deviceZone = ZoneId.of("UTC")
        val facilityZone = FacilityTimeZone({ api.facilityTimeZone(UserRole.STAFF) }, deviceZone)
        reply("""{"error":"Record not found"}""", 404)
        assertEquals(deviceZone, facilityZone.refresh())
        assertEquals("/api/v1/condo/settings", server.takeRequest().path)
    }

    @Test
    fun facilityTimeZoneLoadsForStaffAndOnlyAcceptsForbiddenForResidents() = runBlocking {
        val utcClock = Clock.fixed(Instant.parse("2026-12-21T11:00:00Z"), ZoneId.of("UTC"))
        var role = UserRole.STAFF
        val facilityZone = FacilityTimeZone({ api.facilityTimeZone(role) }, utcClock.zone)
        val facilityClock = FacilityClock(utcClock, facilityZone::current)
        val reservations = ApiReservationRepository(api, facilityClock) { resident }

        reply("""{"timeZone":"America/Sao_Paulo"}""")
        assertEquals(ZoneId.of("America/Sao_Paulo"), facilityZone.refresh())
        assertEquals("/api/v1/condo/settings", server.takeRequest().path)

        val item = """{"id":"$id","area":"bbq_area","date":"2026-12-23","startTime":"10:00","endTime":"11:00","status":"pending","reservationCode":"API-1","fee":100}"""
        reply(item)
        assertEquals(Instant.parse("2026-12-23T03:00:00Z"), reservations.getReservation(id).date)
        server.takeRequest()

        reply("""{"error":"Forbidden"}""", 403)
        assertTrue(runCatching { facilityZone.refresh() }.exceptionOrNull() is AppError.Data)
        assertEquals(ZoneId.of("America/Sao_Paulo"), facilityZone.current())
        assertEquals("/api/v1/condo/settings", server.takeRequest().path)

        role = UserRole.RESIDENT
        reply("""{"error":"Forbidden"}""", 403)
        assertEquals(ZoneId.of("UTC"), facilityZone.refresh())
        assertEquals("/api/v1/condo/settings", server.takeRequest().path)

        reply("""{"timeZone":"America/Sao_Paulo"}""")
        facilityZone.refresh()
        server.takeRequest()
        facilityZone.clear()
        assertEquals(ZoneId.of("UTC"), facilityClock.zone)
    }

    private fun reply(body: String, code: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    private class MemoryStorage : SessionStorage {
        private var session: SavedSession? = null
        override fun read(): SavedSession? = session
        override fun write(session: SavedSession) { this.session = session }
        override fun clear() { session = null }
    }

    private companion object {
        val id: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")
    }
}
