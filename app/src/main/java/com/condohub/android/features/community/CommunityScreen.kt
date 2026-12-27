package com.condohub.android.features.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.design.Card
import com.condohub.android.domain.ApartmentRepository
import com.condohub.android.domain.Apartment
import com.condohub.android.features.shared.StaffApartmentPicker
import com.condohub.android.domain.CommunityPost
import com.condohub.android.domain.CommunityRepository
import com.condohub.android.domain.User
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch
import java.util.UUID

private val apartmentSelectionSaver = listSaver<Apartment?, String>(
    save = { apartment ->
        apartment?.let { listOf(it.id.toString(), it.number, it.building, it.floor.toString()) }.orEmpty()
    },
    restore = { (id, number, building, floor) -> Apartment(UUID.fromString(id), number, building, floor.toInt()) },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    repository: CommunityRepository, apartmentRepository: ApartmentRepository, user: User?,
    loadApartments: (suspend (String) -> List<Apartment>)?,
    serverDerivesResidentAuthor: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val viewModel = remember(repository, apartmentRepository, serverDerivesResidentAuthor) {
        CommunityViewModel(repository, apartmentRepository, serverDerivesResidentAuthor = serverDerivesResidentAuthor)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showComposer by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var reportId by rememberSaveable { mutableStateOf<String?>(null) }
    var apartment by rememberSaveable(stateSaver = apartmentSelectionSaver) { mutableStateOf<Apartment?>(null) }
    val title = stringResource(R.string.community_post_title)
    val apartmentLabel = stringResource(R.string.apartment)

    LaunchedEffect(viewModel) { viewModel.refresh() }
    Column(
        Modifier.fillMaxSize().testTag("screen.community").padding(horizontal = Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(stringResource(R.string.community), Modifier.padding(top = Spacing.lg), style = CondoTypography.largeTitle)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.community_board), Modifier.weight(1f), style = CondoTypography.sectionTitle)
            if (user != null) {
                TextButton({ showComposer = true }, Modifier.testTag("community.create")) {
                    Text(stringResource(R.string.create_post))
                }
            }
        }
        state.actionError?.let { ErrorBanner(it, viewModel::dismissReportError) }
        if (state.initialLoad) {
            LoadingView()
        } else {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { scope.launch { viewModel.refresh() } },
                modifier = Modifier.weight(1f).testTag("community.feed"),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    state.loadError?.let { error -> item { ErrorView(error, onRetry = { scope.launch { viewModel.refresh() } }) } }
                    if (state.posts.isEmpty() && state.loadError == null) item {
                        EmptyState(Icons.Filled.Groups, stringResource(R.string.no_posts), stringResource(R.string.community_empty_hint))
                    }
                    items(state.posts, key = { it.id.toString() }) { post ->
                        CommunityPostCard(post, !state.isRefreshing && !state.actionInProgress) { reportId = post.id.toString() }
                    }
                }
            }
        }
    }
    if (showComposer && user != null) {
        val close = {
            if (!state.actionInProgress) {
                showComposer = false
                draft = ""
                apartment = null
                viewModel.dismissPublishError()
            }
        }
        ModalBottomSheet(onDismissRequest = close) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.page).testTag("community.composer"),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(title, style = CondoTypography.sectionTitle)
                loadApartments?.let { StaffApartmentPicker(it, apartment, { apartment = it }, !state.actionInProgress) }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().testTag("community.draft"),
                    label = { Text(stringResource(R.string.community_post_prompt)) },
                    minLines = 4,
                    enabled = !state.actionInProgress,
                )
                state.publishError?.let { ErrorBanner(it, viewModel::dismissPublishError) }
                PrimaryButton(
                    stringResource(R.string.community_publish),
                    onClick = {
                        scope.launch {
                            if (viewModel.publish(user, title, draft, apartmentLabel, apartment)) {
                                showComposer = false
                                draft = ""
                                apartment = null
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("community.publish"),
                    enabled = (serverDerivesResidentAuthor || loadApartments == null || apartment != null) &&
                        draft.isNotBlank() && !state.isRefreshing && !state.actionInProgress,
                    isLoading = state.actionInProgress,
                )
                SecondaryButton(stringResource(R.string.cancel), close, Modifier.fillMaxWidth(), enabled = !state.actionInProgress)
            }
        }
    }
    state.posts.firstOrNull { it.id.toString() == reportId }?.let { post ->
        AlertDialog(
            onDismissRequest = { reportId = null },
            title = { Text(stringResource(R.string.report_post)) },
            text = { Text(stringResource(R.string.community_report_confirm, post.title)) },
            confirmButton = {
                TextButton(onClick = {
                    reportId = null
                    scope.launch { viewModel.report(post.id) }
                }, modifier = Modifier.testTag("community.report.confirm")) {
                    Text(stringResource(R.string.report_post))
                }
            },
            dismissButton = { TextButton({ reportId = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun CommunityPostCard(post: CommunityPost, canReport: Boolean, onReport: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("community.post.${post.id}")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                IconBadge(Icons.Filled.Person, CondoTheme.colors.brandPrimary)
                Column(Modifier.weight(1f)) {
                    Text(post.authorName, style = CondoTypography.headline)
                    val date = Formatter.shared.formatRelativeDate(post.createdAt)
                    Text(listOf(post.authorApartment, date).filter { it.isNotBlank() }.joinToString(" · "),
                        style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText)
                }
            }
            Text(post.title, style = CondoTypography.headline)
            Text(post.body)
            if (post.isReported) {
                StatusBadge(stringResource(R.string.community_reported), StatusColor.NEUTRAL)
            } else {
                TextButton(onReport, Modifier.testTag("community.report.${post.id}"), enabled = canReport) {
                    Text(stringResource(R.string.report_post))
                }
            }
        }
    }
}
