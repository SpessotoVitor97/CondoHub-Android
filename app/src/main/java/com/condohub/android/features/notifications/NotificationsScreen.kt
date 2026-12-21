package com.condohub.android.features.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.domain.AppNotification
import com.condohub.android.domain.NotificationType
import com.condohub.android.util.Formatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(viewModel: NotificationsViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val formatter = remember { Formatter() }
    LaunchedEffect(viewModel) { viewModel.refresh() }

    Column(Modifier.fillMaxSize().testTag("screen.notifications")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.page), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClose, Modifier.testTag("feature.close")) { Text(stringResource(R.string.dismiss)) }
            if (state.error == null && state.items.any { !it.isRead }) {
                TextButton(viewModel::markAllAsRead, enabled = !state.isLoading) {
                    Text(stringResource(R.string.notifications_mark_all_read))
                }
            }
        }
        Text(
            stringResource(R.string.notifications), Modifier.padding(horizontal = Spacing.page, vertical = Spacing.sm),
            style = CondoTypography.largeTitle,
        )
        if (!state.hasLoaded) {
            LoadingView(message = stringResource(R.string.notifications_loading))
        } else {
            PullToRefreshBox(state.isLoading, viewModel::refresh, Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Spacing.page, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    val error = state.error
                    when {
                        error != null -> item { ErrorView(error, onRetry = viewModel::refresh) }
                        state.items.isEmpty() -> item {
                            EmptyState(Icons.Outlined.Notifications, stringResource(R.string.notifications_empty), stringResource(R.string.notifications_empty_message))
                        }
                        else -> items(state.items, key = { it.id.toString() }) { notification ->
                            NotificationRow(notification, formatter, !state.isLoading) { viewModel.markAsRead(notification.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(notification: AppNotification, formatter: Formatter, canMarkRead: Boolean, onRead: () -> Unit) {
    val colors = CondoTheme.colors
    val (icon, tint) = when (notification.type) {
        NotificationType.DELIVERY -> Icons.Default.Inventory2 to colors.brandGreen
        NotificationType.MAINTENANCE -> Icons.Default.Build to colors.brandOrange
        NotificationType.RESERVATION -> Icons.Default.CalendarToday to colors.brandOrange
        NotificationType.ANNOUNCEMENT -> Icons.Default.Campaign to colors.brandPurple
        NotificationType.VISITOR -> Icons.Default.Person to colors.brandBlue
        NotificationType.PAYMENT -> Icons.Default.Payments to colors.brandRed
        NotificationType.GENERAL -> Icons.Outlined.Notifications to colors.secondaryText
    }
    val status = stringResource(if (notification.isRead) R.string.notifications_read else R.string.notifications_unread)
    val markRead = stringResource(R.string.notifications_mark_read)
    val modifier = Modifier.fillMaxWidth().semantics { stateDescription = status }
    Card(
        if (notification.isRead) modifier
        else modifier.clip(MaterialTheme.shapes.large).clickable(
            enabled = canMarkRead, onClickLabel = markRead, role = Role.Button, onClick = onRead,
        ),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).background(tint.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(notification.title, style = CondoTypography.headline)
                Text(
                    notification.body, color = colors.secondaryText, style = CondoTypography.caption1,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(formatter.formatRelativeDate(notification.date), color = colors.secondaryText, style = CondoTypography.caption1)
            }
            if (!notification.isRead) Box(Modifier.size(8.dp).background(colors.brandBlue, CircleShape))
        }
    }
}
