package com.condohub.android.features.deliveries

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockDeliveryRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.DeliveriesUseCase
import com.condohub.android.domain.Delivery
import com.condohub.android.domain.DeliveryRepository
import com.condohub.android.domain.DeliveryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class DeliveriesViewModelTest {
    private val now = Instant.parse("2026-09-10T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val demo = MockDeliveryRepository(DemoSessionStore(clock))

    @Test fun loadsAndSortsBothTabs() = runTest {
        val expected = delivery(-600, DeliveryStatus.EXPECTED)
        val ready = delivery(-300, DeliveryStatus.READY_FOR_PICKUP)
        val received = delivery(-900, DeliveryStatus.RECEIVED)
        val noPickupDate = delivery(-1200, DeliveryStatus.PICKED_UP)
        val pickedUpLast = delivery(-2400, DeliveryStatus.PICKED_UP).copy(pickupAt = now)
        val items = listOf(expected, noPickupDate, received, pickedUpLast, ready)
        val model = model(object : DeliveryRepository by demo {
            override suspend fun getDeliveries() = items
        })

        model.loadDeliveries()

        assertFalse(model.state.value.isLoading)
        assertEquals(items, model.state.value.deliveries)
        assertEquals(listOf(ready, expected, received), model.filteredDeliveries())
        model.selectTab(DeliveryTab.HISTORY)
        assertEquals(listOf(pickedUpLast, noPickupDate), model.filteredDeliveries())
    }

    @Test fun showsLoadingUntilAnEmptyResultArrives() = runTest {
        val result = CompletableDeferred<List<Delivery>>()
        val model = model(object : DeliveryRepository by demo {
            override suspend fun getDeliveries() = result.await()
        })
        val job = launch(start = CoroutineStart.UNDISPATCHED) { model.loadDeliveries() }
        assertTrue(model.state.value.isLoading)
        result.complete(emptyList())
        job.join()
        assertFalse(model.state.value.isLoading)
        assertTrue(model.filteredDeliveries().isEmpty())
        model.selectTab(DeliveryTab.HISTORY)
        assertTrue(model.filteredDeliveries().isEmpty())
    }

    @Test fun pickupReloadsListAndClosesDetailAfterSuccess() = runTest {
        val ready = demo.createDelivery(delivery(-60, DeliveryStatus.READY_FOR_PICKUP))
        val result = CompletableDeferred<Unit>()
        var loads = 0
        val model = model(object : DeliveryRepository by demo {
            override suspend fun getDeliveries(): List<Delivery> {
                loads++
                return demo.getDeliveries()
            }

            override suspend fun markAsPickedUp(id: UUID): Delivery {
                result.await()
                return demo.markAsPickedUp(id)
            }
        })
        model.loadDeliveries()
        model.selectDelivery(ready)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { model.markAsPickedUp(ready) }
        assertTrue(model.state.value.isMarkingPickedUp)
        assertEquals(ready, model.state.value.selectedDelivery)

        result.complete(Unit)
        job.join()

        assertFalse(model.state.value.isMarkingPickedUp)
        assertNull(model.state.value.selectedDelivery)
        assertEquals(2, loads)
        assertFalse(model.filteredDeliveries().any { it.id == ready.id })
        model.selectTab(DeliveryTab.HISTORY)
        val updated = model.filteredDeliveries().first { it.id == ready.id }
        assertEquals(DeliveryStatus.PICKED_UP, updated.status)
        assertEquals(now, updated.pickupAt)
    }

    @Test fun reportsLoadAndPickupFailuresWithoutLosingDetail() = runTest {
        val ready = delivery(-60, DeliveryStatus.READY_FOR_PICKUP)
        var failLoad = true
        val model = model(object : DeliveryRepository by demo {
            override suspend fun getDeliveries() = if (failLoad) error("Offline") else listOf(ready)
            override suspend fun markAsPickedUp(id: UUID): Delivery = error("Offline")
        })
        model.loadDeliveries()
        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.error is AppError.Data)
        failLoad = false
        model.loadDeliveries()
        assertNull(model.state.value.error)

        model.selectDelivery(ready)
        model.markAsPickedUp(ready)
        assertFalse(model.state.value.isMarkingPickedUp)
        assertTrue(model.state.value.error is AppError.Data)
        assertEquals(ready, model.state.value.selectedDelivery)
        assertEquals(listOf(ready), model.filteredDeliveries())
        model.clearError()
        model.dismissDeliveryDetail()
        assertNull(model.state.value.error)
        assertNull(model.state.value.selectedDelivery)
    }

    @Test fun residentCanSeeReadyParcelButCannotMarkItPickedUp() = runTest {
        val ready = delivery(-60, DeliveryStatus.READY_FOR_PICKUP)
        val repository = object : DeliveryRepository by demo {
            override suspend fun getDeliveries() = listOf(ready)
            override suspend fun markAsPickedUp(id: UUID): Delivery = error("Unexpected pickup")
        }
        val model = DeliveriesViewModel(repository, DeliveriesUseCase(clock.zone), canMarkPickup = false)
        model.loadDeliveries()

        assertFalse(model.canMarkAsPickedUp(ready))
        model.markAsPickedUp(ready)
        assertEquals(listOf(ready), model.filteredDeliveries())
        assertNull(model.state.value.error)
    }

    private fun model(repository: DeliveryRepository) =
        DeliveriesViewModel(repository, DeliveriesUseCase(clock.zone), canMarkPickup = true)

    private fun delivery(offset: Long, status: DeliveryStatus) = Delivery(
        company = "Correios", trackingNumber = "BR1234", receivedAt = now.plusSeconds(offset), status = status,
    )
}
