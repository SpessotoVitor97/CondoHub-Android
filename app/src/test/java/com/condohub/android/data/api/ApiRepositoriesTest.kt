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
    fun visitorsUsePagedModelReadsAndResidentWriteFields() = runBlocking {
        val repository = ApiVisitorRepository(api, clock) { resident }
        val item = """{"id":"$id","name":"Julia","phone":"123","arrivalDate":"2026-12-22T09:00:00Z","expirationDate":"2026-12-22T18:00:00Z","accessCode":"ABC123","status":"pending","visitorType":"guest"}"""
        reply("[" + List(100) { item }.joinToString(",") + "]")
        reply("[$item]")
        val visitors = repository.getUpcomingVisitors()
        assertEquals(101, visitors.size)
        assertEquals("/api/v1/visitors?limit=100&offset=0", server.takeRequest().path)
        assertEquals("/api/v1/visitors?limit=100&offset=100", server.takeRequest().path)

        reply(item, 201)
        assertEquals("ABC123", repository.createVisitor(visitors.first().copy(accessCode = "")).accessCode)
        val create = server.takeRequest()
        assertEquals("POST", create.method)
        assertEquals("Bearer test-token", create.getHeader("Authorization"))
        val body = Json.parseToJsonElement(create.body.readUtf8()).jsonObject
        assertEquals(6, body.string("accessCode").length)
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
        assertEquals("/api/v1/reservations/availability?area=bbq_area&date=2026-12-23", server.takeRequest().path)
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
        assertEquals("/api/v1/reservations/availability?area=bbq_area&date=2026-12-23", server.takeRequest().path)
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
    fun checkoutIsUnavailableAndLeavesTheLivePaymentUnchanged() = runBlocking {
        val repository = ApiPaymentRepository(api) { resident }
        val item = """{"id":"$id","referenceMonth":"2026-12","amount":580.5,"dueDate":"2026-12-24T00:00:00Z","status":"pending"}"""
        assertTrue(runCatching { repository.processPayment(id, PaymentMethod.PIX) }.exceptionOrNull() is AppError.Validation)
        assertEquals(0, server.requestCount)
        reply(item)
        assertEquals(PaymentStatus.PENDING, repository.getPayment(id).status)
        val get = server.takeRequest()
        assertEquals("GET", get.method)
        assertEquals("/api/v1/payments/$id", get.path)
        reply("[$item]")
        assertEquals(580.5, repository.getOutstandingBalance(), 0.0)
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
        ApiNotificationRepository(api).markAllAsRead()
        assertEquals("/api/v1/notifications?limit=100&offset=0", server.takeRequest().path)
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
    fun facilityTimeZoneLoadsFromCondoSettingsAndFallsBackOnForbidden() = runBlocking {
        val utcClock = Clock.fixed(Instant.parse("2026-12-21T11:00:00Z"), ZoneId.of("UTC"))
        val facilityZone = FacilityTimeZone(api::facilityTimeZone, utcClock.zone)
        val facilityClock = FacilityClock(utcClock, facilityZone::current)
        val reservations = ApiReservationRepository(api, facilityClock) { resident }

        reply("""{"timeZone":"America/Sao_Paulo"}""")
        assertEquals(ZoneId.of("America/Sao_Paulo"), facilityZone.refresh())
        assertEquals("/api/v1/condo/settings", server.takeRequest().path)

        val item = """{"id":"$id","area":"bbq_area","date":"2026-12-23","startTime":"10:00","endTime":"11:00","status":"pending","reservationCode":"API-1","fee":100}"""
        reply(item)
        assertEquals(Instant.parse("2026-12-23T03:00:00Z"), reservations.getReservation(id).date)
        server.takeRequest()

        reply("""{"error":"Administrator or resident role required"}""", 403)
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
