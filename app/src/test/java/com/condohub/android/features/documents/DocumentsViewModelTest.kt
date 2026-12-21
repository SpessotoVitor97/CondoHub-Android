package com.condohub.android.features.documents

import com.condohub.android.data.DemoSessionStore
import com.condohub.android.data.MockDocumentRepository
import com.condohub.android.domain.Document
import com.condohub.android.domain.DocumentCategory
import com.condohub.android.domain.DocumentRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class DocumentsViewModelTest {
    private val repository = MockDocumentRepository(DemoSessionStore())

    @Test fun loadsDocumentsAndCombinesCaseInsensitiveSearchWithCategory() = runTest {
        val model = DocumentsViewModel(repository)
        model.load()
        val state = model.state.value
        assertFalse(state.isLoading)
        assertEquals(repository.getDocuments(), state.filtered("", null))
        val rules = repository.getDocumentsByCategory(DocumentCategory.RULES)
        assertTrue(rules.isNotEmpty())
        assertEquals(rules, state.filtered("  REGIMENTO  ", DocumentCategory.RULES))
        assertEquals(rules, state.filtered("regras do condomínio", null))
        assertTrue(state.filtered("regimento", DocumentCategory.FORMS).isEmpty())
    }

    @Test fun errorClearsOnRetryWithEmptyResults() = runTest {
        var fail = true
        val model = DocumentsViewModel(object : DocumentRepository by repository {
            override suspend fun getDocuments(): List<Document> = if (fail) error("load failed") else emptyList()
        })
        model.load()
        assertFalse(model.state.value.isLoading)
        assertNotNull(model.state.value.error)
        fail = false
        model.load()
        assertNull(model.state.value.error)
        assertTrue(model.state.value.filtered("", null).isEmpty())
    }
}
