package com.condohub.android.features.maintenance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.domain.*
import com.condohub.android.features.shared.*
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch

@Composable
internal fun MaintenanceScreen(model: MaintenanceViewModel, loadApartments: (suspend (String) -> List<Apartment>)?, onBack: () -> Unit) {
    var history by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val loaded by produceState<Result<List<MaintenanceRequest>>?>(null, model, version) {
        value = featureResult("Não foi possível carregar as solicitações.") { model.requests() }
    }
    val requests = loaded?.getOrNull().orEmpty()
    val selected = requests.find { it.id.toString() == selectedId }
    if (adding) {
        AddMaintenanceScreen(model, loadApartments, onClose = { adding = false }, onSaved = {
            adding = false
            history = false
            version++
        })
    } else if (selected != null) {
        MaintenanceDetailScreen(selected, model.canCancel(selected), { selectedId = null }) {
            model.cancel(selected)
            selectedId = null
            history = true
            version++
        }
    } else {
        val visible = if (history) model.history(requests) else model.active(requests)
        val canCreate = loaded?.isSuccess == true && (loadApartments != null || model.canCreate(requests))
        FeaturePage(stringResource(R.string.maintenance), "screen.maintenance", onBack, action = {
            IconButton({ adding = true }, enabled = canCreate) { Icon(Icons.Default.Add, "Nova solicitação") }
        }) {
            FilterTabs(listOf(false, true), history, { history = it }, { if (it) "Histórico" else "Ativas" })
            if (loaded?.isSuccess == true && !canCreate) {
                Text("Você já tem 3 solicitações ativas.", color = CondoTheme.colors.secondaryText)
            }
            val error = loaded?.appError()
            when {
                loaded == null -> LoadingView()
                error != null -> ErrorView(error, onRetry = { version++ })
                visible.isEmpty() -> EmptyState(
                    Icons.Default.Build, "Nenhuma solicitação",
                    if (history) "Não há histórico de manutenção." else "Você não tem solicitações ativas.",
                )
                else -> visible.forEach { request ->
                    Card(Modifier.fillMaxWidth().clickable { selectedId = request.id.toString() }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Default.Build, CondoTheme.colors.brandPrimary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Text(request.title, style = CondoTypography.headline)
                                Text(Formatter.shared.formatRelativeDate(request.createdAt), style = CondoTypography.callout)
                                MaintenanceBadges(request)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MaintenanceBadges(request: MaintenanceRequest) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        StatusBadge(request.category.displayName, StatusColor.NEUTRAL, Modifier.weight(1f, fill = false))
        StatusBadge(request.priority.displayName, request.priority.badgeColor(), Modifier.weight(1f, fill = false))
    }
    StatusBadge(request.status.displayName, request.status.badgeColor())
}

@Composable
private fun MaintenanceDetailScreen(
    request: MaintenanceRequest,
    canCancel: Boolean,
    onBack: () -> Unit,
    onCancel: suspend () -> Unit,
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(onBack = { if (!busy) onBack() })
    FeaturePage("Detalhes da solicitação", "screen.maintenance.detail", { if (!busy) onBack() }) {
        Card(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(request.title, style = CondoTypography.title2)
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) { MaintenanceBadges(request) }
                FeatureField("Solicitado em", Formatter.shared.formatDateTime(request.createdAt))
                request.scheduledAt?.let { FeatureField("Agendado para", Formatter.shared.formatDateTime(it)) }
                FeatureField("Descrição", request.requestDescription)
                request.staffComment?.let { FeatureField("Comentário da equipe", it) }
            }
        }
        error?.let { ErrorBanner(it, { error = null }) }
        if (canCancel) {
            OutlinedButton({ confirm = true }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text("Cancelar solicitação", color = CondoTheme.colors.error)
            }
        }
    }
    if (confirm) {
        ConfirmCancellation("Cancelar solicitação", "Tem certeza que deseja cancelar esta solicitação?", { confirm = false }) {
            confirm = false
            busy = true
            scope.launch {
                error = featureResult("Não foi possível cancelar a solicitação.", onCancel).appError()
                busy = false
            }
        }
    }
}

@Composable
private fun AddMaintenanceScreen(
    model: MaintenanceViewModel, loadApartments: (suspend (String) -> List<Apartment>)?, onClose: () -> Unit, onSaved: () -> Unit,
) {
    var category by rememberSaveable { mutableStateOf(MaintenanceCategory.PLUMBING) }
    var priority by rememberSaveable { mutableStateOf(MaintenancePriority.MEDIUM) }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var apartment by remember { mutableStateOf<Apartment?>(null) }
    var error by remember { mutableStateOf<AppError?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(onBack = { if (!busy) onClose() })
    FeaturePage("Nova solicitação", "screen.maintenance.create", { if (!busy) onClose() }) {
        loadApartments?.let { StaffApartmentPicker(it, apartment, { apartment = it }, !busy) }
        FeaturePicker("Categoria", MaintenanceCategory.entries, category, { category = it }, !busy) { it.displayName }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Título") }, singleLine = true)
        FeaturePicker("Prioridade", MaintenancePriority.entries, priority, { priority = it }, !busy) { it.displayName }
        OutlinedTextField(
            description, { description = it }, Modifier.fillMaxWidth(), enabled = !busy,
            label = { Text("Descrição detalhada") }, minLines = 3,
        )
        error?.let { ErrorBanner(it, { error = null }) }
        PrimaryButton("Salvar", {
            busy = true
            scope.launch {
                val result = featureResult("Não foi possível criar a solicitação.") {
                    model.create(category, title, description, priority, apartment?.id)
                }
                error = result.appError()
                busy = false
                if (result.isSuccess) onSaved()
            }
        }, enabled = (loadApartments == null || apartment != null) && title.isNotBlank() && description.isNotBlank(), isLoading = busy)
    }
}

private fun MaintenancePriority.badgeColor() = when (this) {
    MaintenancePriority.LOW -> StatusColor.NEUTRAL
    MaintenancePriority.MEDIUM -> StatusColor.INFO
    MaintenancePriority.HIGH -> StatusColor.WARNING
    MaintenancePriority.URGENT -> StatusColor.ERROR
}

private fun MaintenanceStatus.badgeColor() = when (this) {
    MaintenanceStatus.REPORTED, MaintenanceStatus.UNDER_REVIEW -> StatusColor.WARNING
    MaintenanceStatus.SCHEDULED, MaintenanceStatus.IN_PROGRESS -> StatusColor.INFO
    MaintenanceStatus.COMPLETED -> StatusColor.SUCCESS
    MaintenanceStatus.CANCELLED -> StatusColor.ERROR
}
