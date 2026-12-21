package com.condohub.android.features.documents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.design.Card
import com.condohub.android.domain.DocumentCategory
import com.condohub.android.domain.DocumentRepository
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(repository: DocumentRepository, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<DocumentCategory?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val viewModel = remember(repository) { DocumentsViewModel(repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val selected = state.documents.firstOrNull { it.id.toString() == selectedId }
    val visibleDocuments = state.filtered(query, category)
    val formatter = Formatter.shared

    LaunchedEffect(viewModel) { viewModel.load() }

    Column(
        Modifier.fillMaxSize().testTag("screen.documents").padding(horizontal = Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        Text(stringResource(R.string.documents), style = CondoTypography.largeTitle)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().testTag("documents.search"),
            label = { Text(stringResource(R.string.documents_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
        )
        val all = stringResource(R.string.documents_all)
        FilterTabs(listOf(null) + DocumentCategory.entries, category, { category = it },
            { it?.displayName ?: all }, Modifier.testTag("documents.categories"))
        when {
            state.isLoading -> LoadingView()
            state.error != null -> ErrorView(requireNotNull(state.error), onRetry = { scope.launch { viewModel.load() } })
            visibleDocuments.isEmpty() -> EmptyState(
                Icons.Filled.Description, stringResource(R.string.no_documents), stringResource(R.string.documents_no_matches),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(visibleDocuments, key = { it.id.toString() }) { document ->
                    Card(
                        Modifier.fillMaxWidth().testTag("documents.item.${document.id}")
                            .clickable { selectedId = document.id.toString() },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            IconBadge(Icons.Filled.Description, CondoTheme.colors.brandPrimary)
                            Column(Modifier.weight(1f)) {
                                Text(document.title, style = CondoTypography.headline)
                                Text(document.category.displayName, color = CondoTheme.colors.secondaryText)
                                Text(formatter.formatDate(document.date), style = CondoTypography.caption1)
                            }
                        }
                    }
                }
            }
        }
    }
    if (selected != null) {
        ModalBottomSheet(onDismissRequest = { selectedId = null }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.page).testTag("documents.detail"),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                IconBadge(Icons.Filled.Description, CondoTheme.colors.brandPrimary)
                Text(selected.title, style = CondoTypography.sectionTitle)
                Text("${stringResource(R.string.category)}: ${selected.category.displayName}")
                Text("${stringResource(R.string.documents_uploaded)}: ${formatter.formatDate(selected.date)}")
                Text("${stringResource(R.string.documents_file_type)}: ${selected.fileType}")
                Text("${stringResource(R.string.documents_size)}: ${formatter.formatFileSize(selected.fileSize)}")
                SecondaryButton(stringResource(R.string.dismiss), { selectedId = null }, Modifier.fillMaxWidth())
            }
        }
    }
}
