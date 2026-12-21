package com.condohub.android.features.visitors

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.condohub.android.design.*
import com.condohub.android.domain.AppError
import com.condohub.android.domain.Apartment
import com.condohub.android.domain.Visitor
import com.condohub.android.domain.VisitorStatus
import com.condohub.android.domain.VisitorType
import com.condohub.android.features.shared.StaffApartmentPicker
import com.condohub.android.util.Formatter
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddVisitorSheet(
    clock: Clock, error: AppError?, createdVisitor: Visitor?, loadApartments: (suspend (String) -> List<Apartment>)?,
    onSave: suspend (Visitor) -> Unit, onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var visitorTypeName by rememberSaveable { mutableStateOf(VisitorType.GUEST.name) }
    var arrivalMillis by rememberSaveable { mutableLongStateOf(clock.instant().plus(1, ChronoUnit.HOURS).toEpochMilli()) }
    var duration by rememberSaveable { mutableIntStateOf(2) }
    var vehicle by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var apartment by remember { mutableStateOf<Apartment?>(null) }
    val arrival = Instant.ofEpochMilli(arrivalMillis)
    val visitorType = VisitorType.valueOf(visitorTypeName)
    val dismiss = { if (!isSaving) onDismiss() }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !isSaving })
    ModalBottomSheet(dismiss, sheetState = sheetState,
        containerColor = CondoTheme.colors.background) {
        if (createdVisitor != null) {
            VisitorConfirmation(createdVisitor, onDismiss)
        } else {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.page),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text("Novo visitante", style = CondoTypography.title3)
                loadApartments?.let { StaffApartmentPicker(it, apartment, { apartment = it }, !isSaving) }
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("visitor.name"),
                    label = { Text("Nome completo") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth().testTag("visitor.phone"),
                    label = { Text("Telefone") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                VisitorFormChoice("Tipo de visitante", VisitorType.entries, visitorType,
                    { visitorTypeName = it.name }, VisitorType::displayName)
                VisitorArrivalPicker(clock, arrival, { arrivalMillis = it.toEpochMilli() })
                VisitorFormChoice("Duração", listOf(1, 2, 4, 8, 12, 24), duration, { duration = it }) {
                    if (it == 1) "1 hora" else "$it horas"
                }
                OutlinedTextField(vehicle, { vehicle = it }, Modifier.fillMaxWidth(),
                    label = { Text("Placa do veículo (opcional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
                OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Observações (opcional)") },
                    minLines = 3)
                if (error != null) Text(error.message.orEmpty(), color = CondoTheme.colors.error)
                PrimaryButton(
                    "Salvar", modifier = Modifier.testTag("visitor.save"),
                    enabled = (loadApartments == null || apartment != null) && canSaveVisitor(name, phone, arrival, clock),
                    isLoading = isSaving,
                    onClick = {
                        if (!isSaving) {
                            isSaving = true
                            scope.launch {
                                try {
                                    onSave(Visitor(
                                        name = name.trim(),
                                        phone = phone.trim(),
                                        arrivalDate = arrival,
                                        expirationDate = arrival.plus(duration.toLong(), ChronoUnit.HOURS),
                                        vehicle = vehicle.trim().ifBlank { null },
                                        accessCode = "",
                                        status = VisitorStatus.PENDING,
                                        visitorType = visitorType,
                                        notes = notes.trim().ifBlank { null },
                                        apartmentId = apartment?.id,
                                    ))
                                } finally {
                                    isSaving = false
                                }
                            }
                        }
                    },
                )
                SecondaryButton("Cancelar", dismiss, enabled = !isSaving)
            }
        }
    }
}

@Composable
private fun VisitorArrivalPicker(clock: Clock, arrival: Instant, onChange: (Instant) -> Unit) {
    val context = LocalContext.current
    val formatter = remember(clock) { Formatter(clock) }
    val localArrival = arrival.atZone(clock.zone)
    Column {
        Text("Data de chegada", style = CondoTypography.headline)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OutlinedButton({
                DatePickerDialog(context, { _, year, month, day ->
                    onChange(LocalDateTime.of(year, month + 1, day, localArrival.hour, localArrival.minute)
                        .atZone(clock.zone).toInstant())
                }, localArrival.year, localArrival.monthValue - 1, localArrival.dayOfMonth).apply {
                    datePicker.minDate = clock.instant().toEpochMilli()
                    show()
                }
            }) { Text(formatter.formatDate(arrival)) }
            OutlinedButton({
                TimePickerDialog(context, { _, hour, minute ->
                    onChange(localArrival.toLocalDate().atTime(hour, minute).atZone(clock.zone).toInstant())
                }, localArrival.hour, localArrival.minute, DateFormat.is24HourFormat(context)).show()
            }) { Text(formatter.formatTime(arrival)) }
        }
    }
}

@Composable
private fun <T> VisitorFormChoice(
    title: String, options: List<T>, selected: T, onChange: (T) -> Unit, label: (T) -> String,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(title, style = CondoTypography.headline)
        Box {
            OutlinedButton({ expanded = true }) { Text(label(selected)) }
            DropdownMenu(expanded, { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem({ Text(label(option)) }, {
                        expanded = false
                        onChange(option)
                    })
                }
            }
        }
    }
}

@Composable
private fun VisitorConfirmation(visitor: Visitor, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.page),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconBadge(Icons.Default.CheckCircle, CondoTheme.colors.success)
        Text("Convite criado", style = CondoTypography.title3)
        Text(visitor.name, style = CondoTypography.headline, color = CondoTheme.colors.secondaryText)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Código demonstrativo", style = CondoTypography.caption1)
                Text(visitor.accessCode, Modifier.testTag("visitor.accessCode"), style = CondoTypography.largeTitle,
                    fontFamily = FontFamily.Monospace)
                CopyVisitorCode(visitor.accessCode, "Código copiado")
                TextButton({
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, visitor.accessCode)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Compartilhar código"))
                }) { Text("Compartilhar código") }
            }
        }
        Text("Este código é apenas uma demonstração e não libera o acesso real ao condomínio.",
            style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText, textAlign = TextAlign.Center)
        PrimaryButton("Concluir", onDismiss, Modifier.testTag("visitor.done"))
    }
}
