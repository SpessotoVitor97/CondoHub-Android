package com.condohub.android.features.shared

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.condohub.android.design.CondoTheme
import com.condohub.android.design.CondoTypography
import com.condohub.android.design.LoadingView
import com.condohub.android.design.Spacing
import com.condohub.android.domain.Apartment
import kotlinx.coroutines.delay

@Composable
internal fun StaffApartmentPicker(
    load: suspend (String) -> List<Apartment>,
    selection: Apartment?,
    onSelect: (Apartment) -> Unit,
    enabled: Boolean,
) {
    var showing by rememberSaveable { mutableStateOf(false) }
    Column {
        Text("Unidade", style = CondoTypography.headline)
        OutlinedButton({ showing = true }, Modifier.fillMaxWidth().testTag("staff.apartmentPicker"), enabled = enabled) {
            Text("Apartamento", Modifier.weight(1f))
            Text(selection?.let { "${it.building} · Apto ${it.number}" } ?: "Selecionar")
        }
        if (selection == null) {
            Text("Selecione o apartamento vinculado a este registro.", color = CondoTheme.colors.secondaryText)
        }
    }
    if (showing) {
        var query by rememberSaveable { mutableStateOf("") }
        var retry by remember { mutableIntStateOf(0) }
        val result by produceState<Result<List<Apartment>>?>(null, load, query, retry) {
            value = null
            val search = query.trim()
            if (search.isNotEmpty()) delay(250)
            value = featureResult("Não foi possível carregar os apartamentos.") { load(search) }
        }
        val visible = result?.getOrNull().orEmpty()
        AlertDialog(
            onDismissRequest = { showing = false },
            title = { Text("Selecionar apartamento") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Buscar por número, bloco ou morador") })
                    val error = result?.appError()
                    when {
                        result == null -> LoadingView(message = "Carregando apartamentos...")
                        error != null -> {
                            Text(error.message.orEmpty(), color = CondoTheme.colors.error)
                            TextButton({ retry++ }) { Text("Tentar novamente") }
                        }
                        visible.isEmpty() -> Text(
                            if (query.isBlank()) "Nenhum apartamento disponível."
                            else "Nenhum apartamento encontrado para \"$query\".",
                        )
                        else -> LazyColumn(Modifier.heightIn(max = 300.dp)) {
                            items(visible, key = { it.id }) { apartment ->
                                TextButton({
                                    onSelect(apartment)
                                    showing = false
                                }, Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Apto ${apartment.number}", style = CondoTypography.headline)
                                        Text("${apartment.building} · ${apartment.floor}º andar", style = CondoTypography.caption1)
                                    }
                                    if (apartment.id == selection?.id) Text("✓", Modifier.align(Alignment.CenterVertically))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ showing = false }) { Text("Cancelar") } },
        )
    }
}
