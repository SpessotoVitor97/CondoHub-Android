package com.condohub.android.features.shared

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.condohub.android.R
import com.condohub.android.design.*
import com.condohub.android.domain.AppError
import kotlinx.coroutines.CancellationException

@Composable
internal fun FeaturePage(
    title: String,
    tag: String,
    onBack: (() -> Unit)? = null,
    action: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding().testTag(tag)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            }
            Text(title, Modifier.weight(1f), style = CondoTypography.title1)
            action()
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(start = Spacing.page, end = Spacing.page, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            content = content,
        )
    }
}

@Composable
internal fun <T> FeaturePicker(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
    label: (T) -> String,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(title, style = CondoTypography.headline)
        Box {
            OutlinedButton({ expanded = true }, Modifier.fillMaxWidth(), enabled = enabled) {
                Text(label(selected), Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded, { expanded = false }) {
                options.forEach {
                    DropdownMenuItem(text = { Text(label(it)) }, onClick = { expanded = false; onSelect(it) })
                }
            }
        }
    }
}

@Composable
internal fun FeatureField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, color = CondoTheme.colors.secondaryText, style = CondoTypography.caption1)
        Text(value, style = CondoTypography.body)
    }
}

@Composable
internal fun ConfirmCancellation(title: String, message: String, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(message) },
        dismissButton = { TextButton(onClose) { Text("Voltar") } },
        confirmButton = {
            TextButton(onConfirm) { Text("Confirmar", color = CondoTheme.colors.error) }
        },
    )
}

internal suspend fun <T> featureResult(message: String, block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(if (e is AppError) e else AppError.Data(message))
}

internal fun Result<*>.appError() = exceptionOrNull() as? AppError
