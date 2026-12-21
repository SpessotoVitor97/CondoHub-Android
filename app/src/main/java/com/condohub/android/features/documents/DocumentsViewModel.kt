package com.condohub.android.features.documents

import com.condohub.android.domain.AppError
import com.condohub.android.domain.Document
import com.condohub.android.domain.DocumentCategory
import com.condohub.android.domain.DocumentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class DocumentsUiState(
    val documents: List<Document> = emptyList(),
    val isLoading: Boolean = true,
    val error: AppError? = null,
) {
    fun filtered(query: String, category: DocumentCategory?): List<Document> {
        val search = query.trim()
        return documents.filter {
            (category == null || it.category == category) &&
                (it.title.contains(search, ignoreCase = true) || it.category.displayName.contains(search, ignoreCase = true))
        }
    }
}

internal class DocumentsViewModel(private val repository: DocumentRepository) {
    private val mutableState = MutableStateFlow(DocumentsUiState())
    val state = mutableState.asStateFlow()

    suspend fun load() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        try {
            val documents = repository.getDocuments()
            mutableState.update { it.copy(documents = documents) }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutableState.update { it.copy(error = AppError.Data("Não foi possível carregar os documentos.")) }
        } finally {
            mutableState.update { it.copy(isLoading = false) }
        }
    }
}
