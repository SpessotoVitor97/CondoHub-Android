package com.condohub.android.features.deliveries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.design.*
import com.condohub.android.domain.AppError
import com.condohub.android.domain.Delivery
import com.condohub.android.domain.DeliveryStatus
import com.condohub.android.features.FeatureAvatar
import com.condohub.android.features.FeatureDetailRow
import com.condohub.android.features.FeatureHeader
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch

@Composable
fun DeliveriesScreen(viewModel: DeliveriesViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val load = { scope.launch { viewModel.loadDeliveries() }; Unit }
    val pickUp: (Delivery) -> Unit = { scope.launch { viewModel.markAsPickedUp(it) } }
    val deliveries = viewModel.filteredDeliveries(state)

    LaunchedEffect(viewModel) { viewModel.loadDeliveries() }

    AppPageBackground(Modifier.testTag("screen.deliveries")) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FeatureHeader("Encomendas", onBack)
            FilterTabs(DeliveryTab.entries, state.selectedTab, viewModel::selectTab, DeliveryTab::label,
                Modifier.padding(horizontal = Spacing.page))
            val error = state.error
            when {
                state.isLoading -> LoadingView(message = "Carregando encomendas...")
                error != null && state.selectedDelivery == null && deliveries.isEmpty() -> ErrorView(error, onRetry = load)
                else -> {
                    if (error != null && state.selectedDelivery == null) {
                        ErrorBanner(error, viewModel::clearError, Modifier.padding(horizontal = Spacing.page))
                    }
                    if (deliveries.isEmpty()) {
                        EmptyState(Icons.Default.Inventory2, "Nenhuma encomenda",
                            if (state.selectedTab == DeliveryTab.ACTIVE) "Você não tem encomendas ativas."
                            else "Não há histórico de encomendas.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = Spacing.page, vertical = Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            items(deliveries, key = { it.id }) { delivery ->
                                DeliveryRow(delivery, { viewModel.selectDelivery(delivery) },
                                    { pickUp(delivery) }, state.isMarkingPickedUp, viewModel.canMarkAsPickedUp(delivery))
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedDelivery?.let { delivery ->
        DeliveryDetailSheet(delivery, viewModel.statusMessage(delivery), state.isMarkingPickedUp, state.error, viewModel::clearError,
            canPickUp = viewModel.canMarkAsPickedUp(delivery),
            onDismiss = { viewModel.dismissDeliveryDetail(); viewModel.clearError() },
            onPickUp = { pickUp(delivery) })
    }
}

@Composable
private fun DeliveryRow(delivery: Delivery, onSelect: () -> Unit, onPickUp: () -> Unit, busy: Boolean, canPickUp: Boolean) {
    Card(Modifier.fillMaxWidth(), padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeliveryAvatar(delivery.status)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(delivery.company, style = CondoTypography.headline)
                Text(delivery.trackingNumber, style = CondoTypography.callout)
                Text(Formatter.shared.formatRelativeDate(delivery.receivedAt), style = CondoTypography.caption1,
                    color = CondoTheme.colors.secondaryText)
            }
            StatusBadge(delivery.status.displayName, delivery.status.badgeColor)
        }
        if (canPickUp) {
            TextButton(onPickUp, Modifier.align(Alignment.End).padding(end = Spacing.sm), enabled = !busy) {
                Text("Retirar")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeliveryDetailSheet(
    delivery: Delivery, statusMessage: String, busy: Boolean, error: AppError?, clearError: () -> Unit,
    canPickUp: Boolean, onDismiss: () -> Unit, onPickUp: () -> Unit,
) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CondoTheme.colors.background) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.page),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            DeliveryAvatar(delivery.status, large = true)
            Text(delivery.company, style = CondoTypography.title3)
            StatusBadge(delivery.status.displayName, delivery.status.badgeColor)
            Text(statusMessage, style = CondoTypography.callout, color = CondoTheme.colors.secondaryText)
            if (error != null) ErrorBanner(error, clearError)
            Card(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    FeatureDetailRow("Rastreamento", delivery.trackingNumber)
                    FeatureDetailRow("Empresa", delivery.company)
                    FeatureDetailRow("Recebido em", Formatter.shared.formatDateTime(delivery.receivedAt))
                    delivery.pickupAt?.let { FeatureDetailRow("Retirado em", Formatter.shared.formatDateTime(it)) }
                }
            }
            if (canPickUp) {
                PrimaryButton("Marcar como retirado", onPickUp, isLoading = busy)
            }
            SecondaryButton("Fechar", onDismiss, Modifier.testTag("feature.close"))
        }
    }
}

@Composable
private fun DeliveryAvatar(status: DeliveryStatus, large: Boolean = false) {
    val colors = CondoTheme.colors
    val tint = when (status) {
        DeliveryStatus.EXPECTED -> colors.warning
        DeliveryStatus.RECEIVED -> colors.info
        DeliveryStatus.READY_FOR_PICKUP -> colors.success
        DeliveryStatus.PICKED_UP -> colors.secondaryText
    }
    FeatureAvatar(Icons.Default.Inventory2, tint, if (large) 72.dp else 48.dp)
}

private val DeliveryStatus.badgeColor
    get() = when (this) {
        DeliveryStatus.EXPECTED -> StatusColor.WARNING
        DeliveryStatus.RECEIVED -> StatusColor.INFO
        DeliveryStatus.READY_FOR_PICKUP -> StatusColor.SUCCESS
        DeliveryStatus.PICKED_UP -> StatusColor.NEUTRAL
    }
