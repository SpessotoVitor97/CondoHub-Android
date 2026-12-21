package com.condohub.android.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.R
import com.condohub.android.design.Card
import com.condohub.android.design.CondoTheme
import com.condohub.android.design.CondoTypography
import com.condohub.android.design.CornerRadius
import com.condohub.android.design.ErrorBanner
import com.condohub.android.design.ErrorView
import com.condohub.android.design.IconBadge
import com.condohub.android.design.SectionHeader
import com.condohub.android.design.Spacing
import com.condohub.android.domain.Apartment
import com.condohub.android.domain.AppError
import com.condohub.android.domain.User
import com.condohub.android.services.DependencyContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(dependencies: DependencyContainer) {
    val auth by dependencies.authService.state.collectAsStateWithLifecycle()
    val viewModel = remember(dependencies) { ProfileViewModel(dependencies.apartmentRepository) }
    val profile by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var refreshCount by remember { mutableIntStateOf(0) }
    var showResetConfirmation by rememberSaveable { mutableStateOf(false) }
    var isSigningOut by remember { mutableStateOf(false) }
    var signOutError by remember { mutableStateOf<AppError?>(null) }

    LaunchedEffect(auth.currentUser?.id, refreshCount) {
        viewModel.loadApartment(auth.currentUser)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            start = Spacing.page, end = Spacing.page, top = Spacing.md, bottom = Spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.section),
    ) {
        Text(stringResource(R.string.profile), style = CondoTypography.largeTitle)
        ProfileHeader(auth.currentUser)
        ApartmentCard(profile, onRetry = { refreshCount++ })
        DemoSessionSection(
            usesApi = dependencies.usesApi,
            enabled = !isSigningOut,
            onReset = { showResetConfirmation = true },
        )
        signOutError?.let { ErrorBanner(it, onDismiss = { signOutError = null }) }
        Button(
            onClick = {
                isSigningOut = true
                signOutError = null
                scope.launch {
                    try {
                        dependencies.authService.signOut()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        signOutError = AppError.Authentication("Não foi possível sair da conta.")
                    } finally {
                        isSigningOut = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("profile.signOut"),
            enabled = !isSigningOut,
            shape = RoundedCornerShape(CornerRadius.md),
            colors = ButtonDefaults.buttonColors(
                containerColor = CondoTheme.colors.error.copy(alpha = 0.09f),
                contentColor = CondoTheme.colors.error,
            ),
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
            Spacer(Modifier.width(Spacing.sm))
            Text("Sair da conta", style = CondoTypography.headline)
        }
    }

    if (showResetConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetConfirmation = false },
            title = { Text("Reiniciar demonstração?") },
            text = {
                Text(
                    if (dependencies.usesApi) "Os pagamentos simulados serão removidos sem alterar os dados do condomínio."
                    else "Os dados de exemplo serão restaurados ao estado inicial.",
                )
            },
            dismissButton = {
                TextButton({ showResetConfirmation = false }, Modifier.testTag("profile.reset.cancel")) { Text("Cancelar") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmation = false
                        dependencies.resetDemoSession()
                        refreshCount++
                    },
                    modifier = Modifier.testTag("profile.reset.confirm"),
                ) { Text("Reiniciar", color = CondoTheme.colors.error) }
            },
        )
    }
}

@Composable
private fun ProfileHeader(user: User?) {
    val name = user?.name ?: "Morador"
    val initials = name.splitToSequence(Regex("\\s+")).filter(String::isNotEmpty).take(2)
        .joinToString("") { it.take(1) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier.size(74.dp).background(CondoTheme.colors.primaryGradient, CornerRadius.full).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(initials, color = Color.White, style = CondoTypography.title2)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(name, style = CondoTypography.title3)
            user?.let { Text(it.email, color = CondoTheme.colors.secondaryText, style = CondoTypography.subheadline) }
        }
    }
}

@Composable
private fun ApartmentCard(state: ProfileState, onRetry: () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("profile.apartment")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SectionHeader("Meu apartamento", eyebrow = "RESIDÊNCIA")
            when {
                state.isLoading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Carregando apartamento…", style = CondoTypography.subheadline)
                }
                state.error != null -> ErrorView(state.error, onRetry = onRetry)
                state.apartment != null -> ApartmentDetails(state.apartment)
            }
        }
    }
}

@Composable
private fun ApartmentDetails(apartment: Apartment) {
    ProfileDetail(Icons.Default.Apartment, "${apartment.building} · Apartamento ${apartment.number}")
    ProfileDetail(Icons.Default.Stairs, "Andar ${apartment.floor}")
    if (apartment.parkingSpaces.isNotEmpty()) {
        ProfileDetail(Icons.Default.DirectionsCar, "Vagas ${apartment.parkingSpaces.joinToString()}")
    }
    apartment.storageUnit?.let { ProfileDetail(Icons.Default.Inventory2, "Depósito $it") }
    DetailGroup("MORADORES", Icons.Default.Person, apartment.householdMembers.orEmpty().map { "${it.name} · ${it.relationship}" })
    DetailGroup("VEÍCULOS", Icons.Default.DirectionsCar, apartment.vehicles.orEmpty().map { "${it.model} · ${it.licensePlate}" })
    DetailGroup("PETS", Icons.Default.Pets, apartment.pets.orEmpty().map { "${it.name} · ${it.species}" })
}

@Composable
private fun DetailGroup(title: String, icon: ImageVector, details: List<String>) {
    if (details.isEmpty()) return
    HorizontalDivider(color = CondoTheme.colors.border)
    Text(title, style = CondoTypography.caption2, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = CondoTheme.colors.secondaryText)
    details.forEach { ProfileDetail(icon, it) }
}

@Composable
private fun ProfileDetail(icon: ImageVector, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Icon(icon, contentDescription = null, Modifier.size(22.dp), tint = CondoTheme.colors.brandPrimary)
        Text(value, style = CondoTypography.subheadline)
    }
}

@Composable
private fun DemoSessionSection(usesApi: Boolean, enabled: Boolean, onReset: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(
            "Sessão de demonstração",
            subtitle = if (usesApi) "A simulação de pagamentos é apenas local." else "Os dados ficam apenas neste dispositivo.",
        )
        Card(Modifier.fillMaxWidth(), padding = 0.dp) {
            Row(
                Modifier.fillMaxWidth().testTag("profile.resetDemo")
                    .clickable(enabled = enabled, role = Role.Button, onClick = onReset).padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                IconBadge(Icons.Default.RestartAlt, CondoTheme.colors.brandPrimary, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text("Reiniciar demonstração", style = CondoTypography.headline)
                    Text(
                        if (usesApi) "Limpar pagamentos simulados" else "Voltar aos dados de exemplo",
                        style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = CondoTheme.colors.tertiaryText)
            }
        }
    }
}
