package com.condohub.android.features.concierge

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.condohub.android.R
import com.condohub.android.design.*

@Composable
fun ConciergeScreen(onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(ConciergeTab.SERVICES) }
    var category by rememberSaveable { mutableStateOf(ConciergeCategory.GENERAL) }
    val serviceLabel = stringResource(R.string.services)
    val contactLabel = stringResource(R.string.concierge_contact)
    Column(
        Modifier.fillMaxSize().testTag("screen.concierge").verticalScroll(rememberScrollState()).padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        Text(stringResource(R.string.concierge), style = CondoTypography.largeTitle)
        FilterTabs(ConciergeTab.entries, tab, { tab = it }, {
            if (it == ConciergeTab.SERVICES) serviceLabel else contactLabel
        }, Modifier.testTag("concierge.tabs"))
        when (tab) {
            ConciergeTab.SERVICES -> {
                val labels = ConciergeCategory.entries.map { stringResource(it.label) }
                FilterTabs(ConciergeCategory.entries, category, { category = it }, { labels[it.ordinal] },
                    Modifier.testTag("concierge.categories"))
                category.services().forEach { service ->
                    when (service) {
                        ConciergeService.CALL ->
                            ConciergeCard(Icons.Filled.Call, R.string.call_concierge, R.string.concierge_call_description)
                        ConciergeService.MESSAGE ->
                            ConciergeCard(Icons.AutoMirrored.Filled.Message, R.string.concierge_message, R.string.concierge_message_description)
                        ConciergeService.ACCESS ->
                            ConciergeCard(Icons.Filled.PersonAdd, R.string.concierge_access, R.string.concierge_access_description)
                        ConciergeService.REPORT ->
                            ConciergeCard(
                                Icons.Filled.Warning, R.string.report_problem,
                                if (category == ConciergeCategory.MAINTENANCE) R.string.concierge_maintenance_description
                                else R.string.concierge_report_description,
                            )
                    }
                }
            }
            ConciergeTab.CONTACT -> {
                ConciergeCard(Icons.Filled.Person, R.string.concierge_name, R.string.services_concierge)
                ConciergeCard(Icons.Filled.Call, R.string.concierge_call, R.string.concierge_phone_number)
                ConciergeCard(Icons.AutoMirrored.Filled.Message, R.string.concierge_whatsapp, R.string.concierge_whatsapp_number)
                ConciergeCard(Icons.Filled.Email, R.string.email, R.string.concierge_email_address)
                ConciergeCard(Icons.Filled.LocationOn, R.string.concierge_location, R.string.concierge_entrance)
            }
        }
    }
}

@Composable
private fun ConciergeCard(icon: ImageVector, @StringRes title: Int, @StringRes subtitle: Int) {
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            IconBadge(icon, CondoTheme.colors.brandPrimary)
            Column {
                Text(stringResource(title), style = CondoTypography.headline)
                Text(stringResource(subtitle), color = CondoTheme.colors.secondaryText)
            }
        }
    }
}

private enum class ConciergeTab { SERVICES, CONTACT }

internal enum class ConciergeService { CALL, MESSAGE, ACCESS, REPORT }

internal enum class ConciergeCategory(@StringRes val label: Int) {
    GENERAL(R.string.general), MAINTENANCE(R.string.maintenance),
    EMERGENCY(R.string.emergency), INFORMATION(R.string.concierge_information);

    fun services(): List<ConciergeService> = when (this) {
        GENERAL -> ConciergeService.entries
        MAINTENANCE -> listOf(ConciergeService.REPORT)
        EMERGENCY -> listOf(ConciergeService.CALL, ConciergeService.REPORT)
        INFORMATION -> listOf(ConciergeService.CALL, ConciergeService.MESSAGE)
    }
}
