package com.condohub.android.features.reservations

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.domain.*
import com.condohub.android.features.shared.*
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun ReservationsScreen(model: ReservationsViewModel, loadApartments: (suspend (String) -> List<Apartment>)?, onBack: (() -> Unit)? = null) {
    var history by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val loaded by produceState<Result<List<Reservation>>?>(null, model, version) {
        value = featureResult("Não foi possível carregar as reservas.") { model.reservations() }
    }
    val reservations = loaded?.getOrNull().orEmpty()
    val formatter = remember(model) { Formatter(model.clock) }
    val selected = reservations.find { it.id.toString() == selectedId }

    if (adding) {
        AddReservationScreen(
            model, model.initialDay(reservations), loadApartments,
            onClose = { adding = false; version++ },
        )
    } else if (selected != null) {
        ReservationDetailScreen(
            selected, model.canCancel(selected), formatter, { selectedId = null },
            onCancel = {
                model.cancel(selected)
                selectedId = null
                history = true
                version++
            },
        )
    } else {
        val visible = if (history) model.history(reservations) else model.upcoming(reservations)
        FeaturePage(stringResource(R.string.reservations), "screen.reservations", onBack, action = {
            IconButton({ adding = true }, enabled = loaded?.isSuccess == true) {
                Icon(Icons.Default.Add, "Nova reserva")
            }
        }) {
            FilterTabs(listOf(false, true), history, { history = it }, { if (it) "Histórico" else "Próximas" })
            val error = loaded?.appError()
            when {
                loaded == null -> LoadingView()
                error != null -> ErrorView(error, onRetry = { version++ })
                visible.isEmpty() -> EmptyState(
                    Icons.Default.CalendarToday,
                    "Nenhuma reserva",
                    if (history) "Não há histórico de reservas." else "Você não tem próximas reservas.",
                )
                else -> visible.forEach { reservation ->
                    Card(Modifier.fillMaxWidth().clickable { selectedId = reservation.id.toString() }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Default.CalendarToday, CondoTheme.colors.brandPrimary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Text(reservation.area.displayName, style = CondoTypography.headline)
                                Text(formatter.formatDate(reservation.date), style = CondoTypography.callout)
                                Text(reservation.timeRange(), color = CondoTheme.colors.secondaryText, style = CondoTypography.caption1)
                                StatusBadge(reservation.status.displayName, reservation.status.badgeColor())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReservationDetailScreen(
    reservation: Reservation,
    canCancel: Boolean,
    formatter: Formatter,
    onBack: () -> Unit,
    onCancel: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirm by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    BackHandler(onBack = { if (!busy) onBack() })
    FeaturePage("Detalhes da reserva", "screen.reservations.detail", { if (!busy) onBack() }) {
        Card(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(reservation.area.displayName, style = CondoTypography.title2)
                StatusBadge(reservation.status.displayName, reservation.status.badgeColor())
                FeatureField("Data", formatter.formatDate(reservation.date))
                FeatureField("Horário", reservation.timeRange())
                FeatureField("Código", reservation.reservationCode)
                FeatureField("Taxa", formatter.formatCurrency(reservation.fee))
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text("Informações da área", style = CondoTypography.headline)
                FeatureField("Capacidade", "${reservation.area.capacity} pessoas")
                FeatureField("Horário da área", reservation.area.openingHours)
            }
        }
        error?.let { ErrorBanner(it, { error = null }) }
        if (canCancel) {
            OutlinedButton({ confirm = true }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text("Cancelar reserva", color = CondoTheme.colors.error)
            }
        }
    }
    if (confirm) {
        ConfirmCancellation("Cancelar reserva", "Tem certeza que deseja cancelar esta reserva?", { confirm = false }) {
            confirm = false
            busy = true
            scope.launch {
                error = featureResult("Não foi possível cancelar a reserva.", onCancel).appError()
                busy = false
            }
        }
    }
}

@Composable
private fun AddReservationScreen(
    model: ReservationsViewModel, initialDay: LocalDate, loadApartments: (suspend (String) -> List<Apartment>)?, onClose: () -> Unit,
) {
    var area by rememberSaveable { mutableStateOf(ReservationArea.PARTY_ROOM) }
    var epochDay by rememberSaveable { mutableLongStateOf(initialDay.toEpochDay()) }
    val day = LocalDate.ofEpochDay(epochDay)
    var start by rememberSaveable { mutableStateOf("19:00") }
    var end by rememberSaveable { mutableStateOf("23:00") }
    val starts = model.startTimes(area)
    val actualStart = start.takeIf { it in starts } ?: starts.first()
    val ends = model.endTimes(area, actualStart)
    val actualEnd = end.takeIf { it in ends } ?: ends.first()
    var saving by remember { mutableStateOf(false) }
    var apartment by remember { mutableStateOf<Apartment?>(null) }
    var savedCode by rememberSaveable { mutableStateOf<String?>(null) }
    var savedStatus by rememberSaveable { mutableStateOf<ReservationStatus?>(null) }
    var saveError by remember { mutableStateOf<AppError?>(null) }
    val bookedSlots = key(area, day) {
        val result by produceState<Result<List<ReservationBookedSlot>>?>(null, model) {
            value = featureResult("Não foi possível consultar os horários ocupados.") { model.bookedSlots(area, day) }
        }
        result
    }
    val slots = bookedSlots?.getOrNull().orEmpty()
    val available = bookedSlots?.isSuccess == true && model.isAvailable(slots, area, day, actualStart, actualEnd)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val formatter = remember(model) { Formatter(model.clock) }
    val formatDay = formatter.formatDate(day.atStartOfDay(model.zone).toInstant())
    val code = savedCode
    val status = savedStatus
    BackHandler(onBack = { if (!saving) onClose() })
    if (code != null && status != null) {
        FeaturePage(status.resultTitle(), "screen.reservations.confirmation", onClose) {
            Card(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatusBadge(status.displayName, status.badgeColor())
                    Text(area.displayName, style = CondoTypography.title2)
                    Text("$formatDay · $actualStart–$actualEnd")
                    FeatureField("Código", code)
                }
            }
            PrimaryButton("Concluir", onClose)
        }
    } else {
        FeaturePage("Nova reserva", "screen.reservations.create", { if (!saving) onClose() }) {
            loadApartments?.let { StaffApartmentPicker(it, apartment, { apartment = it }, !saving) }
            FeaturePicker("Área", ReservationArea.entries, area, { area = it; saveError = null }, !saving) { it.displayName }
            Column {
                Text("Data", style = CondoTypography.headline)
                OutlinedButton({
                    DatePickerDialog(context, { _, year, month, date ->
                        epochDay = LocalDate.of(year, month + 1, date).toEpochDay()
                        saveError = null
                    }, day.year, day.monthValue - 1, day.dayOfMonth).apply {
                        datePicker.minDate = model.today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }.show()
                }, Modifier.fillMaxWidth(), enabled = !saving) { Text(formatDay) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Box(Modifier.weight(1f)) {
                    FeaturePicker("Início", starts, actualStart, { start = it; saveError = null }, !saving) { it }
                }
                Box(Modifier.weight(1f)) {
                    FeaturePicker("Fim", ends, actualEnd, { end = it; saveError = null }, !saving) { it }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                val error = bookedSlots?.appError()
                when {
                    bookedSlots == null -> Text("Verificando disponibilidade…")
                    error != null -> Text(error.message.orEmpty(), color = CondoTheme.colors.error)
                    available && saveError == null -> StatusBadge("Horário disponível", StatusColor.SUCCESS)
                    else -> {
                        StatusBadge("Horário indisponível", StatusColor.ERROR)
                        Text("Escolha outro horário ou outra data.")
                    }
                }
                if (slots.isNotEmpty()) {
                    Text("Horários ocupados nesta data", style = CondoTypography.caption1)
                    slots.forEach {
                        Text("${it.startTime} – ${it.endTime} · Ocupado", style = CondoTypography.caption1)
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                FeatureField("Taxa", formatter.formatCurrency(area.fee))
                FeatureField("Capacidade", "${area.capacity} pessoas")
                FeatureField("Horário da área", area.openingHours)
            }
            saveError?.let { Text(it.message.orEmpty(), color = CondoTheme.colors.error) }
            PrimaryButton("Salvar", {
                saving = true
                scope.launch {
                    val result = featureResult("Não foi possível criar a reserva.") {
                        model.create(area, day, actualStart, actualEnd, apartment?.id)
                    }
                    result.getOrNull()?.let {
                        savedCode = it.reservationCode
                        savedStatus = it.status
                    }
                    saveError = result.appError()
                    saving = false
                }
            }, enabled = (loadApartments == null || apartment != null) && available && saveError == null, isLoading = saving)
        }
    }
}

private fun Reservation.timeRange() = "$startTime–$endTime"

internal fun ReservationStatus.resultTitle() = when (this) {
    ReservationStatus.PENDING -> "Reserva pendente"
    ReservationStatus.CONFIRMED -> "Reserva confirmada"
    ReservationStatus.CANCELLED -> "Reserva cancelada"
    ReservationStatus.COMPLETED -> "Reserva concluída"
}

private fun ReservationStatus.badgeColor() = when (this) {
    ReservationStatus.PENDING -> StatusColor.WARNING
    ReservationStatus.CONFIRMED -> StatusColor.SUCCESS
    ReservationStatus.CANCELLED -> StatusColor.ERROR
    ReservationStatus.COMPLETED -> StatusColor.NEUTRAL
}
