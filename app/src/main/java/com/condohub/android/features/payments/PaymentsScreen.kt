package com.condohub.android.features.payments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreditCard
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
import com.condohub.android.domain.Payment
import com.condohub.android.domain.PaymentMethod
import com.condohub.android.domain.PaymentStatus
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(viewModel: PaymentsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var checkout by rememberSaveable { mutableStateOf(false) }
    val selected = state.payments.firstOrNull { it.id.toString() == selectedId }
    val formatter = Formatter.shared

    LaunchedEffect(viewModel) { viewModel.loadPayments() }
    LazyColumn(
        Modifier.fillMaxSize().testTag("screen.payments"),
        contentPadding = PaddingValues(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.payments), style = CondoTypography.largeTitle)
        }
        item {
            Text(
                stringResource(when {
                    viewModel.isDemo -> R.string.payments_demo
                    viewModel.offersSimulatedCheckout -> R.string.payments_simulated_notice
                    else -> R.string.payments_checkout_resident_only
                }),
                color = CondoTheme.colors.secondaryText,
            )
        }
        when {
            state.isLoading -> item { LoadingView() }
            state.loadError != null -> item {
                ErrorView(requireNotNull(state.loadError), onRetry = { scope.launch { viewModel.loadPayments() } })
            }
            else -> {
                item {
                    Card(Modifier.fillMaxWidth().testTag("payments.balance")) {
                        Text(stringResource(R.string.outstanding_balance), style = CondoTypography.headline)
                        Text(formatter.formatCurrency(state.outstandingBalance), style = CondoTypography.largeTitle)
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            Text(stringResource(R.string.payments_pending_count, state.pendingCount))
                            Text(stringResource(R.string.payments_overdue_count, state.overdueCount))
                        }
                    }
                }
                item {
                    val pending = stringResource(R.string.payments_pending)
                    val overdue = stringResource(R.string.payments_overdue)
                    val history = stringResource(R.string.payments_history_tab)
                    FilterTabs(PaymentFilter.entries, state.filter, viewModel::selectFilter, {
                        when (it) {
                            PaymentFilter.PENDING -> pending
                            PaymentFilter.OVERDUE -> overdue
                            PaymentFilter.HISTORY -> history
                        }
                    }, Modifier.testTag("payments.filters"))
                }
                if (state.visiblePayments.isEmpty()) item {
                    EmptyState(Icons.Filled.CreditCard, stringResource(R.string.payments_empty), stringResource(R.string.no_items))
                }
                items(state.visiblePayments, key = { it.id.toString() }) { payment ->
                    Card(
                        Modifier.fillMaxWidth().testTag("payments.invoice.${payment.id}").clickable {
                            selectedId = payment.id.toString()
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            IconBadge(Icons.Filled.CreditCard, CondoTheme.colors.brandPrimary)
                            Column(Modifier.weight(1f)) {
                                Text(payment.referenceMonth, style = CondoTypography.headline)
                                Text(formatter.formatDate(payment.dueDate), color = CondoTheme.colors.secondaryText)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatter.formatCurrency(payment.amount), style = CondoTypography.headline)
                                PaymentStatusBadge(payment)
                            }
                        }
                    }
                }
            }
        }
    }
    if (selected != null) {
        val showPaymentMethods = viewModel.shouldShowPaymentMethods(checkout, selected)
        val sheetTag = when {
            state.receipt != null -> "payments.receipt"
            showPaymentMethods -> "payments.methods"
            else -> "payments.detail"
        }
        val close = {
            if (!state.isProcessing) {
                selectedId = null
                checkout = false
                viewModel.dismissCheckout()
            }
        }
        ModalBottomSheet(onDismissRequest = close) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = Spacing.page, end = Spacing.page, bottom = Spacing.lg)
                    .testTag(sheetTag),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                when {
                    state.receipt != null -> {
                        Text(stringResource(R.string.payments_receipt), style = CondoTypography.sectionTitle)
                        Invoice(requireNotNull(state.receipt))
                        Text(stringResource(if (viewModel.isDemo) R.string.payments_receipt_demo else R.string.payments_simulated_receipt))
                        PrimaryButton(stringResource(R.string.done), close, Modifier.fillMaxWidth().testTag("payments.receipt.done"))
                    }
                    showPaymentMethods -> {
                        Text(stringResource(R.string.payments_simulate), style = CondoTypography.sectionTitle)
                        Text(formatter.formatCurrency(selected.amount), style = CondoTypography.largeTitle)
                        Text(stringResource(if (viewModel.isDemo) R.string.payments_demo else R.string.payments_simulated_notice))
                        PaymentMethod.entries.forEach { method ->
                            SecondaryButton(
                                method.displayName,
                                { scope.launch { viewModel.processPayment(selected.id, method) } },
                                Modifier.fillMaxWidth().testTag("payments.method.${method.wireValue}"),
                                enabled = !state.isProcessing,
                            )
                        }
                        if (state.isProcessing) LoadingView()
                        state.paymentError?.let { ErrorBanner(it, viewModel::dismissCheckout, Modifier.testTag("payments.error")) }
                        SecondaryButton(stringResource(R.string.cancel), close, Modifier.fillMaxWidth(), enabled = !state.isProcessing)
                    }
                    else -> {
                        Text(stringResource(R.string.invoice_details), style = CondoTypography.sectionTitle)
                        Invoice(selected)
                        if (viewModel.canProcessPayment(selected)) {
                            PrimaryButton(
                                stringResource(R.string.pay_now), { checkout = true },
                                Modifier.fillMaxWidth().testTag("payments.pay"),
                            )
                        }
                        SecondaryButton(stringResource(R.string.dismiss), close, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun Invoice(payment: Payment) {
    val formatter = Formatter.shared
    Text(payment.referenceMonth, style = CondoTypography.headline)
    Text(formatter.formatCurrency(payment.amount), style = CondoTypography.largeTitle)
    PaymentStatusBadge(payment)
    Text("${stringResource(R.string.due_date)}: ${formatter.formatDate(payment.dueDate)}")
    payment.paidDate?.let { Text("${stringResource(R.string.payments_paid_at)}: ${formatter.formatDate(it)}") }
    payment.paymentMethod?.let { Text("${stringResource(R.string.payment_method)}: ${it.displayName}") }
}

@Composable
private fun PaymentStatusBadge(payment: Payment) {
    StatusBadge(
        payment.status.displayName,
        when (payment.status) {
            PaymentStatus.PENDING -> StatusColor.WARNING
            PaymentStatus.OVERDUE -> StatusColor.ERROR
            PaymentStatus.PAID -> StatusColor.SUCCESS
            PaymentStatus.CANCELLED -> StatusColor.NEUTRAL
        },
    )
}
