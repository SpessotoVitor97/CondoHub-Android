package com.condohub.android.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.domain.*
import com.condohub.android.util.Formatter
import java.time.Clock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeCoordinatorViewModel,
    user: User?,
    onNotifications: () -> Unit,
    clock: Clock = Clock.systemDefaultZone(),
    quickActionContent: @Composable (HomeQuickAction, () -> Unit) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val formatter = remember(clock) { Formatter(clock) }
    LifecycleResumeEffect(user) {
        viewModel.refresh(user)
        onPauseOrDispose {}
    }

    if (!state.hasLoaded) {
        LoadingView(message = stringResource(R.string.home_loading), style = LoadingStyle.SKELETON)
    } else {
        RefreshableContent(state.isLoading, { viewModel.refresh(user)?.join() }, Modifier.fillMaxSize().testTag("screen.home")) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.page, end = Spacing.page, top = Spacing.sm, bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.section),
            ) {
                item { HomeHeader(state.summary, state.unreadNotifications, onNotifications) }
                state.error?.let { item { ErrorBanner(it, viewModel::clearError) } }
                item { ResidenceCard(state.summary, formatter) }
                state.announcements.important?.let { announcement ->
                    item {
                        DashboardRow(
                            Icons.Default.Warning, CondoTheme.colors.brandOrange, announcement.title,
                            stringResource(R.string.home_important_hint), { viewModel.selectAnnouncement(announcement) },
                        ) { Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, null, Modifier.size(16.dp), tint = CondoTheme.colors.secondaryText) }
                    }
                }
                item { QuickActions(viewModel::selectQuickAction) }
                if (state.deliveries.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            SectionHeader(
                                stringResource(R.string.deliveries), subtitle = stringResource(R.string.home_deliveries_subtitle),
                                actionTitle = stringResource(R.string.home_view_all),
                                onAction = { viewModel.selectQuickAction(HomeQuickAction.DELIVERIES) },
                            )
                            state.deliveries.forEach { delivery ->
                                DashboardRow(
                                    Icons.Default.Inventory2, CondoTheme.colors.brandBlue, delivery.company,
                                    formatter.formatRelativeDate(delivery.receivedAt),
                                ) { StatusBadge(delivery.status.displayName, delivery.status.badgeColor) }
                            }
                        }
                    }
                }
                if (state.upcoming.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            SectionHeader(stringResource(R.string.home_agenda), subtitle = stringResource(R.string.home_agenda_subtitle))
                            state.upcoming.forEach { upcoming ->
                                val (icon, color, label) = when (upcoming.kind) {
                                    UpcomingKind.VISITOR -> Triple(Icons.Default.Person, CondoTheme.colors.brandBlue, R.string.home_visitor)
                                    UpcomingKind.RESERVATION -> Triple(Icons.Default.CalendarToday, CondoTheme.colors.brandGreen, R.string.home_reservation)
                                    UpcomingKind.MAINTENANCE -> Triple(Icons.Default.Build, CondoTheme.colors.brandOrange, R.string.maintenance)
                                }
                                DashboardRow(icon, color, upcoming.title, stringResource(label)) {
                                    Text(formatter.formatRelativeDate(upcoming.date), style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText)
                                }
                            }
                        }
                    }
                }
                if (state.announcements.recent.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            SectionHeader(stringResource(R.string.home_board), subtitle = stringResource(R.string.home_board_subtitle))
                            state.announcements.recent.forEach { announcement ->
                                DashboardRow(
                                    announcement.category.icon, announcement.category.tint, announcement.title,
                                    formatter.formatRelativeDate(announcement.createdAt),
                                    { viewModel.selectAnnouncement(announcement) },
                                ) {
                                    if (!announcement.isRead) Box(Modifier.size(8.dp).background(CondoTheme.colors.brandBlue, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedAnnouncement?.let { announcement ->
        AnnouncementSheet(announcement, formatter) { viewModel.selectAnnouncement(null) }
    }
    state.quickAction?.let { action ->
        val close: () -> Unit = {
            viewModel.selectQuickAction(null)
            viewModel.refresh(user)
        }
        ModalBottomSheet(onDismissRequest = close, containerColor = CondoTheme.colors.background) {
            quickActionContent(action, close)
        }
    }
}

@Composable
private fun HomeHeader(summary: HomeSummary, unreadCount: Int, onNotifications: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                stringResource(R.string.home_eyebrow), color = CondoTheme.colors.brandPrimary,
                style = CondoTypography.caption2.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
            )
            Text(summary.greeting, style = CondoTypography.title1, maxLines = 2, overflow = TextOverflow.Ellipsis)
            summary.apartment?.let {
                Text(
                    stringResource(R.string.home_apartment_label, it.building, it.number),
                    Modifier.testTag("home.apartment"), style = CondoTypography.subheadline, color = CondoTheme.colors.secondaryText,
                )
            }
        }
        val label = if (unreadCount == 0) stringResource(R.string.notifications)
        else pluralStringResource(R.plurals.home_unread_notifications, unreadCount, unreadCount)
        IconButton(onNotifications, Modifier.testTag("home.notifications")) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().background(CondoTheme.colors.brandPrimary.copy(alpha = 0.14f), RoundedCornerShape(CornerRadius.md)))
                Icon(Icons.Outlined.Notifications, label, tint = CondoTheme.colors.brandPrimary)
                if (unreadCount > 0) {
                    Box(Modifier.align(Alignment.TopEnd).size(12.dp).background(CondoTheme.colors.background, CircleShape).padding(2.dp)
                        .background(CondoTheme.colors.brandRed, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ResidenceCard(summary: HomeSummary, formatter: Formatter) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(CornerRadius.xl))
            .background(CondoTheme.colors.primaryGradient).padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp), tint = Color.White.copy(alpha = 0.78f))
            Spacer(Modifier.width(Spacing.sm))
            ResidenceLabel(stringResource(R.string.home_summary), Modifier.weight(1f))
            Icon(Icons.Default.Apartment, null, Modifier.size(34.dp), tint = Color.White.copy(alpha = 0.72f))
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(summary.apartment?.building ?: stringResource(R.string.home_condominium), color = Color.White, style = CondoTypography.title2)
            summary.apartment?.let {
                Text(stringResource(R.string.home_floor_label, it.number, it.floor), color = Color.White.copy(alpha = 0.78f), style = CondoTypography.subheadline)
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ResidenceLabel(stringResource(R.string.home_balance))
                Text(formatter.formatCurrency(summary.outstandingBalance), color = Color.White, style = CondoTypography.data)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ResidenceLabel(stringResource(R.string.home_in_progress))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Bottom) {
                    Text(summary.activeMaintenanceCount.toString(), Modifier.alignByBaseline(), color = Color.White, style = CondoTypography.data)
                    Text(stringResource(R.string.home_requests), Modifier.alignByBaseline(), color = Color.White.copy(alpha = 0.78f), style = CondoTypography.caption1)
                }
            }
        }
    }
}

@Composable
private fun ResidenceLabel(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier, color = Color.White.copy(alpha = 0.78f),
        style = CondoTypography.caption2.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp))
}

@Composable
private fun QuickActions(onAction: (HomeQuickAction) -> Unit) {
    val colors = CondoTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionHeader(stringResource(R.string.home_quick_actions), subtitle = stringResource(R.string.home_quick_subtitle))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            QuickAction(R.string.register_visitor, Icons.Default.PersonAdd, colors.brandBlue, "home.registerVisitor", Modifier.weight(1f)) { onAction(HomeQuickAction.VISITORS) }
            QuickAction(R.string.reserve_area, Icons.Default.EventAvailable, colors.brandGreen, "home.createReservation", Modifier.weight(1f)) { onAction(HomeQuickAction.RESERVATIONS) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            QuickAction(R.string.maintenance, Icons.Default.Build, colors.brandOrange, "home.maintenance", Modifier.weight(1f)) { onAction(HomeQuickAction.MAINTENANCE) }
            QuickAction(R.string.deliveries, Icons.Default.Inventory2, colors.brandBlue, "home.deliveries", Modifier.weight(1f)) { onAction(HomeQuickAction.DELIVERIES) }
        }
    }
}

@Composable
private fun QuickAction(title: Int, icon: ImageVector, tint: Color, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(CornerRadius.md)
    Surface(modifier.testTag(tag).clip(shape).clickable(role = Role.Button, onClick = onClick),
        shape = shape, color = CondoTheme.colors.cardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, CondoTheme.colors.border)) {
        Row(Modifier.heightIn(min = 68.dp).padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            IconBadge(icon, tint, size = 38.dp)
            Text(stringResource(title), Modifier.weight(1f), style = CondoTypography.subheadline.copy(fontWeight = FontWeight.SemiBold))
            Icon(Icons.Default.NorthEast, null, Modifier.size(12.dp), tint = CondoTheme.colors.tertiaryText)
        }
    }
}

@Composable
private fun DashboardRow(
    icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val modifier = Modifier.fillMaxWidth()
    Card(if (onClick == null) modifier else modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Icon(icon, null, tint = tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(title, style = CondoTypography.headline)
                Text(subtitle, style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText)
            }
            trailing()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementSheet(announcement: Announcement, formatter: Formatter, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = CondoTheme.colors.background) {
        LazyColumn(contentPadding = PaddingValues(start = Spacing.page, end = Spacing.page, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.home_announcement), Modifier.weight(1f), style = CondoTypography.title3)
                    TextButton(onDismiss, Modifier.testTag("feature.close")) { Text(stringResource(R.string.dismiss)) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Icon(announcement.category.icon, null, tint = announcement.category.tint)
                    Text(announcement.category.displayName, color = CondoTheme.colors.secondaryText, style = CondoTypography.caption1)
                }
            }
            item { Text(announcement.title, style = CondoTypography.title2) }
            item { Text(formatter.formatDateTime(announcement.createdAt), style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText) }
            item { HorizontalDivider() }
            item { Text(announcement.body, style = CondoTypography.body) }
        }
    }
}

private val DeliveryStatus.badgeColor get() = when (this) {
    DeliveryStatus.EXPECTED -> StatusColor.WARNING
    DeliveryStatus.RECEIVED -> StatusColor.INFO
    DeliveryStatus.READY_FOR_PICKUP -> StatusColor.SUCCESS
    DeliveryStatus.PICKED_UP -> StatusColor.NEUTRAL
}

private val AnnouncementCategory.icon get() = when (this) {
    AnnouncementCategory.IMPORTANT -> Icons.Default.Warning
    AnnouncementCategory.MAINTENANCE -> Icons.Default.Build
    AnnouncementCategory.COMMUNITY -> Icons.Default.Groups
    AnnouncementCategory.GENERAL -> Icons.Default.Info
}

private val AnnouncementCategory.tint: Color
    @Composable get() = when (this) {
        AnnouncementCategory.IMPORTANT -> CondoTheme.colors.brandRed
        AnnouncementCategory.MAINTENANCE -> CondoTheme.colors.brandOrange
        AnnouncementCategory.COMMUNITY -> CondoTheme.colors.brandBlue
        AnnouncementCategory.GENERAL -> CondoTheme.colors.secondaryText
    }
