package com.condohub.android.features

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.condohub.android.R
import com.condohub.android.design.CondoTheme
import com.condohub.android.design.CondoTypography
import com.condohub.android.design.Spacing

@Composable
internal fun FeatureHeader(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
        }
        Text(title, Modifier.weight(1f), style = CondoTypography.largeTitle)
        action()
    }
}

@Composable
internal fun FeatureAvatar(icon: ImageVector, tint: Color, size: Dp = 48.dp) {
    Surface(Modifier.size(size), shape = CircleShape, color = tint.copy(alpha = 0.14f)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, Modifier.size(size / 2), tint = tint)
        }
    }
}

@Composable
internal fun FeatureDetailRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, style = CondoTypography.caption1, color = CondoTheme.colors.secondaryText)
        Text(value, style = CondoTypography.headline)
    }
}
