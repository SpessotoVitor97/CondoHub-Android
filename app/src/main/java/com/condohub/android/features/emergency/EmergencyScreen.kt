package com.condohub.android.features.emergency

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.condohub.android.R
import com.condohub.android.design.*

@Composable
fun EmergencyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf<EmergencyContact?>(null) }
    var dialerUnavailable by rememberSaveable { mutableStateOf(false) }
    val colors = CondoTheme.colors

    Column(
        Modifier.fillMaxSize().testTag("screen.emergency").verticalScroll(rememberScrollState()).padding(Spacing.page),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        Text(stringResource(R.string.emergency), style = CondoTypography.largeTitle)
        Column(
            Modifier.fillMaxWidth().padding(vertical = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(60.dp), tint = colors.brandRed)
            Text(stringResource(R.string.emergency_contacts), style = CondoTypography.sectionTitle)
            Text(stringResource(R.string.emergency_prompt), color = colors.secondaryText)
        }
        EmergencyContact.entries.forEach { contact ->
            Card(Modifier.fillMaxWidth().testTag("emergency.${contact.name.lowercase()}")
                .clickable { selected = contact }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    IconBadge(contact.icon, when (contact) {
                        EmergencyContact.CONCIERGE, EmergencyContact.POLICE -> colors.brandPrimary
                        EmergencyContact.SECURITY -> colors.brandGreen
                        else -> colors.brandRed
                    })
                    Text(stringResource(contact.label), Modifier.weight(1f), style = CondoTypography.headline)
                    Icon(Icons.Filled.Call, contentDescription = null, tint = colors.brandPrimary)
                }
            }
        }
    }
    selected?.let { contact ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(stringResource(R.string.emergency_confirm)) },
            text = { Text(stringResource(R.string.emergency_confirm_contact, stringResource(contact.label))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        selected = null
                        try {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.number}")))
                        } catch (_: ActivityNotFoundException) {
                            dialerUnavailable = true
                        }
                    },
                    modifier = Modifier.testTag("emergency.dial"),
                ) { Text(stringResource(R.string.emergency_call)) }
            },
            dismissButton = { TextButton({ selected = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (dialerUnavailable) {
        AlertDialog(
            onDismissRequest = { dialerUnavailable = false },
            title = { Text(stringResource(R.string.error)) },
            text = { Text(stringResource(R.string.emergency_dialer_unavailable)) },
            confirmButton = { TextButton({ dialerUnavailable = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

private enum class EmergencyContact(@StringRes val label: Int, val number: String, val icon: ImageVector) {
    CONCIERGE(R.string.concierge, "+5511999999999", Icons.Filled.Notifications),
    SECURITY(R.string.emergency_security, "+5511999999998", Icons.Filled.Security),
    FIRE_DEPARTMENT(R.string.call_fire_department, "193", Icons.Filled.LocalFireDepartment),
    POLICE(R.string.call_police, "190", Icons.Filled.LocalPolice),
    AMBULANCE(R.string.call_ambulance, "192", Icons.Filled.MedicalServices),
}
