package com.condohub.android.design

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshableContent(
    isLoading: Boolean,
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var gestureRefreshing by remember { mutableStateOf(false) }
    // Apply the refreshing state before starting work that may complete within one frame.
    LaunchedEffect(gestureRefreshing) {
        if (gestureRefreshing) {
            try {
                onRefresh()
            } finally {
                gestureRefreshing = false
            }
        }
    }
    PullToRefreshBox(
        isRefreshing = gestureRefreshing || isLoading,
        onRefresh = { gestureRefreshing = true },
        modifier = modifier,
        content = content,
    )
}
