package com.hfad.atomgit.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * 下拉刷新指示器
 */
@Composable
fun BoxScope.AtomPullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.Indicator(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier.align(Alignment.TopCenter),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        color = MaterialTheme.colorScheme.onSurface,
    )
}
