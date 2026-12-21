package com.condohub.android.features.community

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockApartmentRepository
import com.condohub.android.data.MockCommunityRepository
import com.condohub.android.domain.CommunityPost
import com.condohub.android.domain.CommunityRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class CommunityViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-06-12T15:00:00Z"), ZoneOffset.UTC)
    private val store = DemoSessionStore(clock)
    private val community = MockCommunityRepository(store)
    private val user = store.state.value.currentUser
    private fun viewModel(repository: CommunityRepository = community) =
        CommunityViewModel(repository, MockApartmentRepository(store), clock)

    @Test fun refreshPublishAndReportPersistChanges() = runTest {
        val model = viewModel()
        model.refresh()
        assertEquals(community.getPosts(), model.state.value.posts)
        assertFalse(model.state.value.initialLoad)
        assertTrue(model.publish(user, "Nova publicação", "  Olá, vizinhos!  ", "Apartamento"))
        val post = model.state.value.posts.first()
        assertEquals("Olá, vizinhos!", post.body)
        assertEquals(user.name, post.authorName)
        assertEquals("Apartamento ${store.state.value.apartment.number}", post.authorApartment)
        assertEquals(clock.instant(), post.createdAt)
        model.report(post.id)
        assertTrue(model.state.value.posts.first().isReported)
        model.refresh()
        assertEquals(post.copy(isReported = true), model.state.value.posts.first())
    }

    @Test fun emptyFeedAndBlankDraftStayEmpty() = runTest {
        val model = viewModel(object : CommunityRepository by community {
            override suspend fun getPosts(): List<CommunityPost> = emptyList()
        })
        model.refresh()
        assertFalse(model.state.value.initialLoad)
        assertFalse(model.publish(user, "Nova publicação", "   ", "Apartamento"))
        assertTrue(model.state.value.posts.isEmpty())
        assertNull(model.state.value.publishError)
    }

    @Test fun repositoryFailuresAreSurfacedAndRefreshCanRecover() = runTest {
        var failLoad = true
        val model = viewModel(object : CommunityRepository by community {
            override suspend fun getPosts() = if (failLoad) error("load failed") else community.getPosts()
            override suspend fun createPost(post: CommunityPost): CommunityPost = error("create failed")
            override suspend fun reportPost(id: UUID): Unit = error("report failed")
        })
        model.refresh()
        assertNotNull(model.state.value.loadError)
        failLoad = false
        model.refresh()
        val posts = model.state.value.posts
        assertNull(model.state.value.loadError)
        assertFalse(model.publish(user, "Nova publicação", "Olá", "Apartamento"))
        assertNotNull(model.state.value.publishError)
        model.report(posts.first().id)
        assertNotNull(model.state.value.actionError)
        assertFalse(model.state.value.actionInProgress)
        assertEquals(posts, model.state.value.posts)
    }

    @Test fun residentPublishSkipsApartmentLookupWhenServerDerivesAuthor() = runTest {
        val failingApartments = object : com.condohub.android.domain.ApartmentRepository {
            override suspend fun getApartment(id: UUID) = error("should not query apartment")
            override suspend fun getApartmentByUser(userId: UUID) = error("should not query apartment")
            override suspend fun updateApartment(apartment: com.condohub.android.domain.Apartment) = error("unused")
        }
        val model = CommunityViewModel(community, failingApartments, clock, serverDerivesResidentAuthor = true)
        assertTrue(model.publish(user, "Nova publicação", "Olá da API", "Apartamento"))
        assertEquals("Olá da API", model.state.value.posts.first().body)
    }
}
