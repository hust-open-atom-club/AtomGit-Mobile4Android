package com.hfad.atomgit.ui.org

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.Org
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.CenteredMessage
import com.hfad.atomgit.ui.components.LoadMoreFooter
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.components.SkeletonOrgRow
import com.hfad.atomgit.ui.components.pageBackgroundColor
import androidx.compose.foundation.lazy.rememberLazyListState

/** 我的组织列表：只列当前用户所属且可访问的组织 */
@Composable
fun OrgListScreen(
    onBack: () -> Unit,
    onOpenOrg: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OrgListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-org-list"),
    ) {
        AtomTopBar(title = "组织", onBack = onBack, backTestTag = "org-list-back")
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.items.isNotEmpty(),
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            indicator = {
                AtomPullRefreshIndicator(
                    state = pullState,
                    isRefreshing = state.isLoading && state.items.isNotEmpty(),
                )
            },
        ) {
            val error = state.error
            when {
                state.isLoading && state.items.isEmpty() -> SkeletonList(
                    modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
                    loadingLabel = "正在加载组织",
                ) { index ->
                    SkeletonOrgRow(withDivider = index > 0)
                }
                error != null && state.items.isEmpty() -> CenteredMessage(
                    message = error.label(),
                    onRetry = viewModel::retry,
                )
                state.items.isEmpty() -> CenteredMessage(message = "还没有加入任何组织")
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("org-list"),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                ) {
                    itemsIndexed(items = state.items, key = { _, org -> org.login }) { index, org ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        OrgRow(org = org, onClick = { onOpenOrg(org.login) })
                    }
                    if (!state.endReached && !state.isLoading) {
                        item(key = "org-footer") {
                            LoadMoreFooter(
                                itemCount = state.items.size,
                                listState = listState,
                                isLoadingMore = state.isLoadingMore,
                                onLoadMore = viewModel::loadMore,
                            )
                        }
                    }
                    if (state.error != null) {
                        item(key = "org-error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = viewModel::retry) { Text("加载失败，点击重试") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrgRow(org: Org, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            name = org.displayName,
            avatarUrl = org.avatarUrl,
            size = 36.dp,
            workspaceKey = org.login,
        )
        Spacer(Modifier.padding(end = 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = org.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (org.name != null && org.name != org.login) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = org.login,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun ApiError.label(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看权限"
    ApiError.Network -> "网络连接失败"
    else -> "加载失败"
}
