package com.hfad.atomgit.ui.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.PullStatus
import com.hfad.atomgit.data.model.PullSummary
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.ui.components.AtomPullRefreshIndicator
import com.hfad.atomgit.ui.components.AtomTopBar
import com.hfad.atomgit.ui.components.Avatar
import com.hfad.atomgit.ui.components.CenteredMessage
import com.hfad.atomgit.ui.components.LoadMoreFooter
import com.hfad.atomgit.ui.components.SkeletonList
import com.hfad.atomgit.ui.components.SkeletonPullRow
import com.hfad.atomgit.ui.components.pageBackgroundColor
import com.hfad.atomgit.ui.issue.formatIssueDisplayTime
import com.hfad.atomgit.ui.theme.dangerPalette
import com.hfad.atomgit.ui.theme.mergedPalette
import com.hfad.atomgit.ui.theme.successPalette

/** 仓库 PR 列表，支持按状态筛选 */
@Composable
fun RepoPullsScreen(
    owner: String,
    repo: String,
    onBack: () -> Unit,
    onOpenPull: (number: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepoPullsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val now = remember { System.currentTimeMillis() }

    LaunchedEffect(owner, repo) { viewModel.start(owner, repo) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor)
            .testTag("screen-repo-pulls"),
    ) {
        AtomTopBar(title = "PR", onBack = onBack, backTestTag = "repo-pulls-back")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PullFilterOptions.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(filter.label()) },
                        modifier = Modifier.testTag("pulls-filter-${filter.name}"),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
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
                state.isLoading && state.items.isEmpty() -> SkeletonList(loadingLabel = "正在加载 PR") { index ->
                    SkeletonPullRow(withDivider = index > 0)
                }
                error != null && state.items.isEmpty() -> CenteredMessage(
                    message = error.label(),
                    onRetry = viewModel::retry,
                )
                state.items.isEmpty() -> CenteredMessage(message = state.filter.emptyLabel())
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("pulls-list"),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(items = state.items, key = { _, item -> item.number }) { index, pull ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        PullRow(pull = pull, now = now, onClick = { onOpenPull(pull.number) })
                    }
                    if (!state.endReached && !state.isLoading) {
                        item(key = "pulls-footer") {
                            LoadMoreFooter(
                                itemCount = state.items.size,
                                listState = listState,
                                isLoadingMore = state.isLoadingMore,
                                onLoadMore = viewModel::loadMore,
                            )
                        }
                    }
                    if (state.error != null) {
                        item(key = "pulls-error") {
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
private fun PullRow(pull: PullSummary, now: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "#${pull.number}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            PullStatusChip(pull.status)
        }
        Text(
            text = pull.title ?: "（无标题）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Avatar(name = pull.authorLogin.orEmpty(), avatarUrl = pull.authorAvatarUrl, size = 18.dp)
            Text(
                text = pull.authorLogin ?: "未知用户",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            formatIssueDisplayTime(pull.updatedAt, now)?.let { time ->
                Text(
                    text = time,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PullStatusChip(status: PullStatus) {
    val label = when (status) {
        PullStatus.Open -> "打开"
        PullStatus.Merged -> "已合并"
        PullStatus.Closed -> "已关闭"
        PullStatus.Unknown -> "未知"
    }
    val (background, foreground) = when (status) {
        PullStatus.Open -> successPalette()
        PullStatus.Merged -> mergedPalette()
        PullStatus.Closed -> dangerPalette()
        PullStatus.Unknown -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = foreground,
        modifier = Modifier
            .background(color = background, shape = MaterialTheme.shapes.small)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 已合并是独立状态，和打开、已关闭并列；全部才是三者并集 */
private val PullFilterOptions = listOf(
    PullState.Open,
    PullState.Merged,
    PullState.Closed,
    PullState.All,
)

private fun PullState.label(): String = when (this) {
    PullState.Open -> "打开"
    PullState.Merged -> "已合并"
    PullState.Closed -> "已关闭"
    PullState.All -> "全部"
}

private fun PullState.emptyLabel(): String = when (this) {
    PullState.Open -> "没有打开的 PR"
    PullState.Merged -> "没有已合并的 PR"
    PullState.Closed -> "没有已关闭的 PR"
    PullState.All -> "没有 PR"
}

private fun ApiError.label(): String = when (this) {
    ApiError.Unauthorized -> "登录状态已失效"
    ApiError.Forbidden -> "没有查看该仓库 PR 的权限"
    ApiError.Network -> "网络连接失败"
    else -> "加载失败"
}
