package com.condohub.android.data

import com.condohub.android.domain.*
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

class MockDataFactory(private val clock: Clock = Clock.systemDefaultZone()) {
    fun createMockUser(): User {
        return User(
            id = demoUserId,
            name = "Vitor",
            email = "resident@condohub.app",
            phone = "+55 11 98765-4321",
            role = UserRole.RESIDENT,
            avatar = null,
            apartmentId = demoApartmentId,
            isFaceIDEnabled = false,
            pin = null
        )
    }

    fun createMockApartment(): Apartment {
        return Apartment(
            id = demoApartmentId,
            number = "1204",
            building = "Torre A",
            floor = 12,
            parkingSpaces = listOf("V-102", "V-103"),
            storageUnit = "S-204",
            householdMembers = createMockHouseholdMembers(),
            pets = createMockPets(),
            vehicles = createMockVehicles(),
        )
    }

    fun createMockDeliveries(now: Instant = clock.instant()): List<Delivery> {
        val today = now
        val thisMorning = today.plusSeconds(-7200L)
        val yesterday = today.atZone(clock.zone).plusDays(-1).toInstant()

        return listOf(
            Delivery(
                company = "Amazon",
                trackingNumber = "AMZ123456789",
                receivedAt = thisMorning,
                status = DeliveryStatus.READY_FOR_PICKUP
            ),
            Delivery(
                company = "Shopee",
                trackingNumber = "SHP987654321",
                receivedAt = yesterday,
                status = DeliveryStatus.PICKED_UP,
                pickupAt = thisMorning
            )
        )
    }

    fun createMockVisitors(now: Instant = clock.instant()): List<Visitor> {
        val today = now
        val tomorrow = today.atZone(clock.zone).plusDays(1).toInstant()
        val nextWeek = today.atZone(clock.zone).plusDays(7).toInstant()

        return listOf(
            Visitor(
                name = "Maria Silva",
                phone = "+55 11 91234-5678",
                arrivalDate = tomorrow,
                expirationDate = tomorrow.plusSeconds(14400L),
                vehicle = "ABC-1234",
                accessCode = "VIS789",
                status = VisitorStatus.PENDING,
                visitorType = VisitorType.GUEST
            ),
            Visitor(
                name = "João Santos",
                phone = "+55 11 98765-4321",
                arrivalDate = nextWeek,
                expirationDate = nextWeek.plusSeconds(7200L),
                vehicle = null,
                accessCode = "VIS123",
                status = VisitorStatus.PENDING,
                visitorType = VisitorType.SERVICE
            )
        )
    }

    fun createMockMaintenanceRequests(now: Instant = clock.instant()): List<MaintenanceRequest> {
        val today = now
        val lastWeek = today.atZone(clock.zone).plusDays(-7).toInstant()
        val twoDaysAgo = today.atZone(clock.zone).plusDays(-2).toInstant()

        return listOf(
            MaintenanceRequest(
                category = MaintenanceCategory.PLUMBING,
                title = "Vazamento na pia do banheiro",
                requestDescription = "A pia do banheiro principal está vazando. Preciso de um encanador para verificar.",
                priority = MaintenancePriority.HIGH,
                createdAt = lastWeek,
                scheduledAt = today.atZone(clock.zone).plusDays(1).toInstant(),
                status = MaintenanceStatus.SCHEDULED,
                photos = emptyList(),
                staffComment = "Técnico agendado para amanhã às 14h"
            ),
            MaintenanceRequest(
                category = MaintenanceCategory.ELECTRICAL,
                title = "Luz do corredor piscando",
                requestDescription = "A luz do corredor está piscando constantemente. Pode ser um problema na fiação.",
                priority = MaintenancePriority.MEDIUM,
                createdAt = twoDaysAgo,
                status = MaintenanceStatus.REPORTED,
                photos = emptyList(),
                staffComment = null
            )
        )
    }

    fun createMockPayments(now: Instant = clock.instant()): List<Payment> {
        val nextMonth = paymentDate(1, now)
        val lastMonth = paymentDate(-1, now)
        val twoMonthsAgo = paymentDate(-2, now)
        val threeMonthsAgo = paymentDate(-3, now)

        return listOf(
            Payment(
                referenceMonth = paymentMonthLabel(nextMonth),
                amount = 1248.50,
                dueDate = nextMonth,
                status = PaymentStatus.PENDING
            ),
            Payment(
                referenceMonth = paymentMonthLabel(lastMonth),
                amount = 1248.50,
                dueDate = lastMonth,
                paidDate = lastMonth.atZone(clock.zone).plusDays(-5).toInstant(),
                status = PaymentStatus.PAID,
                paymentMethod = PaymentMethod.PIX
            ),
            Payment(
                referenceMonth = paymentMonthLabel(twoMonthsAgo),
                amount = 1248.50,
                dueDate = twoMonthsAgo,
                paidDate = twoMonthsAgo.atZone(clock.zone).plusDays(-5).toInstant(),
                status = PaymentStatus.PAID,
                paymentMethod = PaymentMethod.CREDIT_CARD
            ),
            Payment(
                referenceMonth = paymentMonthLabel(threeMonthsAgo),
                amount = 1248.50,
                dueDate = threeMonthsAgo,
                paidDate = threeMonthsAgo.atZone(clock.zone).plusDays(-5).toInstant(),
                status = PaymentStatus.PAID,
                paymentMethod = PaymentMethod.BANK_SLIP
            )
        )
    }

    fun createMockAnnouncements(now: Instant = clock.instant()): List<Announcement> {
        val today = now
        val yesterday = today.atZone(clock.zone).plusDays(-1).toInstant()
        val twoDaysAgo = today.atZone(clock.zone).plusDays(-2).toInstant()
        val lastWeek = today.atZone(clock.zone).plusDays(-7).toInstant()

        return listOf(
            Announcement(
                title = "Manutenção de água programada",
                body = "Teremos manutenção no sistema hidráulico do prédio na próxima terça-feira, das 09:00 às 12:00. Durante este período, haverá intermitência no fornecimento de água.",
                category = AnnouncementCategory.MAINTENANCE,
                createdAt = today,
                isRead = false,
                attachments = emptyList()
            ),
            Announcement(
                title = "Reunião de condôminos",
                body = "Convidamos todos os moradores para a reunião mensal de condôminos, que acontecerá no salão de festas no dia 25 deste mês às 19:30.",
                category = AnnouncementCategory.COMMUNITY,
                createdAt = yesterday,
                isRead = false,
                attachments = emptyList()
            ),
            Announcement(
                title = "Aviso importante sobre estacionamento",
                body = "Por favor, respeitem as vagas demarcadas. Veículos estacionados em local indevido serão removidos sem aviso prévio.",
                category = AnnouncementCategory.IMPORTANT,
                createdAt = twoDaysAgo,
                isRead = true,
                attachments = emptyList()
            ),
            Announcement(
                title = "Nova academia estará disponível",
                body = "A academia do condomínio passou por reforma e estará disponível a partir de segunda-feira. Novos equipamentos foram instalados.",
                category = AnnouncementCategory.GENERAL,
                createdAt = lastWeek,
                isRead = true,
                attachments = emptyList()
            ),
            Announcement(
                title = "Limpeza das áreas comuns",
                body = "A limpeza das áreas comuns será realizada nas quintas-feiras, das 08:00 às 12:00. Pedimos a colaboração de todos.",
                category = AnnouncementCategory.GENERAL,
                createdAt = lastWeek,
                isRead = true,
                attachments = emptyList()
            )
        )
    }

    fun createMockReservations(now: Instant = clock.instant()): List<Reservation> {
        val nextSaturday = now.atZone(clock.zone).toLocalDate().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        return listOf(Reservation(
            area = ReservationArea.PARTY_ROOM,
            date = nextSaturday.atStartOfDay(clock.zone).toInstant(),
            startTime = "19:00",
            endTime = "23:00",
            status = ReservationStatus.CONFIRMED,
            reservationCode = "RES${nextSaturday.format(DateTimeFormatter.BASIC_ISO_DATE)}001",
            fee = ReservationArea.PARTY_ROOM.fee,
        ))
    }

    fun createMockNotifications(now: Instant = clock.instant()): List<AppNotification> {
        val today = now
        val yesterday = today.atZone(clock.zone).plusDays(-1).toInstant()
        val twoDaysAgo = today.atZone(clock.zone).plusDays(-2).toInstant()

        return listOf(
            AppNotification(
                title = "Sua encomenda está pronta para retirada",
                body = "O pacote da Amazon chegou e está disponível na portaria.",
                date = today,
                type = NotificationType.DELIVERY,
                isRead = false
            ),
            AppNotification(
                title = "Sua solicitação de manutenção foi agendada",
                body = "O vazamento na pia será atendido amanhã às 14:00.",
                date = yesterday,
                type = NotificationType.MAINTENANCE,
                isRead = false
            ),
            AppNotification(
                title = "Sua reserva começa amanhã",
                body = "Lembre-se da sua reserva do salão de festas para sábado.",
                date = yesterday,
                type = NotificationType.RESERVATION,
                isRead = false
            ),
            AppNotification(
                title = "Novo anúncio do condomínio",
                body = "Manutenção de água programada para terça-feira.",
                date = today,
                type = NotificationType.ANNOUNCEMENT,
                isRead = false
            ),
            AppNotification(
                title = "Visitante autorizado com sucesso",
                body = "Maria Silva foi autorizada a visitar seu apartamento.",
                date = twoDaysAgo,
                type = NotificationType.VISITOR,
                isRead = true
            )
        )
    }

    fun createMockHouseholdMembers(): List<HouseholdMember> {
        return listOf(
            HouseholdMember(
                name = "Ana Silva",
                relationship = "Esposa",
                apartmentId = demoApartmentId
            ),
            HouseholdMember(
                name = "Pedro Silva",
                relationship = "Filho",
                apartmentId = demoApartmentId
            )
        )
    }

    fun createMockPets(): List<Pet> {
        return listOf(
            Pet(
                name = "Rex",
                species = "Cachorro",
                apartmentId = demoApartmentId
            ),
            Pet(
                name = "Mimi",
                species = "Gato",
                apartmentId = demoApartmentId
            )
        )
    }

    fun createMockVehicles(): List<Vehicle> {
        return listOf(
            Vehicle(
                licensePlate = "ABC-1234",
                model = "Toyota Corolla",
                color = "Prata",
                parkingSpace = "A-101",
                apartmentId = demoApartmentId
            ),
            Vehicle(
                licensePlate = "XYZ-5678",
                model = "Honda Civic",
                color = "Preto",
                parkingSpace = "A-102",
                apartmentId = demoApartmentId
            )
        )
    }

    fun createMockDocuments(now: Instant = clock.instant()): List<Document> {
        val today = now
        val lastMonth = today.atZone(clock.zone).plusMonths(-1).toInstant()
        val twoMonthsAgo = today.atZone(clock.zone).plusMonths(-2).toInstant()
        val threeMonthsAgo = today.atZone(clock.zone).plusMonths(-3).toInstant()

        return listOf(
            Document(
                title = "Regimento Interno do Condomínio",
                category = DocumentCategory.RULES,
                date = threeMonthsAgo,
                fileType = "PDF",
                fileSize = 2048576
            ),
            Document(
                title = "Ata da Reunião de Condôminos - Agosto 2026",
                category = DocumentCategory.MEETING_MINUTES,
                date = lastMonth,
                fileType = "PDF",
                fileSize = 1048576
            ),
            Document(
                title = "Balanço Mensal - Agosto 2026",
                category = DocumentCategory.FINANCIAL_REPORTS,
                date = lastMonth,
                fileType = "PDF",
                fileSize = 524288
            ),
            Document(
                title = "Regulamento de Uso das Áreas Comuns",
                category = DocumentCategory.REGULATIONS,
                date = twoMonthsAgo,
                fileType = "PDF",
                fileSize = 1572864
            ),
            Document(
                title = "Aviso - Manutenção Elevador Torre A",
                category = DocumentCategory.NOTICES,
                date = today,
                fileType = "PDF",
                fileSize = 262144
            ),
            Document(
                title = "Contrato de Prestação de Serviços - Portaria 24h",
                category = DocumentCategory.CONTRACTS,
                date = threeMonthsAgo,
                fileType = "PDF",
                fileSize = 3145728
            ),
            Document(
                title = "Formulário de Reserva de Áreas Comuns",
                category = DocumentCategory.FORMS,
                date = threeMonthsAgo,
                fileType = "PDF",
                fileSize = 131072
            )
        )
    }

    fun createMockCommunityPosts(now: Instant = clock.instant()): List<CommunityPost> {
        val today = now
        val yesterday = today.atZone(clock.zone).plusDays(-1).toInstant()
        val twoDaysAgo = today.atZone(clock.zone).plusDays(-2).toInstant()

        return listOf(
            CommunityPost(
                title = "Sofá em ótimo estado à venda",
                body = "Vendo sofá de 3 lugares, cor cinza, em excelente estado. Medidas: 2,20m x 0,90m. Aceito propostas.",
                category = CommunityCategory.FOR_SALE,
                authorName = "Ana Paula",
                authorApartment = "805",
                createdAt = today,
                isReported = false
            ),
            CommunityPost(
                title = "Perdi chaves do carro na garagem",
                body = "Perdi as chaves do meu carro Honda Civic na garagem do subsolo. Se alguém encontrou, por favor entre em contato.",
                category = CommunityCategory.LOST_AND_FOUND,
                authorName = "Carlos Mendes",
                authorApartment = "1502",
                createdAt = yesterday,
                isReported = false
            ),
            CommunityPost(
                title = "Recomendo o encanador João",
                body = "Precisei de um encanador urgente e o João foi excelente. Atendeu rápido e fez um trabalho de qualidade. Deixo o contato: (11) 99999-8888",
                category = CommunityCategory.RECOMMENDATIONS,
                authorName = "Fernanda Lima",
                authorApartment = "603",
                createdAt = twoDaysAgo,
                isReported = false
            ),
            CommunityPost(
                title = "Bem-vindos aos novos moradores!",
                body = "Gostaria de dar as boas-vindas aos novos moradores do 12º andar. Espero que se sintam em casa!",
                category = CommunityCategory.GENERAL,
                authorName = "Roberto Costa",
                authorApartment = "1201",
                createdAt = twoDaysAgo,
                isReported = false
            )
        )
    }

    private fun paymentDate(monthOffset: Long, now: Instant): Instant =
        now.atZone(clock.zone).toLocalDate().withDayOfMonth(10).plusMonths(monthOffset)
            .atStartOfDay(clock.zone).toInstant()

    private fun paymentMonthLabel(date: Instant): String =
        DateTimeFormatter.ofPattern("MMMM yyyy", brazil).withZone(clock.zone).format(date)
            .replaceFirstChar { it.titlecase(brazil) }

    companion object {
        val demoUserId: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val demoApartmentId: UUID = UUID.fromString("00000000-0000-0000-0000-000000000002")
        private val brazil = Locale.forLanguageTag("pt-BR")
    }
}
