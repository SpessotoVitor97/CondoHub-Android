package com.condohub.android.features.community

import com.condohub.android.domain.ApartmentRepository
import com.condohub.android.domain.Apartment
import com.condohub.android.domain.AppError
import com.condohub.android.domain.CommunityCategory
import com.condohub.android.domain.CommunityPost
import com.condohub.android.domain.CommunityRepository
import com.condohub.android.domain.User
import com.condohub.android.domain.UserRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.util.UUID

internal data class CommunityUiState(
    val posts: List<CommunityPost> = emptyList(),
    val initialLoad: Boolean = true,
    val isRefreshing: Boolean = false,
    val actionInProgress: Boolean = false,
    val loadError: AppError? = null,
    val actionError: AppError? = null,
    val publishError: AppError? = null,
)

internal class CommunityViewModel(
    private val repository: CommunityRepository,
    private val apartmentRepository: ApartmentRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val serverDerivesResidentAuthor: Boolean = false,
) {
    private val mutableState = MutableStateFlow(CommunityUiState())
    val state = mutableState.asStateFlow()

    suspend fun refresh() {
        if (state.value.isRefreshing || state.value.actionInProgress) return
        mutableState.update { it.copy(isRefreshing = true, loadError = null) }
        try {
            val posts = repository.getPosts()
            mutableState.update { it.copy(posts = posts) }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutableState.update { it.copy(loadError = AppError.Data("Não foi possível carregar o mural.")) }
        } finally {
            mutableState.update { it.copy(initialLoad = false, isRefreshing = false) }
        }
    }

    suspend fun publish(user: User, title: String, draft: String, apartmentLabel: String, selectedApartment: Apartment? = null): Boolean {
        if (state.value.isRefreshing || state.value.actionInProgress || draft.isBlank()) return false
        mutableState.update { it.copy(actionInProgress = true, publishError = null) }
        return try {
            val authorApartment = when {
                selectedApartment != null -> selectedApartment.number
                serverDerivesResidentAuthor && user.role == UserRole.RESIDENT -> ""
                else -> user.apartmentId?.let { apartmentRepository.getApartment(it) }?.let { "$apartmentLabel ${it.number}" }.orEmpty()
            }
            val post = repository.createPost(
                CommunityPost(
                    title = title, body = draft.trim(), category = CommunityCategory.GENERAL,
                    authorName = user.name,
                    authorApartment = authorApartment,
                    createdAt = clock.instant(),
                    apartmentId = selectedApartment?.id,
                ),
            )
            mutableState.update { it.copy(posts = listOf(post) + it.posts.filterNot { item -> item.id == post.id }) }
            true
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutableState.update { it.copy(publishError = AppError.Data("Não foi possível publicar no mural.")) }
            false
        } finally {
            mutableState.update { it.copy(actionInProgress = false) }
        }
    }

    suspend fun report(id: UUID) {
        if (state.value.isRefreshing || state.value.actionInProgress) return
        mutableState.update { it.copy(actionInProgress = true, actionError = null) }
        try {
            repository.reportPost(id)
            mutableState.update { state ->
                state.copy(posts = state.posts.map { if (it.id == id) it.copy(isReported = true) else it })
            }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutableState.update { it.copy(actionError = AppError.Data("Não foi possível denunciar a publicação.")) }
        } finally {
            mutableState.update { it.copy(actionInProgress = false) }
        }
    }

    fun dismissReportError() { mutableState.update { it.copy(actionError = null) } }
    fun dismissPublishError() { mutableState.update { it.copy(publishError = null) } }
}
