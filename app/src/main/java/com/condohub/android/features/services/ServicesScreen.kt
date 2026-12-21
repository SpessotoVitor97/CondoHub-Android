package com.condohub.android.features.services

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.navigation.AppRoute

@Composable
fun ServicesScreen(onNavigate: (AppRoute) -> Unit) {
    val colors = CondoTheme.colors
    val everyday = listOf(
        Service(AppRoute.VISITORS, R.string.services_visitors, Icons.Filled.PersonAdd, colors.brandPrimary),
        Service(AppRoute.DELIVERIES, R.string.services_deliveries, Icons.Filled.Inventory2, colors.brandGreen),
        Service(AppRoute.MAINTENANCE, R.string.services_maintenance, Icons.Filled.Build, colors.brandOrange),
        Service(AppRoute.PAYMENTS, R.string.services_payments, Icons.Filled.CreditCard, colors.brandRed),
        Service(AppRoute.RESERVATIONS, R.string.services_reservations, Icons.Filled.CalendarToday, colors.brandPrimary),
        Service(AppRoute.DOCUMENTS, R.string.services_documents, Icons.Filled.Description, colors.brandGreen),
        Service(AppRoute.EMERGENCY, R.string.services_emergency, Icons.Filled.MedicalServices, colors.brandRed),
        Service(AppRoute.CONCIERGE, R.string.services_concierge, Icons.Filled.Notifications, colors.brandOrange),
    )
    Column(
        Modifier.fillMaxSize().testTag("screen.services").verticalScroll(rememberScrollState()).padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.services), style = CondoTypography.largeTitle)
            Text(stringResource(R.string.services_intro), color = colors.secondaryText)
        }
        Card(Modifier.fillMaxWidth().testTag("services.concierge_banner").clickable { onNavigate(AppRoute.CONCIERGE) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                IconBadge(Icons.Filled.SupportAgent, colors.brandPrimary, filled = true)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.services_help), style = CondoTypography.headline)
                    Text(stringResource(R.string.services_help_contact), color = colors.secondaryText)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
        SectionHeader(stringResource(R.string.services_everyday), subtitle = stringResource(R.string.services_quick_access))
        everyday.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                row.forEach { service ->
                    Card(
                        Modifier.weight(1f).fillMaxHeight().testTag("services.${service.route.path}")
                            .clickable { onNavigate(service.route) },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            IconBadge(service.icon, service.color, size = 40.dp)
                            Text(stringResource(service.route.title), style = CondoTypography.headline)
                            Text(stringResource(service.subtitle), style = CondoTypography.caption1, color = colors.secondaryText)
                        }
                    }
                }
            }
        }
    }
}

private data class Service(val route: AppRoute, @StringRes val subtitle: Int, val icon: ImageVector, val color: Color)
