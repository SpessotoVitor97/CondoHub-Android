package com.condohub.android.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.condohub.android.R
import com.condohub.android.design.AppPageBackground
import com.condohub.android.design.Card
import com.condohub.android.design.CondoTheme
import com.condohub.android.design.CondoTypography
import com.condohub.android.design.CornerRadius
import com.condohub.android.design.IconBadge
import com.condohub.android.design.LoadingView
import com.condohub.android.design.Spacing
import com.condohub.android.domain.User
import com.condohub.android.domain.UserRole
import com.condohub.android.domain.Apartment
import com.condohub.android.features.authentication.AuthenticationScreen
import com.condohub.android.features.community.CommunityScreen
import com.condohub.android.features.concierge.ConciergeScreen
import com.condohub.android.features.deliveries.DeliveriesScreen
import com.condohub.android.features.deliveries.DeliveriesViewModel
import com.condohub.android.features.documents.DocumentsScreen
import com.condohub.android.features.emergency.EmergencyScreen
import com.condohub.android.features.home.HomeCoordinatorViewModel
import com.condohub.android.features.home.HomeQuickAction
import com.condohub.android.features.home.HomeScreen
import com.condohub.android.features.maintenance.MaintenanceScreen
import com.condohub.android.features.maintenance.MaintenanceViewModel
import com.condohub.android.features.notifications.NotificationsScreen
import com.condohub.android.features.notifications.NotificationsViewModel
import com.condohub.android.features.payments.PaymentsScreen
import com.condohub.android.features.payments.PaymentsViewModel
import com.condohub.android.features.profile.ProfileScreen
import com.condohub.android.features.reservations.ReservationsScreen
import com.condohub.android.features.reservations.ReservationsViewModel
import com.condohub.android.features.services.ServicesScreen
import com.condohub.android.features.visitors.VisitorsScreen
import com.condohub.android.features.visitors.VisitorsViewModel
import com.condohub.android.services.DependencyContainer

enum class AppRoute(val path: String, @StringRes val title: Int) {
    AUTHENTICATION("authentication", R.string.welcome),
    HOME("home", R.string.home),
    SERVICES("services", R.string.services),
    RESERVATIONS("reservations", R.string.reservations),
    COMMUNITY("community", R.string.community),
    PROFILE("profile", R.string.profile),
    VISITORS("visitors", R.string.visitors),
    DELIVERIES("deliveries", R.string.deliveries),
    MAINTENANCE("maintenance", R.string.maintenance),
    PAYMENTS("payments", R.string.payments),
    DOCUMENTS("documents", R.string.documents),
    CONCIERGE("concierge", R.string.concierge),
    EMERGENCY("emergency", R.string.emergency),
    ANNOUNCEMENTS("announcements", R.string.announcements),
    NOTIFICATIONS("notifications", R.string.notifications),
}

enum class MainTab(val route: AppRoute, val icon: ImageVector) {
    HOME(AppRoute.HOME, Icons.Filled.Home),
    SERVICES(AppRoute.SERVICES, Icons.Filled.GridView),
    RESERVATIONS(AppRoute.RESERVATIONS, Icons.Filled.CalendarToday),
    COMMUNITY(AppRoute.COMMUNITY, Icons.Filled.Groups),
    PROFILE(AppRoute.PROFILE, Icons.Filled.Person),
}

@Composable
fun AppRoot(dependencies: DependencyContainer) {
    val auth by dependencies.authService.state.collectAsStateWithLifecycle()
    LaunchedEffect(dependencies) { dependencies.authService.restoreAuthentication() }
    if (auth.isRestoring) {
        AppPageBackground { LoadingView() }
    } else {
        CondoHubShell(dependencies, auth.isAuthenticated, auth.currentUser)
    }
}

@Composable
internal fun CondoHubShell(dependencies: DependencyContainer, isAuthenticated: Boolean, user: User?) {
    AppPageBackground {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (isAuthenticated) {
                MainNavigation(dependencies, user)
            } else {
                val controller = rememberNavController()
                NavHost(controller, startDestination = AppRoute.AUTHENTICATION.path, Modifier.fillMaxSize()) {
                    composable(AppRoute.AUTHENTICATION.path) { AuthenticationScreen(dependencies) }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.MainNavigation(dependencies: DependencyContainer, user: User?) {
    val controller = rememberNavController()
    val backStack by controller.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val selected = MainTab.entries.firstOrNull { it.route.path == currentRoute }
    val loadApartments = remember(dependencies, user?.role) { dependencies.staffApartmentLoader(user?.role) }
    NavHost(controller, startDestination = AppRoute.HOME.path, Modifier.weight(1f)) {
        composable(AppRoute.HOME.path) {
            HomeScreen(
                viewModel = viewModel { HomeCoordinatorViewModel.create(dependencies) },
                user = user,
                onNotifications = { controller.navigate(AppRoute.NOTIFICATIONS.path) { launchSingleTop = true } },
                clock = dependencies.facilityClock,
            ) { action, close ->
                when (action) {
                    HomeQuickAction.VISITORS -> VisitorsDestination(dependencies, loadApartments, close)
                    HomeQuickAction.RESERVATIONS -> ReservationsDestination(dependencies, loadApartments, close)
                    HomeQuickAction.MAINTENANCE -> MaintenanceDestination(dependencies, loadApartments, close)
                    HomeQuickAction.DELIVERIES -> DeliveriesDestination(dependencies, user?.role, close)
                }
            }
        }
        composable(AppRoute.NOTIFICATIONS.path) {
            NotificationsScreen(
                viewModel = viewModel { NotificationsViewModel(dependencies.notificationRepository) },
                onClose = { controller.popBackStack() },
            )
        }
        composable(AppRoute.PROFILE.path) { ProfileScreen(dependencies) }
        composable(AppRoute.VISITORS.path) { VisitorsDestination(dependencies, loadApartments) { controller.popBackStack() } }
        composable(AppRoute.DELIVERIES.path) { DeliveriesDestination(dependencies, user?.role) { controller.popBackStack() } }
        composable(AppRoute.RESERVATIONS.path) { ReservationsDestination(dependencies, loadApartments) }
        composable(AppRoute.MAINTENANCE.path) { MaintenanceDestination(dependencies, loadApartments) { controller.popBackStack() } }
        composable(AppRoute.SERVICES.path) {
            ServicesScreen { destination ->
                if (MainTab.entries.any { it.route == destination }) {
                    controller.navigate(destination.path) {
                        popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                } else {
                    controller.navigate(destination.path) { launchSingleTop = true }
                }
            }
        }
        composable(AppRoute.COMMUNITY.path) {
            CommunityScreen(
                dependencies.communityRepository, dependencies.apartmentRepository, user, loadApartments,
                serverDerivesResidentAuthor = dependencies.usesApi,
            )
        }
        composable(AppRoute.PAYMENTS.path) {
            val model = remember(dependencies, user?.role) {
                PaymentsViewModel(
                    dependencies.paymentRepository, dependencies.paymentsUseCase, isDemo = !dependencies.usesApi,
                    isApiResident = dependencies.usesApi && user?.role == UserRole.RESIDENT,
                )
            }
            PaymentsScreen(model) { controller.popBackStack() }
        }
        composable(AppRoute.DOCUMENTS.path) { DocumentsScreen(dependencies.documentRepository) { controller.popBackStack() } }
        composable(AppRoute.CONCIERGE.path) { ConciergeScreen { controller.popBackStack() } }
        composable(AppRoute.EMERGENCY.path) { EmergencyScreen { controller.popBackStack() } }
        AppRoute.entries.filterNot {
            it in listOf(AppRoute.AUTHENTICATION, AppRoute.HOME, AppRoute.NOTIFICATIONS, AppRoute.PROFILE,
                AppRoute.VISITORS, AppRoute.DELIVERIES, AppRoute.RESERVATIONS, AppRoute.MAINTENANCE, AppRoute.SERVICES,
                AppRoute.COMMUNITY, AppRoute.PAYMENTS, AppRoute.DOCUMENTS, AppRoute.CONCIERGE, AppRoute.EMERGENCY)
        }.forEach { route ->
            composable(route.path) {
                PlaceholderScreen(
                    route,
                    onBack = if (MainTab.entries.any { it.route == route }) null else {
                        { controller.popBackStack(); Unit }
                    },
                )
            }
        }
    }
    if (selected != null || currentRoute == null) {
        MainTabBar(selected ?: MainTab.HOME, onSelected = { tab ->
            controller.navigate(tab.route.path) {
                popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        })
    }
}

@Composable
private fun VisitorsDestination(dependencies: DependencyContainer, loadApartments: (suspend (String) -> List<Apartment>)?, onClose: () -> Unit) {
    VisitorsScreen(viewModel {
        VisitorsViewModel(dependencies.visitorRepository, dependencies.visitorsUseCase, dependencies.clock)
    }, loadApartments, onClose)
}

@Composable
private fun DeliveriesDestination(dependencies: DependencyContainer, role: UserRole?, onClose: () -> Unit) {
    DeliveriesScreen(viewModel(key = "deliveries-${role?.wireValue}") {
        DeliveriesViewModel(dependencies.deliveryRepository, dependencies.deliveriesUseCase, canMarkPickup = role == UserRole.STAFF)
    }, onClose)
}

@Composable
private fun ReservationsDestination(dependencies: DependencyContainer, loadApartments: (suspend (String) -> List<Apartment>)?, onClose: (() -> Unit)? = null) {
    ReservationsScreen(viewModel {
        ReservationsViewModel(dependencies.reservationRepository, dependencies.reservationsUseCase, dependencies.facilityClock)
    }, loadApartments, onClose)
}

@Composable
private fun MaintenanceDestination(dependencies: DependencyContainer, loadApartments: (suspend (String) -> List<Apartment>)?, onClose: () -> Unit) {
    MaintenanceScreen(viewModel {
        MaintenanceViewModel(dependencies.maintenanceRepository, dependencies.maintenanceUseCase, dependencies.clock)
    }, loadApartments, onClose)
}

@Composable
fun MainTabBar(selected: MainTab, onSelected: (MainTab) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth().padding(start = Spacing.page, end = Spacing.page, top = Spacing.sm, bottom = Spacing.xs)
            .shadow(7.dp, RoundedCornerShape(25.dp)),
        shape = RoundedCornerShape(25.dp),
        color = CondoTheme.colors.cardBackground,
        border = BorderStroke(1.dp, CondoTheme.colors.border),
    ) {
        Row(Modifier.selectableGroup().padding(Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            MainTab.entries.forEach { tab ->
                val active = selected == tab
                val color = if (active) CondoTheme.colors.brandPrimary else CondoTheme.colors.secondaryText
                Surface(
                    Modifier.weight(1f).clip(RoundedCornerShape(CornerRadius.md))
                        .testTag("tab.${tab.route.path}")
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelected(tab) }),
                    color = if (active) CondoTheme.colors.brandPrimary.copy(alpha = 0.10f) else CondoTheme.colors.cardBackground,
                ) {
                    Column(
                        Modifier.heightIn(min = 54.dp).padding(vertical = Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(tab.icon, contentDescription = null, Modifier.size(19.dp), tint = color)
                        BoxWithConstraints {
                            Text(
                                stringResource(tab.route.title), color = color, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, fontSize = if (maxWidth < 54.dp) 8.5.sp else 10.sp,
                                lineHeight = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(route: AppRoute, onBack: (() -> Unit)? = null) {
    val title = stringResource(route.title)
    val icon = MainTab.entries.find { it.route == route }?.icon ?: Icons.Filled.Home
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.page, vertical = Spacing.lg).testTag("screen.${route.path}"),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.app_name), style = CondoTypography.headline, color = CondoTheme.colors.brandPrimary)
            Text(title, style = CondoTypography.largeTitle)
        }
        Card(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, CondoTheme.colors.brandPrimary)
                Text(stringResource(R.string.placeholder_message), color = CondoTheme.colors.secondaryText,
                    style = CondoTypography.callout)
            }
        }
    }
}
