package com.condohub.android.features.visitors

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockVisitorRepository
import com.condohub.android.domain.AppError
import com.condohub.android.domain.Visitor
import com.condohub.android.domain.VisitorRepository
import com.condohub.android.domain.VisitorStatus
import com.condohub.android.domain.VisitorType
import com.condohub.android.domain.VisitorsUseCase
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

class VisitorsViewModelTest {
    private val now = Instant.parse("2026-09-10T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val demo = MockVisitorRepository(DemoSessionStore(clock))

    @Test fun loadsAndFiltersByArrivalDateAndStatus() = runTest {
        val upcomingNow = visitor(0)
        val upcomingLater = visitor(7200)
        val recent = visitor(-60, VisitorStatus.COMPLETED)
        val old = visitor(-600, VisitorStatus.ACTIVE)
        val cancelled = visitor(3600, VisitorStatus.CANCELLED)
        val items = listOf(upcomingLater, recent, cancelled, old, upcomingNow)
        val model = model(object : VisitorRepository by demo {
            override suspend fun getVisitors() = items
        })

        model.loadVisitors()

        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.hasLoadedVisitors)
        assertEquals(items, model.state.value.visitors)
        assertEquals(listOf(upcomingNow, upcomingLater), model.filteredVisitors())
        model.selectTab(VisitorTab.HISTORY)
        assertEquals(listOf(cancelled, recent, old), model.filteredVisitors())
    }

    @Test fun showsLoadingUntilAnEmptyResultArrives() = runTest {
        val result = CompletableDeferred<List<Visitor>>()
        val model = model(object : VisitorRepository by demo {
            override suspend fun getVisitors() = result.await()
        })
        val job = launch(start = CoroutineStart.UNDISPATCHED) { model.loadVisitors() }
        assertTrue(model.state.value.isLoading)
        result.complete(emptyList())
        job.join()
        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.hasLoadedVisitors)
        assertTrue(model.filteredVisitors().isEmpty())
        model.selectTab(VisitorTab.HISTORY)
        assertTrue(model.filteredVisitors().isEmpty())
    }

    @Test fun createsAnInviteWithAnAccessCodeAndCancelsItIntoHistory() = runTest {
        val model = model()
        model.loadVisitors()
        model.openAddVisitor()
        assertTrue(model.state.value.showingAddVisitor)

        val created = checkNotNull(model.addVisitor(visitor(3600)))
        assertTrue(created.accessCode.matches(Regex("[A-Z0-9]{6}")))
        assertEquals(created, demo.getVisitor(created.id))
        assertTrue(created in model.filteredVisitors())
        assertEquals(created, model.state.value.createdVisitor)
        model.dismissAddVisitor()
        assertFalse(model.state.value.showingAddVisitor)
        assertNull(model.state.value.createdVisitor)

        model.selectVisitor(created)
        assertEquals(created, model.state.value.selectedVisitor)
        model.requestCancelVisitor(created)
        assertTrue(model.state.value.showingDeleteAlert)
        assertEquals(created, model.state.value.visitorToDelete)
        model.dismissCancelAlert()
        assertFalse(model.state.value.showingDeleteAlert)
        model.cancelVisitor(created)
        assertNull(model.state.value.selectedVisitor)
        assertFalse(model.filteredVisitors().any { it.id == created.id })
        model.selectTab(VisitorTab.HISTORY)
        assertEquals(VisitorStatus.CANCELLED, model.filteredVisitors().first { it.id == created.id }.status)
    }

    @Test fun blocksAddingAtFiveActiveVisitorsButAllowsItAfterCancellation() = runTest {
        val active = List(5) { visitor(-60, VisitorStatus.ACTIVE) }
        val expired = visitor(-7200, VisitorStatus.ACTIVE)
        val pending = visitor(3600)
        val repository = object : VisitorRepository by demo {
            override suspend fun getVisitors() = active + expired + pending
            override suspend fun cancelVisitor(id: UUID) = Unit
            override suspend fun createVisitor(visitor: Visitor): Visitor = error("Cap should block creation")
        }
        val model = model(repository)
        model.loadVisitors()

        assertFalse(model.canAddNewVisitor())
        model.openAddVisitor()
        assertFalse(model.state.value.showingAddVisitor)
        assertNull(model.addVisitor(pending))
        assertTrue(model.state.value.error is AppError.Validation)

        model.cancelVisitor(active.first())
        assertTrue(model.canAddNewVisitor())
        model.openAddVisitor()
        assertTrue(model.state.value.showingAddVisitor)
        assertNull(model.state.value.error)
    }

    @Test fun reportsLoadCreateCancelAndValidationErrors() = runTest {
        val pending = visitor(3600)
        var failLoad = true
        val model = model(object : VisitorRepository by demo {
            override suspend fun getVisitors() = if (failLoad) error("Offline") else listOf(pending)
            override suspend fun createVisitor(visitor: Visitor): Visitor = error("Offline")
            override suspend fun cancelVisitor(id: UUID) = error("Offline")
        })
        model.loadVisitors()
        assertTrue(model.state.value.error is AppError.Data)
        assertFalse(model.state.value.isLoading)
        assertFalse(model.state.value.hasLoadedVisitors)
        failLoad = false
        model.loadVisitors()
        assertNull(model.state.value.error)

        listOf(pending.copy(name = " "), pending.copy(phone = "123-456"), visitor(-60)).forEach { invalid ->
            assertNull(model.addVisitor(invalid))
            assertTrue(model.state.value.error is AppError.Validation)
        }
        assertNull(model.addVisitor(pending))
        assertTrue(model.state.value.error is AppError.Data)
        assertNull(model.state.value.createdVisitor)
        model.cancelVisitor(pending)
        assertTrue(model.state.value.error is AppError.Data)
        assertEquals(listOf(pending), model.state.value.visitors)
        model.clearError()
        assertNull(model.state.value.error)
    }

    private fun model(repository: VisitorRepository = demo) =
        VisitorsViewModel(repository, VisitorsUseCase(clock), clock)

    private fun visitor(offset: Long, status: VisitorStatus = VisitorStatus.PENDING) = Visitor(
        name = "Ana", phone = "(11) 99999-0000", arrivalDate = now.plusSeconds(offset),
        expirationDate = now.plusSeconds(offset + 3600), accessCode = "", status = status,
        visitorType = VisitorType.GUEST,
    )
}
