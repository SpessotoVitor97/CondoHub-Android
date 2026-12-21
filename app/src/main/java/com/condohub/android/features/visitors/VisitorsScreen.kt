package com.condohub.android.features.visitors

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.design.*
import com.condohub.android.domain.Visitor
import com.condohub.android.domain.Apartment
import com.condohub.android.domain.VisitorStatus
import com.condohub.android.domain.VisitorType
import com.condohub.android.features.FeatureAvatar
import com.condohub.android.features.FeatureDetailRow
import com.condohub.android.features.FeatureHeader
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch

@Composable
fun VisitorsScreen(viewModel: VisitorsViewModel, loadApartments: (suspend (String) -> List<Apartment>)?, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val formatter = remember(viewModel) { Formatter(viewModel.clock) }
    val visitors = viewModel.filteredVisitors(state)
    val error = state.error

    LaunchedEffect(viewModel) { viewModel.loadVisitors() }

    AppPageBackground(Modifier.testTag("screen.visitors")) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FeatureHeader("Visitantes", onBack) {
                IconButton({ viewModel.openAddVisitor(loadApartments != null) }, Modifier.testTag("visitors.add"), enabled = state.hasLoadedVisitors) {
                    Icon(Icons.Default.Add, contentDescription = "Novo visitante")
                }
            }
            FilterTabs(VisitorTab.entries, state.selectedTab, viewModel::selectTab, VisitorTab::label,
                Modifier.padding(horizontal = Spacing.page))
            when {
                state.isLoading -> LoadingView(message = "Carregando visitantes...")
                error != null && !state.hasLoadedVisitors ->
                    ErrorView(error, onRetry = { scope.launch { viewModel.loadVisitors() } })
                else -> {
                    if (error != null && !state.showingAddVisitor) {
                        ErrorBanner(error, viewModel::clearError, Modifier.padding(horizontal = Spacing.page))
                    }
                    if (visitors.isEmpty()) {
                        EmptyState(Icons.Default.Groups, "Nenhum visitante",
                            if (state.selectedTab == VisitorTab.UPCOMING) "Não há visitantes agendados."
                            else "Não há histórico de visitantes.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = Spacing.page, vertical = Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            items(visitors, key = { it.id }) { visitor ->
                                VisitorRow(visitor, formatter, { viewModel.selectVisitor(visitor) },
                                    { viewModel.requestCancelVisitor(visitor) })
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedVisitor?.let { VisitorDetailSheet(it, formatter, viewModel::dismissVisitorDetail) }
    if (state.showingAddVisitor) {
        AddVisitorSheet(viewModel.clock, error, state.createdVisitor, loadApartments, viewModel::addVisitor, viewModel::dismissAddVisitor)
    }
    if (state.showingDeleteAlert) {
        val visitor = checkNotNull(state.visitorToDelete)
        AlertDialog(
            onDismissRequest = viewModel::dismissCancelAlert,
            title = { Text("Cancelar visitante") },
            text = { Text("Tem certeza que deseja cancelar este visitante?") },
            confirmButton = {
                TextButton({
                    viewModel.dismissCancelAlert()
                    scope.launch { viewModel.cancelVisitor(visitor) }
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton(viewModel::dismissCancelAlert) { Text("Voltar") } },
        )
    }
}

@Composable
private fun VisitorRow(visitor: Visitor, formatter: Formatter, onSelect: () -> Unit, onCancel: () -> Unit) {
    Card(Modifier.fillMaxWidth(), padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisitorAvatar(visitor.visitorType)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(visitor.name, style = CondoTypography.headline)
                Text(visitor.visitorType.displayName, style = CondoTypography.callout)
                Text(formatter.formatDateTime(visitor.arrivalDate), style = CondoTypography.caption1,
                    color = CondoTheme.colors.secondaryText)
            }
            StatusBadge(visitor.status.displayName, visitor.status.badgeColor)
        }
        if (visitor.canBeCancelled) {
            TextButton(onCancel, Modifier.align(Alignment.End).padding(end = Spacing.sm)) {
                Text("Cancelar visita", color = CondoTheme.colors.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VisitorDetailSheet(visitor: Visitor, formatter: Formatter, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CondoTheme.colors.background) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.page),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            VisitorAvatar(visitor.visitorType, large = true)
            Text(visitor.name, style = CondoTypography.title3)
            StatusBadge(visitor.status.displayName, visitor.status.badgeColor)
            Card(Modifier.fillMaxWidth()) {
                Text("Código de acesso", style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText)
                Text(visitor.accessCode.ifBlank { "Gerado na chegada" },
                    style = CondoTypography.title3, fontFamily = FontFamily.Monospace)
                if (visitor.accessCode.isNotBlank()) CopyVisitorCode(visitor.accessCode, "Copiado!")
            }
            Card(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    FeatureDetailRow("Tipo", visitor.visitorType.displayName)
                    FeatureDetailRow("Telefone", visitor.phone)
                    FeatureDetailRow("Data de chegada", formatter.formatDateTime(visitor.arrivalDate))
                    FeatureDetailRow("Data de expiração", formatter.formatDateTime(visitor.expirationDate))
                    visitor.vehicle?.takeIf { it.isNotBlank() }?.let { FeatureDetailRow("Veículo", it) }
                    visitor.notes?.takeIf { it.isNotBlank() }?.let { FeatureDetailRow("Observações", it) }
                }
            }
            SecondaryButton("Fechar", onDismiss, Modifier.testTag("feature.close"))
        }
    }
}

@Composable
internal fun CopyVisitorCode(code: String, copiedLabel: String) {
    val context = LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }
    TextButton({
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Código de acesso", code))
        copied = true
    }) { Text(if (copied) copiedLabel else "Copiar código") }
}

@Composable
private fun VisitorAvatar(type: VisitorType, large: Boolean = false) {
    val icon = when (type) {
        VisitorType.GUEST -> Icons.Default.Person
        VisitorType.DELIVERY -> Icons.Default.Inventory2
        VisitorType.SERVICE -> Icons.Default.Build
        VisitorType.FAMILY -> Icons.Default.Favorite
    }
    FeatureAvatar(icon, if (type == VisitorType.SERVICE) CondoTheme.colors.warning else Color(0xFF007AF5),
        if (large) 72.dp else 48.dp)
}

private val VisitorStatus.badgeColor
    get() = when (this) {
        VisitorStatus.PENDING -> StatusColor.WARNING
        VisitorStatus.ACTIVE -> StatusColor.SUCCESS
        VisitorStatus.COMPLETED, VisitorStatus.CANCELLED -> StatusColor.NEUTRAL
    }
