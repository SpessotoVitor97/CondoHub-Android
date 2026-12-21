package com.condohub.android.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.condohub.android.R
import com.condohub.android.domain.AppError

@Composable
fun AppPageBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    Surface(modifier.fillMaxSize(), color = CondoTheme.colors.background, contentColor = CondoTheme.colors.text) {
        Box(content = content)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = Spacing.md, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = CondoTheme.colors.cardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, CondoTheme.colors.border)) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun PrimaryButton(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, isLoading: Boolean = false) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled && !isLoading,
        shape = MaterialTheme.shapes.medium) {
        if (isLoading) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            Spacer(Modifier.width(Spacing.sm))
        }
        Text(title, style = CondoTypography.headline)
    }
}

@Composable
fun SecondaryButton(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled, shape = MaterialTheme.shapes.medium) {
        Text(title, style = CondoTypography.headline)
    }
}

@Composable
fun IconBadge(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 50.dp, filled: Boolean = false) {
    Surface(modifier.size(size), shape = MaterialTheme.shapes.medium,
        color = if (filled) color else color.copy(alpha = 0.14f)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, Modifier.size(size * 0.46f), tint = if (filled) Color.White else color)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier,
    actionTitle: String? = null, onAction: (() -> Unit)? = null, color: Color = CondoTheme.colors.brandPrimary) {
    Column(modifier.fillMaxWidth().padding(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        IconBadge(icon, color, size = 60.dp)
        Text(title, style = CondoTypography.title3, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(message, color = CondoTheme.colors.secondaryText, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (actionTitle != null && onAction != null) PrimaryButton(actionTitle, onAction)
    }
}

@Composable
fun ErrorBanner(error: AppError, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val tint = CondoTheme.colors.error
    Surface(modifier.fillMaxWidth(), color = tint.copy(alpha = 0.12f), shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(start = Spacing.md, top = Spacing.sm, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = tint)
            Text(error.message.orEmpty(), Modifier.weight(1f), style = CondoTypography.callout)
            IconButton(onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.dismiss)) }
        }
    }
}

@Composable
fun ErrorView(error: AppError, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null, onDismiss: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(Icons.Outlined.ErrorOutline, error.message.orEmpty(), error.recoverySuggestion,
            actionTitle = stringResource(R.string.retry), onAction = onRetry, color = CondoTheme.colors.error)
        if (onDismiss != null) TextButton(onDismiss) { Text(stringResource(R.string.dismiss)) }
    }
}

@Composable
fun <T> FilterTabs(options: List<T>, selected: T, onSelected: (T) -> Unit, label: (T) -> String, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        options.forEach { option ->
            FilterChip(selected == option, { onSelected(option) }, label = { Text(label(option)) })
        }
    }
}

enum class LoadingStyle { SIMPLE, SKELETON }

@Composable
fun LoadingView(modifier: Modifier = Modifier, message: String? = null, style: LoadingStyle = LoadingStyle.SIMPLE) {
    Column(modifier.fillMaxWidth().padding(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        when (style) {
            LoadingStyle.SIMPLE -> CircularProgressIndicator()
            LoadingStyle.SKELETON -> repeat(3) { SkeletonView(Modifier.fillMaxWidth(), height = 56.dp) }
        }
        Text(message ?: stringResource(R.string.loading), color = CondoTheme.colors.secondaryText)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, eyebrow: String? = null, subtitle: String? = null,
    actionTitle: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (eyebrow != null) Text(eyebrow, color = CondoTheme.colors.brandPrimary, style = CondoTypography.caption1)
            Text(title, style = CondoTypography.sectionTitle)
            if (subtitle != null) Text(subtitle, color = CondoTheme.colors.secondaryText, style = CondoTypography.callout)
        }
        if (actionTitle != null && onAction != null) TextButton(onAction) { Text(actionTitle) }
    }
}

@Composable
fun Modifier.shimmerEffect(): Modifier {
    val base = CondoTheme.colors.secondaryBackground
    val highlight = CondoTheme.colors.cardBackground
    val progress by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -300f, targetValue = 1000f, animationSpec = infiniteRepeatable(tween(1250, easing = LinearEasing)),
        label = "shimmer position",
    )
    return background(Brush.linearGradient(listOf(base, highlight, base),
        start = Offset(progress - 300f, 0f), end = Offset(progress, 240f)))
}

@Composable
fun SkeletonView(modifier: Modifier = Modifier, height: Dp = 16.dp, cornerRadius: Dp = CornerRadius.sm) {
    Box(modifier.defaultMinSize(minWidth = Spacing.xxl).height(height).clip(RoundedCornerShape(cornerRadius)).shimmerEffect())
}

enum class StatusColor { SUCCESS, WARNING, ERROR, INFO, NEUTRAL }

@Composable
fun StatusBadge(text: String, status: StatusColor, modifier: Modifier = Modifier) {
    val tint = when (status) {
        StatusColor.SUCCESS -> CondoTheme.colors.success
        StatusColor.WARNING -> CondoTheme.colors.warning
        StatusColor.ERROR -> CondoTheme.colors.error
        StatusColor.INFO -> CondoTheme.colors.info
        StatusColor.NEUTRAL -> CondoTheme.colors.secondaryText
    }
    Surface(modifier, color = tint.copy(alpha = 0.12f), shape = CornerRadius.full) {
        Text(text, Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), color = CondoTheme.colors.text, style = CondoTypography.caption1)
    }
}

enum class ToastType { SUCCESS, ERROR, WARNING, INFO }

@Composable
fun ToastView(message: String, type: ToastType, modifier: Modifier = Modifier, onDismiss: (() -> Unit)? = null) {
    val (icon, tint) = when (type) {
        ToastType.SUCCESS -> Icons.Outlined.CheckCircle to CondoTheme.colors.success
        ToastType.ERROR -> Icons.Outlined.ErrorOutline to CondoTheme.colors.error
        ToastType.WARNING -> Icons.Outlined.Warning to CondoTheme.colors.warning
        ToastType.INFO -> Icons.Outlined.Info to CondoTheme.colors.info
    }
    Card(modifier.fillMaxWidth(), padding = Spacing.sm) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Icon(icon, contentDescription = null, tint = tint)
            Text(message, Modifier.weight(1f), style = CondoTypography.callout)
            if (onDismiss != null) IconButton(onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.dismiss)) }
        }
    }
}
