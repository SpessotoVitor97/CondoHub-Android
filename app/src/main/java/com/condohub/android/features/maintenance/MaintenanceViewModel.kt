package com.condohub.android.features.maintenance

import androidx.lifecycle.ViewModel
import java.util.UUID
import com.condohub.android.domain.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock

internal class MaintenanceViewModel(
    private val repository: MaintenanceRepository,
    private val useCase: MaintenanceUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val mutations = Mutex()

    suspend fun requests() = repository.getMaintenanceRequests()

    fun active(requests: List<MaintenanceRequest>) = useCase.getActiveRequests(requests)

    fun history(requests: List<MaintenanceRequest>) = requests.filter {
        it.status == MaintenanceStatus.COMPLETED || it.status == MaintenanceStatus.CANCELLED
    }.sortedByDescending { it.createdAt }

    fun canCreate(requests: List<MaintenanceRequest>) = useCase.canCreateNewRequest(requests)

    suspend fun create(
        category: MaintenanceCategory,
        title: String,
        description: String,
        priority: MaintenancePriority,
        apartmentId: UUID? = null,
    ): MaintenanceRequest = mutations.withLock {
        if (title.isBlank() || description.isBlank()) {
            throw AppError.Validation("Informe o título e a descrição.")
        }
        if (!canCreate(requests().filter { apartmentId == null || it.apartmentId == apartmentId })) {
            throw AppError.Validation("Você já tem 3 solicitações ativas.")
        }
        repository.createMaintenanceRequest(MaintenanceRequest(
            category = category,
            title = title.trim(),
            requestDescription = description.trim(),
            priority = priority,
            createdAt = clock.instant(),
            status = MaintenanceStatus.REPORTED,
            apartmentId = apartmentId,
        ))
    }

    fun canCancel(request: MaintenanceRequest) =
        request.status == MaintenanceStatus.REPORTED || request.status == MaintenanceStatus.UNDER_REVIEW

    suspend fun cancel(request: MaintenanceRequest) = mutations.withLock {
        if (canCancel(repository.getMaintenanceRequest(request.id))) {
            repository.cancelMaintenanceRequest(request.id)
        }
    }
}
